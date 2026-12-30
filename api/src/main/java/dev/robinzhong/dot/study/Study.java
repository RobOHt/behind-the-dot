package dev.robinzhong.dot.study;

import dev.robinzhong.dot.engine.*;
import java.io.FileInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Writes the numbers the page and the README quote. Run it with ./gradlew study. */
public final class Study {

    static final Map<String, Rule> RULES = new LinkedHashMap<>();

    static {
        for (int k = 1; k <= 3; k++) RULES.put("whole-set-" + k, new Rule.WholeSetBand(k));
        for (int k = 1; k <= 3; k++) RULES.put("period-" + k, new Rule.PeriodBand(k));
        for (double f : new double[] {1, 2, 4}) RULES.put("count-" + (int) f, new Rule.PatientCount(f, 0));
        for (double f : new double[] {1, 2, 4}) RULES.put("count-" + (int) f + "-recent-8", new Rule.PatientCount(f, 8));
    }

    public static void main(String[] args) throws Exception {
        int years = Integer.parseInt(args[0]);
        Pool pool;
        try (var in = new FileInputStream(args[1])) {
            pool = Pool.read(in);
        }
        var json = new StringJoiner(",\n", "{\"years\":" + years + ",\"runs\":[\n", "\n],\n\"levels\":" + levels(pool) + ",\n\"delay\":" + Delay.run(pool, years) + "}\n");
        for (int[] setting : new int[][] {{160, 160, 1}, {80, 80, 1}, {40, 40, 1}, {160, 160, 4}, {40, 160, 1}}) {
            var results = Replay.run(pool, List.copyOf(RULES.values()), setting[0], setting[1], setting[2], years, 1);
            int r = 0;
            for (String name : RULES.keySet()) json.add(line(name, setting, results.get(r++)));
        }
        Files.writeString(Path.of(args[2]), json.toString());
    }

    /** What the four metrics really are in each situation, over all recorded patients. */
    private static String levels(Pool pool) {
        return "{\"before\":%s,\"second_hospital\":%s,\"labs_missing\":%s,\"fahrenheit\":%s}".formatted(
                level(Pool.tally(pool.firstHospital, Pool.Feed.NORMAL)), level(Pool.tally(pool.secondHospital, Pool.Feed.NORMAL)),
                level(Pool.tally(pool.firstHospital, Pool.Feed.LABS_MISSING)), level(Pool.tally(pool.firstHospital, Pool.Feed.FAHRENHEIT)));
    }

    private static String level(Tally t) {
        return "{\"patients\":%d,\"septic\":%d,\"precision\":%.4f,\"recall\":%.4f,\"auc\":%.4f,\"alert_rate\":%.4f}".formatted(t.patients(), t.septic(),
                t.value(Metric.PRECISION), t.value(Metric.RECALL), t.value(Metric.AUC), t.value(Metric.ALERT_RATE));
    }

    private static String line(String rule, int[] setting, Replay.Result r) {
        var noticed = new StringJoiner(",", "{", "}");
        for (var c : Replay.Change.values()) {
            var by = new StringJoiner(",", "{", "}");
            for (int m = 0; m <= Replay.ANY; m++) {
                by.add("\"%s\":{\"median\":%s,\"in1\":%.4f,\"in4\":%.4f,\"in13\":%.4f,\"in26\":%.4f}".formatted(metric(m),
                        r.medianWeeks(c, m), r.within(c, m, 1), r.within(c, m, 4), r.within(c, m, 13), r.within(c, m, 26)));
            }
            noticed.add("\"" + c.name().toLowerCase() + "\":" + by);
        }
        var alarms = new StringJoiner(",", "{", "}");
        for (int m = 0; m <= Replay.ANY; m++) alarms.add("\"%s\":%.4f".formatted(metric(m), r.falseAlarms()[m]));
        return "{\"rule\":\"%s\",\"perWeek\":%d,\"validationPerWeek\":%d,\"weeksPerDot\":%d,\"falseAlarms\":%s,\"quietYears\":%.4f,\"noticed\":%s}"
                .formatted(rule, setting[0], setting[1], setting[2], alarms, r.quietYears(), noticed);
    }

    private static String metric(int m) {
        return m == Replay.ANY ? "any" : Metric.values()[m].name().toLowerCase();
    }
}
