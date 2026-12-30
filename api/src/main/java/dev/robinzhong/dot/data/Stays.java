package dev.robinzhong.dot.data;

import static dev.robinzhong.dot.data.jooq.Tables.COHORT;
import static dev.robinzhong.dot.data.jooq.Tables.OUTCOME;
import static dev.robinzhong.dot.data.jooq.Tables.PREDICTION;
import static dev.robinzhong.dot.data.jooq.Tables.STAY;
import static org.jooq.impl.DSL.*;

import dev.robinzhong.dot.data.jooq.tables.records.CohortRecord;
import dev.robinzhong.dot.engine.Metric;
import dev.robinzhong.dot.engine.Tally;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jooq.*;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

/** Everything that is read from the database, always as it was known at a given moment. */
@Repository
public class Stays {

    /**
     * One patient as known at that moment.
     *
     * @param onsetHour null if there was no sepsis or nobody knew yet
     * @param known     whether the outcome was known
     * @param peak      highest score so far, before the onset, null if there was no score yet
     * @param flagHour  hour of the first alert, null if there was none
     */
    public record Patient(int id, OffsetDateTime admittedAt, int hours, Integer onsetHour, boolean known, Double peak,
                          Integer flagHour) {}

    /**
     * @param known    the patients whose outcome was known
     * @param admitted everybody admitted so far
     * @param flagged  how many of those had been flagged
     */
    public record Period(Tally known, int admitted, int flagged) {
        public static final Period EMPTY = new Period(new Tally(0, 0, 0, 0, Double.NaN), 0, 0);

        public int open() {
            return admitted - known.patients();
        }

        /** The patients a metric is worked out from. The alert rate does not have to wait for an outcome. */
        public Tally tally(Metric metric) {
            return metric == Metric.ALERT_RATE ? new Tally(admitted, flagged, 0, 0, Double.NaN) : known;
        }
    }

    private static final Field<Integer> PERIOD = field(name("period"), Integer.class);
    private static final Field<Integer> ID = field(name("id"), Integer.class);
    private static final Field<OffsetDateTime> ADMITTED = field(name("admitted_at"), OffsetDateTime.class);
    private static final Field<Integer> HOURS = field(name("hours"), Integer.class);
    private static final Field<Integer> ONSET = field(name("onset_hour"), Integer.class);
    private static final Field<Boolean> KNOWN = field(name("known"), Boolean.class);
    private static final Field<Double> PEAK = field(name("peak"), Double.class);
    private static final Field<Integer> FLAG = field(name("flag_hour"), Integer.class);

    private final DSLContext db;

    Stays(DSLContext db) {
        this.db = db;
    }

    /** The years, without the validation set. */
    public List<CohortRecord> years() {
        return db.selectFrom(COHORT).where(COHORT.BASELINE_ID.isNotNull()).orderBy(COHORT.ID).fetch();
    }

    public Optional<CohortRecord> year(String slug) {
        return db.selectFrom(COHORT).where(COHORT.SLUG.eq(slug)).and(COHORT.BASELINE_ID.isNotNull()).fetchOptional();
    }

    public CohortRecord cohort(short id) {
        return db.selectFrom(COHORT).where(COHORT.ID.eq(id)).fetchSingle();
    }

    public Optional<CohortRecord> cohortOf(int stay) {
        return db.select(COHORT.asterisk()).from(COHORT).join(STAY).on(STAY.COHORT_ID.eq(COHORT.ID)).where(STAY.ID.eq(stay))
                .fetchOptionalInto(COHORT);
    }

    /** The dots of all four charts, by the number of the period. Periods without patients are missing. */
    public Map<Integer, Period> periods(CohortRecord cohort, int weeks, OffsetDateTime asOf) {
        var patients = name("patients").as(patients(cohort, weeks, asOf, trueCondition()));
        // The rank sum gives the AUC. Patients with the same score share the average of their ranks.
        var ties = partitionBy(PERIOD, PEAK);
        var ranked = name("ranked").as(select(PERIOD, PEAK, ONSET,
                rank().over(partitionBy(PERIOD).orderBy(PEAK)).cast(Double.class)
                        .plus(count().over(ties).minus(1).cast(Double.class).div(2.0)).as("place"))
                .from(patients).where(KNOWN));
        var place = field(name("place"), Double.class);
        var septic = count().filterWhere(ONSET.isNotNull());
        var healthy = count().filterWhere(ONSET.isNull());
        var flagged = PEAK.ge(cohort.getThreshold().doubleValue());
        var auc = sum(place).filterWhere(ONSET.isNotNull()).cast(Double.class)
                .minus(septic.cast(Double.class).times(septic.plus(1)).div(2.0))
                .div(nullif(septic.cast(Double.class).times(healthy), 0.0));
        var tallies = name("tallies").as(select(PERIOD, count().as("patients"), count().filterWhere(flagged).as("flagged"),
                septic.as("septic"), count().filterWhere(flagged.and(ONSET.isNotNull())).as("caught"), auc.as("auc"))
                .from(ranked).groupBy(PERIOD));
        var everybody = name("everybody").as(select(PERIOD, count().as("admitted"), count().filterWhere(flagged).as("flagged_so_far"))
                .from(patients).groupBy(PERIOD));
        return db.with(patients).with(ranked).with(tallies).with(everybody)
                .select().from(everybody).leftJoin(tallies).using(PERIOD)
                .fetchMap(r -> r.get(PERIOD), r -> {
                    int n = orZero(r.get("patients", Integer.class));
                    Double a = r.get("auc", Double.class);
                    return new Period(new Tally(n, orZero(r.get("flagged", Integer.class)), orZero(r.get("septic", Integer.class)),
                            orZero(r.get("caught", Integer.class)), a == null ? Double.NaN : a), r.get("admitted", Integer.class), r.get("flagged_so_far", Integer.class));
                });
    }

