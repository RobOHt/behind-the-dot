package dev.robinzhong.dot.engine;

import static org.junit.jupiter.api.Assertions.*;

import dev.robinzhong.dot.engine.Delay.Unfinished;
import dev.robinzhong.dot.engine.Pool.Stay;
import java.util.List;
import org.junit.jupiter.api.Test;

class DelayTest {

    private static Stay stay(int hours, int onset, int firstFlag) {
        double score = firstFlag > 0 ? 0.5 : 0.01;
        return new Stay(1, hours, onset, new double[] {score, score, score}, firstFlag, false);
    }

    // caught at hour 30, missed at hour 60, false alarm who leaves at hour 40, quiet who leaves at hour 20
    static final List<Stay> STAYS = List.of(stay(33, 30, 10), stay(63, 60, 0), stay(40, 0, 5), stay(20, 0, 0));

    @Test
    void afterADayOnlyTheQuietOneIsKnown() {
        double[] seen = {24, 24, 24, 24};
        var out = Delay.look(STAYS, seen, Unfinished.LEAVE_OUT);
        assertEquals(new Tally(1, 0, 0, 0, Double.NaN), out.seen());
        assertEquals(0.75, out.open());
        assertEquals(1, out.septicOpen());
        assertEquals(0.5, out.alertRate());
        assertEquals(new Tally(4, 2, 0, 0, Double.NaN), Delay.look(STAYS, seen, Unfinished.COUNT_AS_HEALTHY).seen());
    }

    @Test
    void anOutcomeCountsFromTheHourItIsKnown() {
        assertEquals(new Tally(3, 2, 1, 1, Double.NaN), Delay.look(STAYS, new double[] {30, 59, 40, 20}, Unfinished.LEAVE_OUT).seen());
        assertEquals(1, Delay.look(STAYS, new double[] {30, 60, 39, 20}, Unfinished.LEAVE_OUT).seen().flagged());
    }

    @Test
    void inTheEndNothingIsOpen() {
        var out = Delay.look(STAYS, new double[] {99, 99, 99, 99}, Unfinished.LEAVE_OUT);
        assertEquals(0, out.open());
        assertEquals(out.end().caught(), out.seen().caught());
        assertEquals(new Tally(4, 2, 2, 1, out.end().auc()), out.end());
    }
}
