package dev.robinzhong.dot.engine;

import static org.junit.jupiter.api.Assertions.*;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ReplayTest {

    static Pool pool;

    @BeforeAll
    static void read() throws IOException {
        pool = Pool.read(new FileInputStream("../data/stays.csv.gz"));
    }

    @Test
    void theAllowanceIsKept() {
        for (int perWeek : new int[] {40, 80, 160}) {
            for (int recent : new int[] {0, 8}) {
                List<Rule> rules = List.of(new Rule.PatientCount(1, recent), new Rule.PatientCount(4, recent));
                var results = Replay.run(pool, rules, perWeek, 1, 600, 9);
                assertEquals(1, results.get(0).falseAlarms()[Replay.ANY], 0.35);
                assertTrue(results.get(1).falseAlarms()[Replay.ANY] < 4, "never above what was asked for");
            }
        }
    }

    @Test
    void sameSeedSameAnswer() {
        List<Rule> rule = List.of(new Rule.PeriodBand(2));
        var a = Replay.run(pool, rule, 80, 2, 40, 5).getFirst();
        var b = Replay.run(pool, rule, 80, 2, 40, 5).getFirst();
        assertArrayEquals(a.falseAlarms(), b.falseAlarms());
        assertNotEquals(a.falseAlarms()[Replay.ANY], Replay.run(pool, rule, 80, 2, 40, 6).getFirst().falseAlarms()[Replay.ANY]);
    }

    @Test
    void asksForMorePatientsThanThereAre() {
        assertThrows(IllegalArgumentException.class, () -> Replay.run(pool, List.of(new Rule.PeriodBand(2)), 320, 1, 1, 1));
    }

    @Test
    void eightWeeksTogetherFindASmallLastingChange() {
        Tally usual = new Tally(160, 29, 14, 8, 0.8), a_little_worse = new Tally(160, 29, 14, 5, 0.8);
        Baseline baseline = new Baseline(new Tally(4000, 725, 350, 200, 0.8), List.of(usual, usual), 0.08, 0.02);
        Judge judge = new Judge(baseline, new Rule.PatientCount(2, 8), 1);
        var dots = new java.util.ArrayList<>(java.util.Collections.nCopies(10, usual));
        dots.addAll(java.util.Collections.nCopies(8, a_little_worse));
        var verdicts = judge.judge(Metric.RECALL, dots);
        assertTrue(verdicts.stream().noneMatch(Judge.Verdict::dot), "no single week stands out");
        assertFalse(verdicts.get(9).trend());
        assertTrue(verdicts.get(17).trend());
        assertTrue(Double.isNaN(verdicts.get(6).recent()), "seven weeks are not eight");
    }
}
