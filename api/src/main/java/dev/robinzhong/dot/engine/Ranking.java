package dev.robinzhong.dot.engine;

import java.util.Arrays;

/** The AUC and how much it can wobble, from single patients. */
public final class Ranking {

    private Ranking() {}

    public record Result(double auc, double septicSpread, double healthySpread) {}

    /** The share of pairs in which the septic patient has the higher score. A tie counts half. */
    public static double auc(double[] septic, double[] healthy) {
        if (septic.length == 0 || healthy.length == 0) return Double.NaN;
        double[] h = healthy.clone();
        Arrays.sort(h);
        double sum = 0;
        for (double s : septic) sum += below(h, s);
        return sum / ((double) septic.length * healthy.length);
    }

    /** The AUC with the two variances of DeLong, DeLong and Clarke-Pearson (1988). */
    public static Result withSpread(double[] septic, double[] healthy) {
        double[] h = healthy.clone(), s = septic.clone();
        Arrays.sort(h);
        Arrays.sort(s);
        double[] perSeptic = Arrays.stream(septic).map(x -> below(h, x) / h.length).toArray();
        double[] perHealthy = Arrays.stream(healthy).map(x -> 1 - below(s, x) / s.length).toArray();
        double auc = Arrays.stream(perSeptic).average().orElse(Double.NaN);
        return new Result(auc, variance(perSeptic, auc), variance(perHealthy, auc));
    }

    private static double variance(double[] v, double mean) {
        double sum = 0;
        for (double x : v) sum += (x - mean) * (x - mean);
        return sum / (v.length - 1);
    }

    /** How many values are smaller than x, with ties counted half. */
    private static double below(double[] sorted, double x) {
        return (first(sorted, x, false) + first(sorted, x, true)) / 2.0;
    }

    private static int first(double[] sorted, double x, boolean after) {
        int lo = 0, hi = sorted.length;
        while (lo < hi) {
            int mid = (lo + hi) >>> 1;
            if (after ? sorted[mid] <= x : sorted[mid] < x) lo = mid + 1;
            else hi = mid;
        }
        return lo;
    }
}
