package dev.robinzhong.dot.engine;

/** The four charts. The first three need outcomes, and sepsis tends to come late in a stay. */
public enum Metric {
    /** Of the patients the model flagged, how many went on to have sepsis. */
    PRECISION(7),
    /** Of the patients who had sepsis, how many were flagged before it began. */
    RECALL(7),
    /** How often a patient with sepsis was scored higher than one without. */
    AUC(7),
    /** How many of all patients were flagged. It needs no outcome, only time for the last alerts to come. */
    ALERT_RATE(2);

    /**
     * Days between the end of a period and the moment it is judged. After seven days 98% of the septic patients are
     * known. After two days the alert rate is within half a point of its final value.
     */
    public final int waitDays;

    Metric(int waitDays) {
        this.waitDays = waitDays;
    }
}
