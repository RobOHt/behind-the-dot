package dev.robinzhong.dot.engine;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Applies one rule to a row of dots. The dashboard and the study both go through here. */
public final class Judge {

    /**
     * @param limits       for the dot on its own
     * @param dot          the dot itself lies outside
     * @param recent       the value of the last weeks added together, NaN if the rule does not look at them
     * @param recentLimits the limits for that value
     * @param trend        the last weeks together lie outside
     */
    public record Verdict(Limits limits, boolean dot, double recent, Limits recentLimits, boolean trend) {
        public boolean alarm() {
            return dot || trend;
        }
    }

    private final Baseline baseline;
    private final Rule rule;
    private final int weeksPerDot;
    private final Map<Long, Limits> shares = new HashMap<>();
    private final Map<Metric, Limits> bands = new HashMap<>();

    public Judge(Baseline baseline, Rule rule, int weeksPerDot) {
        this.baseline = baseline;
        this.rule = rule;
        this.weeksPerDot = weeksPerDot;
    }

    public List<Verdict> judge(Metric metric, List<Tally> dots) {
        List<Verdict> out = new ArrayList<>(dots.size());
        for (int i = 0; i < dots.size(); i++) out.add(verdict(metric, dots, i));
        return out;
    }

    private Verdict verdict(Metric metric, List<Tally> dots, int i) {
        Tally dot = dots.get(i);
        double expected = baseline.whole().value(metric);
        if (!(rule instanceof Rule.PatientCount count)) {
            Limits limits = bands.computeIfAbsent(metric, m -> switch (rule) {
                case Rule.WholeSetBand r -> Limits.around(expected, r.deviations() * baseline.wholeSetDeviation(m));
                case Rule.PeriodBand r -> Limits.around(expected, r.deviations() * baseline.periodDeviation(m));
                case Rule.PatientCount r -> throw new IllegalStateException();
            });
            return new Verdict(limits, limits.outside(dot.value(metric)), Double.NaN, Limits.NONE, false);
        }
        double looks = 52.0 / weeksPerDot * Metric.values().length;
        double chance = Math.min(1, count.falseAlarmsPerYear() / looks);
        int span = count.recentWeeks() / weeksPerDot;
        if (span < 2) {
            Limits limits = limits(metric, List.of(dot), chance);
            return new Verdict(limits, limits.outside(dot.value(metric)), Double.NaN, Limits.NONE, false);
        }
        // Half of the allowance goes to the dot, half to the last weeks together.
        Limits limits = limits(metric, List.of(dot), chance / 2);
        boolean outside = limits.outside(dot.value(metric));
        if (i + 1 < span) return new Verdict(limits, outside, Double.NaN, Limits.NONE, false);
        List<Tally> window = dots.subList(i + 1 - span, i + 1);
        double recent = Tally.sum(window).value(metric);
        Limits recentLimits = limits(metric, window, chance / 2);
        return new Verdict(limits, outside, recent, recentLimits, recentLimits.outside(recent));
    }

    private Limits limits(Metric metric, List<Tally> dots, double chance) {
        Tally whole = baseline.whole();
        if (metric != Metric.AUC) {
            int n = 0;
            for (Tally t : dots) n += t.size(metric);
            int patients = n;
            long key = ((long) metric.ordinal() << 40) | ((long) n << 1) | (dots.size() > 1 ? 1 : 0);
            return shares.computeIfAbsent(key,
                    k -> Limits.forShare(patients, whole.hits(metric), whole.size(metric), chance));
        }
        double pairs = 0, variance = 0;
        for (Tally t : dots) if (!Double.isNaN(t.auc())) pairs += t.pairs();
        if (pairs == 0) return Limits.NONE;
        for (Tally t : dots) {
            if (Double.isNaN(t.auc())) continue;
            double weight = t.pairs() / pairs;
            variance += weight * weight * baseline.aucVariance(t);
        }
        return Limits.forAuc(whole.auc(), variance + baseline.aucVariance(whole), chance);
    }
}
