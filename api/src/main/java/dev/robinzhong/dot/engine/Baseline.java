package dev.robinzhong.dot.engine;

import java.util.List;

/**
 * What the model did on the validation set.
 *
 * @param whole       all validation patients together
 * @param periods     the same patients cut into periods of the size used on the chart
 * @param septicSpread  variance of how well single septic patients rank (DeLong), for the AUC
 * @param healthySpread the same for patients without sepsis
 */
public record Baseline(Tally whole, List<Tally> periods, double septicSpread, double healthySpread) {

    /**
     * The standard error of the value on the whole validation set. It is also the standard deviation a bootstrap of
     * the validation set reports, which is how it can end up as the width of a band.
     */
    public double standardError(Metric metric) {
        if (metric == Metric.AUC) return Math.sqrt(aucVariance(whole));
        double p = whole.value(metric);
        return Math.sqrt(p * (1 - p) / whole.size(metric));
    }

    /** The standard deviation between periods of the validation set. */
    public double periodDeviation(Metric metric) {
        double[] v = periods.stream().mapToDouble(t -> t.value(metric)).filter(x -> !Double.isNaN(x)).toArray();
        double mean = 0, sum = 0;
        for (double x : v) mean += x / v.length;
        for (double x : v) sum += (x - mean) * (x - mean);
        return Math.sqrt(sum / (v.length - 1));
    }

    double aucVariance(Tally t) {
        return septicSpread / t.septic() + healthySpread / (t.patients() - t.septic());
    }
}
