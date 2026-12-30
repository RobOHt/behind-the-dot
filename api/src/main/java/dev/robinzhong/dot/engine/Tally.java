package dev.robinzhong.dot.engine;

/**
 * What one dot is made of.
 *
 * @param patients everybody admitted in the period
 * @param flagged  patients the model alerted on (before the onset, if there was one)
 * @param septic   patients who had sepsis
 * @param caught   septic patients who were flagged
 * @param auc      area under the ROC curve, NaN if there was nobody to compare
 */
public record Tally(int patients, int flagged, int septic, int caught, double auc) {

    /** The number of patients the metric is about. For the AUC that is the septic ones, who are always fewer. */
    public int size(Metric metric) {
        return switch (metric) {
            case PRECISION -> flagged;
            case RECALL, AUC -> septic;
            case ALERT_RATE -> patients;
        };
    }

    public int hits(Metric metric) {
        return switch (metric) {
            case PRECISION, RECALL -> caught;
            case ALERT_RATE -> flagged;
            case AUC -> throw new IllegalArgumentException("the AUC is not a share of patients");
        };
    }

    /** The value on the chart, or NaN if nobody is behind it. */
    public double value(Metric metric) {
        if (metric == Metric.AUC) return auc;
        int n = size(metric);
        return n == 0 ? Double.NaN : (double) hits(metric) / n;
    }

    /** How many pairs of a septic and a healthy patient the AUC compares. */
    public double pairs() {
        return (double) septic * (patients - septic);
    }

    /** Adds periods up. The AUC becomes the average over the periods, weighted by the pairs in each. */
    public static Tally sum(Iterable<Tally> parts) {
        int patients = 0, flagged = 0, septic = 0, caught = 0;
        double weighted = 0, pairs = 0;
        for (Tally t : parts) {
            patients += t.patients;
            flagged += t.flagged;
            septic += t.septic;
            caught += t.caught;
            if (!Double.isNaN(t.auc)) {
                weighted += t.auc * t.pairs();
                pairs += t.pairs();
            }
        }
        return new Tally(patients, flagged, septic, caught, pairs == 0 ? Double.NaN : weighted / pairs);
    }
}
