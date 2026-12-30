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
        for (int k = 1; k <= 3; k++) RULES.put("standard-error-" + k, new Rule.StandardErrorBand(k));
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
        var json = new StringJoiner(",\n", "{\"years\":" + years + ",\"runs\":[\n", "\n],\n\"levels\":" + levels(pool) + ",\n\"delay\":" + delay(pool) + "}\n");
        for (int[] setting : new int[][] {{160, 160, 1}, {80, 80, 1}, {40, 40, 1}, {160, 160, 4}, {40, 160, 1}}) {
            var results = Replay.run(pool, List.copyOf(RULES.values()), setting[0], setting[1], setting[2], years, 1);
            int r = 0;
            for (String name : RULES.keySet()) json.add(line(name, setting, results.get(r++)));
        }
        Files.writeString(Path.of(args[2]), json.toString());
    }

    /** How each number reads so many days after the end of the week, over all patients of the first hospital, 20 times. */
    private static String delay(Pool pool) {
        List<Pool.Stay> stays = Collections.nCopies(20, pool.firstHospital).stream().flatMap(List::stream).toList();
        var out = new StringJoiner(",\n", "[", "]");
        for (int days : new int[] {0, 1, 2, 3, 5, 7, 14}) {
            for (var how : Delay.Unfinished.values()) {
                var v = Delay.look(stays, days, how, new SplittableRandom(77));
                out.add(("{\"days\":%d,\"unfinished\":\"%s\",\"open\":%.4f,\"septicOpen\":%.4f,\"precision\":%.4f,\"recall\":%.4f,\"alertRate\":%.4f,"
                        + "\"finalPrecision\":%.4f,\"finalRecall\":%.4f,\"finalAlertRate\":%.4f}").formatted(days, how.name().toLowerCase(), v.open(), v.septicOpen(),
                        v.seen().value(Metric.PRECISION), v.seen().value(Metric.RECALL), v.alertRate(),
                        v.end().value(Metric.PRECISION), v.end().value(Metric.RECALL), v.end().value(Metric.ALERT_RATE)));
            }
        }
        return out.toString();
    }

    /** What the four metrics really are in each situation, over all recorded patients. */
    private static String levels(Pool pool) {
        // For these the label is on in the first recorded hour, so when their sepsis began is not really known.
        return "{\"before\":%s,\"second_hospital\":%s,\"labs_missing\":%s,\"fahrenheit\":%s,\"before_later_onset\":%s,\"second_hospital_later_onset\":%s}".formatted(
                level(Pool.tally(pool.firstHospital, Pool.Feed.NORMAL)), level(Pool.tally(pool.secondHospital, Pool.Feed.NORMAL)),
                level(Pool.tally(pool.firstHospital, Pool.Feed.LABS_MISSING)), level(Pool.tally(pool.firstHospital, Pool.Feed.FAHRENHEIT)),
                level(Pool.tally(laterOnset(pool.firstHospital), Pool.Feed.NORMAL)), level(Pool.tally(laterOnset(pool.secondHospital), Pool.Feed.NORMAL)));
    }

    private static List<Pool.Stay> laterOnset(List<Pool.Stay> stays) {
        return stays.stream().filter(s -> !s.labelledFromStart()).toList();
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
                by.add("\"%s\":{\"median\":%s,\"in28\":%.4f,\"in91\":%.4f,\"in182\":%.4f}".formatted(metric(m),
                        r.medianDays(c, m), r.within(c, m, 28), r.within(c, m, 91), r.within(c, m, 182)));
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
