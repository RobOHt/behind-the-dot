package dev.robinzhong.dot.engine;

/** The four charts. For the first three the outcome has to be known, the last one needs no outcome at all. */
public enum Metric {
    /** Of the patients the model flagged, how many went on to have sepsis. */
    PRECISION,
    /** Of the patients who had sepsis, how many were flagged before it began. */
    RECALL,
    /** How often a patient with sepsis was scored higher than one without. */
    AUC,
    /** How many of all patients were flagged. */
    ALERT_RATE
}
