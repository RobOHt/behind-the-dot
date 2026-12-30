package dev.robinzhong.dot.engine;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

/** Limits worked out by hand for a small validation set. */
class JudgeTest {

    // 400 patients, 100 flagged, 50 septic, 30 caught. Recall is 0.6 overall and 0.5, 0.6 and 0.7 in three periods.
    static final Baseline BASELINE = new Baseline(new Tally(400, 100, 50, 30, 0.8),
            List.of(recall(5), recall(6), recall(7)), 0.09, 0.04);

    static Tally recall(int of10) {
        return new Tally(80, 20, 10, of10, 0.8);
    }

    static Judge.Verdict judge(Rule rule, Metric metric, Tally dot) {
        return new Judge(BASELINE, rule, 1).judge(metric, List.of(dot)).getFirst();
    }

    @Test
    void periodBandIsTheSpreadBetweenPeriods() {
        // The standard deviation of 0.5, 0.6 and 0.7 is 0.1.
        for (int k = 1; k <= 3; k++) {
            Limits limits = judge(new Rule.PeriodBand(k), Metric.RECALL, recall(6)).limits();
            assertEquals(0.6 - 0.1 * k, limits.low(), 1e-12);
            assertEquals(0.6 + 0.1 * k, limits.high(), 1e-12);
        }
        assertFalse(judge(new Rule.PeriodBand(1), Metric.RECALL, recall(7)).alarm());
        assertTrue(judge(new Rule.PeriodBand(1), Metric.RECALL, recall(8)).alarm());
        assertTrue(judge(new Rule.PeriodBand(1), Metric.RECALL, recall(4)).alarm());
    }

    @Test
    void standardErrorBandDependsOnTheValidationSetOnly() {
        // sqrt(0.6 * 0.4 / 50) for recall, sqrt(0.25 * 0.75 / 400) for the alert rate
        assertEquals(0.6 - 2 * 0.0692820323, judge(new Rule.StandardErrorBand(2), Metric.RECALL, recall(6)).limits().low(), 1e-9);
        assertEquals(0.25 + 0.0216506351, judge(new Rule.StandardErrorBand(1), Metric.ALERT_RATE, recall(6)).limits().high(), 1e-9);
        // sqrt(0.09 / 50 + 0.04 / 350). With the two swapped it would be 0.0325.
        assertEquals(0.8 - 0.0437525510, judge(new Rule.StandardErrorBand(1), Metric.AUC, recall(6)).limits().low(), 1e-9);
    }

    @Test
    void aucLimitsAddTheChanceInTheDot() {
        // Allowance 2 a year on 208 dots, so z is 2.5895 for 1/208 on each side.
        double variance = 0.09 / 10 + 0.04 / 70 + 0.09 / 50 + 0.04 / 350;
        Limits limits = judge(new Rule.PatientCount(2, 0), Metric.AUC, recall(6)).limits();
        assertEquals(0.8 - 2.5895 * Math.sqrt(variance), limits.low(), 1e-4);
        assertEquals(1, limits.high());
    }

    @Test
    void theAllowanceIsSharedOutOverAllDots() {
        Limits one = judge(new Rule.PatientCount(1, 0), Metric.RECALL, recall(6)).limits();
        assertEquals(Limits.forShare(10, 30, 50, 1 / 208.0), one);
        // With the last weeks judged as well, each of the two gets half.
        assertEquals(Limits.forShare(10, 30, 50, 0.5 / 208), judge(new Rule.PatientCount(1, 8), Metric.RECALL, recall(6)).limits());
    }
}
