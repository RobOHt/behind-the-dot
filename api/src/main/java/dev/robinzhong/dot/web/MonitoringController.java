package dev.robinzhong.dot.web;

import dev.robinzhong.dot.api.MonitoringApi;
import dev.robinzhong.dot.api.model.*;
import dev.robinzhong.dot.data.Stays;
import dev.robinzhong.dot.data.jooq.tables.records.CohortRecord;
import dev.robinzhong.dot.engine.*;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
class MonitoringController implements MonitoringApi {

    static final int WEEKS = 52;
    /** Sepsis mostly comes late in a stay. After a week 98% of the septic patients are known, after two days 85%. */
    static final int WAIT_DAYS = 7;
    /** The longest stay is 14 days. */
    private static final int LAST_OUTCOME_DAYS = 14;

    private final Stays stays;
    private final Map<Integer, Baseline> baselines = new ConcurrentHashMap<>();

    MonitoringController(Stays stays) {
        this.stays = stays;
    }

    @Override
    public ResponseEntity<List<Cohort>> listCohorts() {
        return ResponseEntity.ok(stays.years().stream().map(c -> {
            var cohort = new Cohort(c.getSlug(), c.getName(), c.getStory(), day(c.getStartsAt()), lastDay(c));
            if (c.getChangedAt() != null) cohort.setChangedOn(day(c.getChangedAt()));
            return cohort;
        }).toList());
    }

    @Override
    public ResponseEntity<Dashboard> getDashboard(String slug, LocalDate asOf, Integer weeksPerDot, RuleKind kind,
                                                  Double deviations, Double falseAlarms, Integer recentWeeks) {
        int weeks = Rules.weeks(weeksPerDot);
        Rule rule = Rules.of(kind, deviations, falseAlarms, recentWeeks);
        CohortRecord year = year(slug);
        LocalDate day = moment(year, asOf);
        Baseline baseline = baselines.computeIfAbsent(weeks * 100 + year.getBaselineId(), k -> baseline(year.getBaselineId(), weeks));
        Judge judge = new Judge(baseline, rule, weeks);

        var periods = stays.periods(year, weeks, midnight(day));
        List<Stays.Period> shown = new ArrayList<>();
        for (int i = 0; i < WEEKS / weeks && from(year, i, weeks).isBefore(day); i++) {
            shown.add(periods.getOrDefault(i, new Stays.Period(new Tally(0, 0, 0, 0, Double.NaN), 0)));
        }
        List<Tally> tallies = shown.stream().map(Stays.Period::tally).toList();
        List<Chart> charts = new ArrayList<>();
        for (Metric metric : Metric.values()) {
            var verdicts = judge.judge(metric, tallies);
            List<Dot> dots = new ArrayList<>();
            for (int i = 0; i < shown.size(); i++) dots.add(dot(year, day, weeks, metric, i, shown.get(i), verdicts.get(i)));
            Tally whole = baseline.whole();
            charts.add(new Chart(name(metric), whole.value(metric), whole.size(metric), dots));
        }
        return ResponseEntity.ok(new Dashboard(day, threshold(year), WAIT_DAYS, charts));
    }

    @Override
    public ResponseEntity<List<Stay>> listStays(String slug, Integer index, LocalDate asOf, Integer weeksPerDot) {
        int weeks = Rules.weeks(weeksPerDot);
        CohortRecord year = year(slug);
        if (index >= WEEKS / weeks) throw new BadRequest("there are only " + WEEKS / weeks + " dots");
        return ResponseEntity.ok(stays.behind(year, weeks, index, midnight(moment(year, asOf))).stream().map(p -> {
            boolean flagged = p.flagHour() != null;
            StayGroup group = !p.known() ? StayGroup.OPEN
                    : p.onsetHour() != null ? (flagged ? StayGroup.CAUGHT : StayGroup.MISSED)
                    : flagged ? StayGroup.FALSE_ALARM : StayGroup.QUIET;
            var stay = new Stay(p.id(), p.admittedAt().withOffsetSameInstant(ZoneOffset.UTC), p.hours(), exact((float) p.peak()), flagged, group);
            stay.setFlaggedAtHour(p.flagHour());
            stay.setOnsetHour(p.onsetHour());
            return stay;
        }).toList());
    }