    /** The patients behind one dot, in order of admission. */
    public List<Patient> behind(CohortRecord cohort, int weeks, int period, OffsetDateTime asOf) {
        OffsetDateTime from = cohort.getStartsAt().plusWeeks((long) period * weeks);
        var inPeriod = STAY.ADMITTED_AT.ge(from).and(STAY.ADMITTED_AT.lt(from.plusWeeks(weeks)));
        return db.selectFrom(patients(cohort, weeks, asOf, inPeriod).asTable("p")).orderBy(ADMITTED, ID).fetch(Stays::patient);
    }

    /** Everybody in the cohort with all outcomes in. */
    public List<Patient> all(CohortRecord cohort) {
        return db.selectFrom(patients(cohort, 1, OffsetDateTime.parse("9999-01-01T00:00:00Z"), trueCondition()).asTable("p"))
                .orderBy(ADMITTED, ID).fetch(Stays::patient);
    }

    public record Score(int hour, float score) {}

    /** Scores of one patient, or nothing if there was no such patient yet. Some recordings start after hour 1. */
    public Optional<Map.Entry<Patient, List<Score>>> scores(CohortRecord cohort, int id, OffsetDateTime asOf) {
        return db.selectFrom(patients(cohort, 1, asOf, STAY.ID.eq(id)).asTable("p")).fetchOptional(Stays::patient)
                .filter(p -> p.hours() > 0)
                .map(p -> Map.entry(p, db.select(PREDICTION.HOUR, PREDICTION.SCORE).from(PREDICTION).where(PREDICTION.STAY_ID.eq(id))
                        .and(PREDICTION.HOUR.le((short) p.hours())).orderBy(PREDICTION.HOUR).fetch(r -> new Score(r.value1(), r.value2()))));
    }

    /**
     * One row per patient admitted before {@code asOf}, also if the model has not scored them by then. Only scores before the
     * onset count, because from then on nobody needs the alert.
     */
    private SelectLimitStep<?> patients(CohortRecord cohort, int weeks, OffsetDateTime asOf, Condition which) {
        Condition known = OUTCOME.KNOWN_AT.le(asOf);
        Field<Short> onset = when(known, OUTCOME.ONSET_HOUR);
        Condition counts = onset.isNull().or(PREDICTION.HOUR.lt(onset));
        Field<Integer> period = floor(extractEpoch(STAY.ADMITTED_AT).minus(epoch(cohort.getStartsAt()))
                .div(weeks * 7 * 86400)).cast(Integer.class);
        return select(STAY.ID.as(ID), STAY.ADMITTED_AT.as(ADMITTED), period.as(PERIOD), onset.cast(Integer.class).as(ONSET),
                field(known).as(KNOWN), coalesce(max(PREDICTION.HOUR), (short) 0).cast(Integer.class).as(HOURS),
                max(PREDICTION.SCORE).filterWhere(counts).cast(Double.class).as(PEAK),
                min(PREDICTION.HOUR).filterWhere(counts.and(PREDICTION.SCORE.ge(cohort.getThreshold()))).cast(Integer.class).as(FLAG))
                .from(STAY).join(OUTCOME).on(OUTCOME.STAY_ID.eq(STAY.ID))
                .leftJoin(PREDICTION).on(PREDICTION.STAY_ID.eq(STAY.ID)).and(STAY.ADMITTED_AT.plus(PREDICTION.HOUR.cast(Integer.class)
                        .times(field("interval '1 hour'", org.jooq.types.DayToSecond.class))).le(asOf))
                .where(STAY.COHORT_ID.eq(cohort.getId())).and(which).and(STAY.ADMITTED_AT.lt(asOf))
                .groupBy(STAY.ID, STAY.ADMITTED_AT, OUTCOME.ONSET_HOUR, OUTCOME.KNOWN_AT);
    }

    private static Field<Double> extractEpoch(Field<OffsetDateTime> at) {
        return extract(at, DatePart.EPOCH).cast(Double.class);
    }

    private static double epoch(OffsetDateTime at) {
        return at.toEpochSecond();
    }

    private static int orZero(Integer value) {
        return value == null ? 0 : value;
    }

    private static Patient patient(Record r) {
        return new Patient(r.get(ID), r.get(ADMITTED), r.get(HOURS), r.get(ONSET), r.get(KNOWN), r.get(PEAK), r.get(FLAG));
    }
}
