package dev.robinzhong.dot.engine;

import org.apache.commons.math3.distribution.NormalDistribution;
import org.apache.commons.math3.special.Gamma;

/** The lowest and highest value that is still unremarkable. */
public record Limits(double low, double high) {

    public static final Limits NONE = new Limits(0, 1);
    private static final NormalDistribution NORMAL = new NormalDistribution();
    private static final double ROUNDING = 1e-9;

    public boolean outside(double value) {
        return !Double.isNaN(value) && (value < low - ROUNDING || value > high + ROUNDING);
    }

    static Limits around(double center, double distance) {
        return new Limits(Math.max(0, center - distance), Math.min(1, center + distance));
    }

    /**
     * How many of {@code n} new patients can be hits if the model is still the one that had {@code hits} in
     * {@code total} patients of the validation set. This is a beta-binomial interval. It carries both kinds of
     * chance, that of the few patients behind the dot and that of the validation set itself.
     *
     * @param chance how often a value may fall outside although nothing has changed, both sides together
     */
    static Limits forShare(int n, int hits, int total, double chance) {
        if (n == 0) return NONE;
        double a = hits + 0.5, b = total - hits + 0.5;
        double base = logBeta(a, b);
        double tail = chance / 2;
        int low = 0, high = n;
        double below = 0;
        while (low < n) {
            below += probability(low, n, a, b, base);
            if (below > tail) break;
            low++;
        }
        double above = 0;
        while (high > 0) {
            above += probability(high, n, a, b, base);
            if (above > tail) break;
            high--;
        }
        return new Limits((double) low / n, (double) high / n);
    }

    static Limits forAuc(double expected, double variance, double chance) {
        return around(expected, NORMAL.inverseCumulativeProbability(1 - chance / 2) * Math.sqrt(variance));
    }

    private static double probability(int k, int n, double a, double b, double base) {
        double choose = Gamma.logGamma(n + 1.0) - Gamma.logGamma(k + 1.0) - Gamma.logGamma(n - k + 1.0);
        return Math.exp(choose + logBeta(k + a, n - k + b) - base);
    }

    private static double logBeta(double a, double b) {
        return Gamma.logGamma(a) + Gamma.logGamma(b) - Gamma.logGamma(a + b);
    }
}