    @Override
    public ResponseEntity<Scores> getScores(Integer id, LocalDate asOf) {
        OffsetDateTime at = asOf == null ? OffsetDateTime.parse("9999-01-01T00:00:00Z") : midnight(asOf);
        var found = stays.scores(id, at).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "no patient " + id + " yet"));
        var scores = new Scores(id, Pool.THRESHOLD, found.getValue().stream().map(x -> new Score(x.hour(), exact(x.score()))).toList());
        scores.setOnsetHour(found.getKey().onsetHour());
        return ResponseEntity.ok(scores);
    }

    private static Dot dot(CohortRecord year, LocalDate day, int weeks, Metric metric, int i, Stays.Period period, Judge.Verdict v) {
        Tally t = period.tally();
        LocalDate from = from(year, i, weeks), to = from.plusWeeks(weeks);
        DotState state = day.isBefore(to) ? DotState.RUNNING : day.isBefore(to.plusDays(WAIT_DAYS)) ? DotState.WAITING : DotState.JUDGED;
        boolean judged = state == DotState.JUDGED;
        var dot = new Dot(i, from, to, t.patients() + period.open(), period.open(), t.size(metric), state,
                v.limits().low(), v.limits().high(), judged && v.dot(), judged && v.trend());
        if (metric != Metric.AUC) dot.setHits(t.hits(metric));
        double value = t.value(metric);
        if (!Double.isNaN(value)) dot.setValue(value);
        if (judged && !Double.isNaN(v.recent())) {
            dot.setRecent(v.recent());
            dot.setRecentLow(v.recentLimits().low());
            dot.setRecentHigh(v.recentLimits().high());
        }
        return dot;
    }

    private Baseline baseline(short id, int weeks) {
        CohortRecord validation = stays.cohort(id);
        var patients = stays.all(validation);
        var spread = Ranking.withSpread(
                patients.stream().filter(p -> p.onsetHour() != null).mapToDouble(Stays.Patient::peak).toArray(),
                patients.stream().filter(p -> p.onsetHour() == null).mapToDouble(Stays.Patient::peak).toArray());
        OffsetDateTime end = OffsetDateTime.parse("9999-01-01T00:00:00Z");
        List<Tally> periods = stays.periods(validation, weeks, end).values().stream().map(Stays.Period::tally).toList();
        int full = periods.stream().mapToInt(Tally::patients).max().orElse(0);
        Tally whole = stays.periods(validation, 1000, end).get(0).tally();
        return new Baseline(whole, periods.stream().filter(p -> p.patients() == full).toList(), spread.septicSpread(), spread.healthySpread());
    }

    private CohortRecord year(String slug) {
        return stays.year(slug).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "no year called " + slug));
    }

    private static LocalDate moment(CohortRecord year, LocalDate asked) {
        LocalDate first = day(year.getStartsAt()), last = lastDay(year);
        if (asked == null || asked.isAfter(last)) return last;
        if (asked.isBefore(first)) throw new BadRequest("asOf has to be " + first + " or later");
        return asked;
    }

    private static LocalDate lastDay(CohortRecord year) {
        return day(year.getStartsAt()).plusWeeks(WEEKS).plusDays(LAST_OUTCOME_DAYS);
    }

    private static LocalDate from(CohortRecord year, int index, int weeks) {
        return day(year.getStartsAt()).plusWeeks((long) index * weeks);
    }

    private static LocalDate day(OffsetDateTime at) {
        return at.withOffsetSameInstant(ZoneOffset.UTC).toLocalDate();
    }

    private static OffsetDateTime midnight(LocalDate day) {
        return day.atStartOfDay().atOffset(ZoneOffset.UTC);
    }

    private static double threshold(CohortRecord year) {
        return exact(year.getThreshold());
    }

    /** The columns hold single precision numbers, and simply widening 0.06 would give 0.05999999865889549. */
    private static double exact(float value) {
        return Double.parseDouble(Float.toString(value));
    }

    static MetricName name(Metric metric) {
        return MetricName.valueOf(metric.name());
    }
}
