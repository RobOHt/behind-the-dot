package dev.robinzhong.dot.engine;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class RankingTest {

    private final Random random = new Random(3);

    private double[] scores(int n) {
        // Rounded, so that there are plenty of ties.
        return random.doubles(n).map(v -> Math.round(v * 20) / 20.0).toArray();
    }

    @Test
    void aucIsTheShareOfPairsInTheRightOrder() {
        for (int round = 0; round < 200; round++) {
            double[] septic = scores(1 + random.nextInt(20)), healthy = scores(1 + random.nextInt(60));
            double sum = 0;
            for (double s : septic) for (double h : healthy) sum += s > h ? 1 : s == h ? 0.5 : 0;
            double expected = sum / (septic.length * healthy.length);
            assertEquals(expected, Ranking.auc(septic, healthy), 1e-12);
            assertEquals(expected, Ranking.withSpread(septic, healthy).auc(), 1e-12);
        }
    }

    @Test
    void theVarianceIsWhatDrawingAgainAndAgainGives() {
        double[] septic = random.doubles(400).map(Math::sqrt).toArray(), healthy = random.doubles(4000).toArray();
        var spread = Ranking.withSpread(septic, healthy);
        int m = 40, n = 300, rounds = 4000;
        double sum = 0, squares = 0;
        for (int r = 0; r < rounds; r++) {
            double a = Ranking.auc(pick(septic, m), pick(healthy, n));
            sum += a;
            squares += a * a;
        }
        double seen = squares / rounds - (sum / rounds) * (sum / rounds);
        assertEquals(1, (spread.septicSpread() / m + spread.healthySpread() / n) / seen, 0.1);
    }

    @Test
    void addingPeriodsUpKeepsCountsAndWeighsTheAuc() {
        Tally sum = Tally.sum(List.of(new Tally(10, 4, 2, 1, 0.5), new Tally(10, 3, 5, 3, 0.9), new Tally(5, 0, 0, 0, Double.NaN)));
        assertEquals(new Tally(25, 7, 7, 4, (0.5 * 16 + 0.9 * 25) / 41), sum);
    }

    private double[] pick(double[] from, int n) {
        return random.ints(n, 0, from.length).mapToDouble(i -> from[i]).toArray();
    }
}
