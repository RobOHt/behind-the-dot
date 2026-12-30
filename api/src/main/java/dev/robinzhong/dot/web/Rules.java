package dev.robinzhong.dot.web;

import dev.robinzhong.dot.api.model.RuleKind;
import dev.robinzhong.dot.engine.Rule;
import java.util.Set;

/** Turns query parameters into a rule. The generated interfaces do not check lists of allowed numbers, so this does. */
final class Rules {

    private Rules() {}

    static Rule of(RuleKind kind, double deviations, double falseAlarms, int recentWeeks) {
        return switch (kind) {
            case PATIENT_COUNT -> new Rule.PatientCount(falseAlarms, allowed("recentWeeks", recentWeeks, Set.of(0, 8)));
            case PERIOD_BAND -> new Rule.PeriodBand(allowed("deviations", deviations, Set.of(1.0, 2.0, 3.0)));
            case STANDARD_ERROR_BAND -> new Rule.StandardErrorBand(allowed("deviations", deviations, Set.of(1.0, 2.0, 3.0)));
        };
    }

    static int weeks(int weeksPerDot) {
        return allowed("weeksPerDot", weeksPerDot, Set.of(1, 2, 4));
    }

    static <T extends Comparable<T>> T allowed(String name, T value, Set<T> values) {
        if (values.contains(value)) return value;
        throw new BadRequest(name + " has to be one of " + values.stream().sorted().map(String::valueOf).toList() + ", not " + value);
    }
}
