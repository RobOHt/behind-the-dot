package dev.robinzhong.dot.engine;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

class LimitsTest {

    /** The expected limits were worked out with scipy.stats.betabinom. */
    @ParameterizedTest
    @CsvFileSource(resources = "/limits.csv")
    void agreesWithScipy(int n, int hits, int total, double chance, int low, int high) {
        Limits limits = Limits.forShare(n, hits, total, chance);
        assertEquals((double) low / n, limits.low(), 1e-12);
        assertEquals((double) high / n, limits.high(), 1e-12);
    }

    @Test
    void morePatientsMeanNarrowerLimits() {
        double few = width(Limits.forShare(10, 60, 100, 0.01)), many = width(Limits.forShare(100, 60, 100, 0.01));
        assertTrue(few > many);
        assertTrue(many > width(Limits.forShare(100, 6000, 10000, 0.01)), "a larger validation set narrows them too");
    }

    @Test
    void nobodyBehindTheDotIsNeverAnAlarm() {
        assertFalse(Limits.forShare(0, 60, 100, 0.01).outside(Double.NaN));
    }

    @Test
    void aValueOnTheLimitIsStillInside() {
        Limits limits = Limits.forShare(7, 60, 100, 0.05);
        assertFalse(limits.outside(limits.low()));
        assertFalse(limits.outside(limits.high()));
    }

    private static double width(Limits l) {
        return l.high() - l.low();
    }
}
