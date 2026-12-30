package dev.robinzhong.dot.engine;

import dev.robinzhong.dot.engine.Pool.Feed;
import dev.robinzhong.dot.engine.Pool.Stay;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.stream.IntStream;

/**
 * Plays one year over and over with patients drawn anew, to see what a rule does.
 *
 * <p>Each year draws a validation set of 4,000 and then a year of patients from the first hospital, without putting
 * anybody back. In half of the story nothing changes, so every alarm is false. Then the same year is played again
 * with one thing changed from week 27 on, to see how long the rule takes to notice.
 */
public final class Replay {

    public static final int WEEKS = 52, CHANGE = 26, VALIDATION = 4000;

    public enum Change { SECOND_HOSPITAL, LABS_MISSING, FAHRENHEIT }

    /** Alarms of one year. The index is the metric's, the last one stands for any of the four charts. */
    private record Year(int[] falseAlarms, Map<Change, int[]> daysUntilNoticed) {}

    /**
     * @param falseAlarms  dots per year with an alarm although nothing had changed, per metric and then for all charts
     * @param quietYears   share of years without a single false alarm on any chart
     * @param noticed      for each change and each metric (then any chart), the days until the first alarm could be
     *                     seen, sorted, with {@link Integer#MAX_VALUE} if there was none by the end of the year
     */
    public record Result(int years, double[] falseAlarms, double quietYears, Map<Change, int[][]> noticed) {

        /** Share of replays in which the change was noticed within so many days. */
        public double within(Change change, int metric, int days) {
            int[] v = noticed.get(change)[metric];
            return (double) Arrays.stream(v).filter(x -> x <= days).count() / v.length;
        }

        /** Days until half of the replays had noticed, or null if fewer than half did by the end of the year. */
        public Integer medianDays(Change change, int metric) {
            int[] v = noticed.get(change)[metric];
            int m = v[(v.length - 1) / 2];
            return m == Integer.MAX_VALUE ? null : m;
        }
    }

    public static final int ANY = Metric.values().length;

    private Replay() {}

    public static List<Result> run(Pool pool, List<Rule> rules, int patientsPerWeek, int weeksPerDot, int years, long seed) {
        return run(pool, rules, patientsPerWeek, patientsPerWeek, weeksPerDot, years, seed);
    }

    /** @param validationPerWeek patients a week when the validation set was collected, for bands that depend on it */
    public static List<Result> run(Pool pool, List<Rule> rules, int patientsPerWeek, int validationPerWeek,
                                   int weeksPerDot, int years, long seed) {
        if (VALIDATION + patientsPerWeek * WEEKS > pool.firstHospital.size()) {
            throw new IllegalArgumentException("not enough recorded patients for " + patientsPerWeek + " a week");
        }
        List<Year[]> all = IntStream.range(0, years).parallel()
                .mapToObj(y -> play(pool, rules, patientsPerWeek, validationPerWeek, weeksPerDot, new SplittableRandom(seed * 1_000_003 + y)))
                .toList();
        List<Result> out = new ArrayList<>();
        for (int r = 0; r < rules.size(); r++) {
            double[] alarms = new double[ANY + 1];
            int quiet = 0;
            Map<Change, int[][]> noticed = new EnumMap<>(Change.class);
            for (Change c : Change.values()) noticed.put(c, new int[ANY + 1][years]);
            for (int y = 0; y < years; y++) {
                Year year = all.get(y)[r];
                for (int m = 0; m <= ANY; m++) alarms[m] += (double) year.falseAlarms[m] / years;
                if (year.falseAlarms[ANY] == 0) quiet++;
                for (Change c : Change.values()) {
                    for (int m = 0; m <= ANY; m++) noticed.get(c)[m][y] = year.daysUntilNoticed.get(c)[m];
                }
            }
            noticed.values().forEach(byMetric -> Arrays.stream(byMetric).forEach(Arrays::sort));
            out.add(new Result(years, alarms, (double) quiet / years, noticed));
        }
        return out;
    }

    private static Year[] play(Pool pool, List<Rule> rules, int perWeek, int validationPerWeek, int weeksPerDot,
                               SplittableRandom random) {
        List<Stay> drawn = draw(pool.firstHospital, VALIDATION + perWeek * WEEKS, random);
        List<Stay> second = draw(pool.secondHospital, perWeek * (WEEKS - CHANGE), random);
        List<Stay> live = drawn.subList(VALIDATION, drawn.size());
        int perDot = perWeek * weeksPerDot;
        Baseline baseline = Pool.baseline(drawn.subList(0, VALIDATION), validationPerWeek * weeksPerDot);
        List<Tally> steady = dots(live, perDot, Feed.NORMAL);
        int before = CHANGE / weeksPerDot;
        Map<Change, List<Tally>> changed = new EnumMap<>(Change.class);
        List<Stay> after = live.subList(before * perDot, live.size());
        changed.put(Change.SECOND_HOSPITAL, join(steady.subList(0, before), dots(second, perDot, Feed.NORMAL)));
        changed.put(Change.LABS_MISSING, join(steady.subList(0, before), dots(after, perDot, Feed.LABS_MISSING)));
        changed.put(Change.FAHRENHEIT, join(steady.subList(0, before), dots(after, perDot, Feed.FAHRENHEIT)));

        Year[] out = new Year[rules.size()];
        for (int r = 0; r < out.length; r++) {
            Judge judge = new Judge(baseline, rules.get(r), weeksPerDot);
            int[] falseAlarms = new int[ANY + 1];
            for (Metric m : Metric.values()) {
                falseAlarms[m.ordinal()] = (int) judge.judge(m, steady).stream().filter(Judge.Verdict::alarm).count();
                falseAlarms[ANY] += falseAlarms[m.ordinal()];
            }
            Map<Change, int[]> noticed = new EnumMap<>(Change.class);
            changed.forEach((change, dots) -> {
                int[] first = new int[ANY + 1];
                Arrays.fill(first, Integer.MAX_VALUE);
                for (Metric m : Metric.values()) {
                    var verdicts = judge.judge(m, dots);
                    for (int i = before; i < verdicts.size(); i++) {
                        if (verdicts.get(i).alarm()) {
                            first[m.ordinal()] = (i - before + 1) * weeksPerDot * 7 + m.waitDays;
                            break;
                        }
                    }
                    first[ANY] = Math.min(first[ANY], first[m.ordinal()]);
                }
                noticed.put(change, first);
            });
            out[r] = new Year(falseAlarms, noticed);
        }
        return out;
    }

    private static List<Tally> dots(List<Stay> stays, int perDot, Feed feed) {
        List<Tally> out = new ArrayList<>();
        for (int k = 0; k + perDot <= stays.size(); k += perDot) out.add(Pool.tally(stays.subList(k, k + perDot), feed));
        return out;
    }

    private static List<Tally> join(List<Tally> a, List<Tally> b) {
        List<Tally> out = new ArrayList<>(a);
        out.addAll(b);
        return out;
    }

    static List<Stay> draw(List<Stay> from, int n, SplittableRandom random) {
        List<Stay> copy = new ArrayList<>(from);
        for (int i = 0; i < n; i++) Collections.swap(copy, i, random.nextInt(i, copy.size()));
        return copy.subList(0, n);
    }
}
