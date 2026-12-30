package dev.robinzhong.dot.engine;

import dev.robinzhong.dot.engine.Pool.Stay;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.SplittableRandom;
import java.util.StringJoiner;
import java.util.stream.IntStream;

/**
 * What a week looks like before all its patients have left the ICU. Nothing changes in these replays, so the
 * finished week is the truth and every difference comes from looking too early.
 */
public final class Delay {

    static final int PER_WEEK = 160, WEEK_HOURS = 168;
    static final double[] DAYS = {0, 1, 2, 3, 5, 7, 14};

    /** How to treat a patient who is still in the ICU. */
    enum Unfinished { COUNT_AS_HEALTHY, LEAVE_OUT }

    private Delay() {}

    public static String run(Pool pool, int years) {
        var out = new StringJoiner(",", "[", "]");
        Rule rule = new Rule.PatientCount(2, 0);
        for (double days : DAYS) {
            for (Unfinished how : Unfinished.values()) {
                double[][] each = IntStream.range(0, years).parallel()
                        .mapToObj(y -> year(pool, rule, days, how, new SplittableRandom(77_000_003L + y))).toArray(double[][]::new);
                double[] mean = new double[8];
                for (double[] e : each) for (int i = 0; i < 8; i++) mean[i] += e[i] / years;
                out.add(String.format(Locale.ROOT, "{\"days\":%.0f,\"unfinished\":\"%s\",\"open\":%.4f,\"precision\":%.4f,\"recall\":%.4f,"
                        + "\"finalPrecision\":%.4f,\"finalRecall\":%.4f,\"falsePrecision\":%.3f,\"falseRecall\":%.3f,\"septicOpen\":%.4f}",
                        days, how.name().toLowerCase(Locale.ROOT), mean[0], mean[1], mean[2], mean[3], mean[4], mean[5], mean[6], mean[7]));
            }
        }
        return out.toString();
    }

    private static double[] year(Pool pool, Rule rule, double days, Unfinished how, SplittableRandom random) {
        int weeks = 50;
        List<Stay> drawn = Replay.draw(pool.firstHospital, Replay.VALIDATION + PER_WEEK * weeks, random);
        Judge judge = new Judge(Pool.baseline(drawn.subList(0, Replay.VALIDATION), PER_WEEK), rule, 1);
        List<Tally> seen = new ArrayList<>(), whole = new ArrayList<>();
        int open = 0, septicOpen = 0, septic = 0;
        for (int w = 0; w < weeks; w++) {
            List<Stay> stays = drawn.subList(Replay.VALIDATION + w * PER_WEEK, Replay.VALIDATION + (w + 1) * PER_WEEK);
            int patients = 0, flagged = 0, ill = 0, caught = 0;
            for (Stay s : stays) {
                double hoursSeen = WEEK_HOURS * random.nextDouble() + days * 24;
                boolean known = s.septic() ? s.onset() <= hoursSeen : s.hours() <= hoursSeen;
                if (s.septic()) septic++;
                if (!known) {
                    open++;
                    if (s.septic()) septicOpen++;
                    if (how == Unfinished.LEAVE_OUT) continue;
                }
                patients++;
                boolean flag = s.firstFlag() > 0 && s.firstFlag() <= hoursSeen;
                if (flag) flagged++;
                if (known && s.septic()) {
                    ill++;
                    if (flag) caught++;
                }
            }
            seen.add(new Tally(patients, flagged, ill, caught, Double.NaN));
            whole.add(Pool.tally(stays, Pool.Feed.NORMAL));
        }
        Tally a = Tally.sum(seen), b = Tally.sum(whole);
        return new double[] {(double) open / (weeks * PER_WEEK), a.value(Metric.PRECISION), a.value(Metric.RECALL),
                b.value(Metric.PRECISION), b.value(Metric.RECALL),
                52.0 / weeks * judge.judge(Metric.PRECISION, seen).stream().filter(Judge.Verdict::alarm).count(),
                52.0 / weeks * judge.judge(Metric.RECALL, seen).stream().filter(Judge.Verdict::alarm).count(),
                (double) septicOpen / septic};
    }
}
