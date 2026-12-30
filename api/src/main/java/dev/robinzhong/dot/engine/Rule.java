package dev.robinzhong.dot.engine;

/** How a chart decides that a dot is worth a person's time. */
public sealed interface Rule {

    /** The validation value plus or minus a number of standard deviations of the whole validation set. */
    record WholeSetBand(double deviations) implements Rule {}

    /** The same, with the standard deviation taken between validation periods as long as the chart's. */
    record PeriodBand(double deviations) implements Rule {}

    /**
     * Limits worked out for the patients behind each dot, so that all charts together raise about the given number
     * of false alarms in a year when nothing has changed.
     *
     * @param falseAlarmsPerYear for all four charts together
     * @param recentWeeks        also judge the last so many weeks added together, 0 to leave that out
     */
    record PatientCount(double falseAlarmsPerYear, int recentWeeks) implements Rule {}
}
