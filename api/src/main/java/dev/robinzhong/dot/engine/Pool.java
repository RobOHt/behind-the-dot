package dev.robinzhong.dot.engine;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/** The recorded ICU stays that replays draw from. None of them was used to train the model. */
public final class Pool {

    /** From this score on a patient is flagged. Chosen on the validation set. */
    public static final double THRESHOLD = 0.06;

    /**
     * @param onset hour in the ICU at which sepsis began, 0 if it did not
     * @param score highest score before the onset, one for each {@link Feed}
     * @param firstFlag hour of the first alert, 0 if there was none
     * @param labelledFromStart the sepsis label was on when the recording began, so the onset is only the latest possible one
     */
    public record Stay(int id, int hours, int onset, double[] score, int firstFlag, boolean labelledFromStart) {
        public boolean septic() {
            return onset > 0;
        }
    }

    public enum Feed { NORMAL, LABS_MISSING, FAHRENHEIT }

    public final List<Stay> firstHospital = new ArrayList<>();
    public final List<Stay> secondHospital = new ArrayList<>();

    public static Pool read(InputStream gzip) throws IOException {
        Pool pool = new Pool();
        try (var in = new BufferedReader(new InputStreamReader(new GZIPInputStream(gzip), StandardCharsets.UTF_8))) {
            in.readLine();
            for (String line; (line = in.readLine()) != null; ) {
                String[] c = line.split(",", -1);
                double normal = Double.parseDouble(c[5]);
                double[] score = {normal, orElse(c[6], normal), orElse(c[7], normal)};
                var stay = new Stay(Integer.parseInt(c[2]), Integer.parseInt(c[3]),
                        c[4].isEmpty() ? 0 : Integer.parseInt(c[4]), score,
                        c[8].isEmpty() ? 0 : Integer.parseInt(c[8]), c[9].equals("true"));
                (c[0].equals("A") ? pool.firstHospital : pool.secondHospital).add(stay);
            }
        }
        return pool;
    }

    private static double orElse(String value, double other) {
        return value.isEmpty() ? other : Double.parseDouble(value);
    }

    public static Tally tally(List<Stay> stays, Feed feed) {
        int flagged = 0, septic = 0, caught = 0;
        for (Stay s : stays) if (s.septic()) septic++;
        double[] ill = new double[septic], healthy = new double[stays.size() - septic];
        int i = 0, j = 0;
        for (Stay s : stays) {
            double score = s.score[feed.ordinal()];
            boolean alert = score >= THRESHOLD;
            if (alert) flagged++;
            if (s.septic()) {
                ill[i++] = score;
                if (alert) caught++;
            } else {
                healthy[j++] = score;
            }
        }
        return new Tally(stays.size(), flagged, septic, caught, Ranking.auc(ill, healthy));
    }

    public static Baseline baseline(List<Stay> stays, int perPeriod) {
        List<Tally> periods = new ArrayList<>();
        for (int k = 0; k + perPeriod <= stays.size(); k += perPeriod) {
            periods.add(tally(stays.subList(k, k + perPeriod), Feed.NORMAL));
        }
        double[] ill = stays.stream().filter(Stay::septic).mapToDouble(s -> s.score[0]).toArray();
        double[] healthy = stays.stream().filter(s -> !s.septic()).mapToDouble(s -> s.score[0]).toArray();
        var r = Ranking.withSpread(ill, healthy);
        return new Baseline(tally(stays, Feed.NORMAL), periods, r.septicSpread(), r.healthySpread());
    }
}
