package dev.robinzhong.dot.web;

import dev.robinzhong.dot.api.AlertsApi;
import dev.robinzhong.dot.api.model.*;
import dev.robinzhong.dot.engine.*;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AlertsController implements AlertsApi {

    private static final long SEED = 2026;

    private final Pool pool;
    private final int years;

    AlertsController(Pool pool, @Value("${dot.replays}") int years) {
        this.pool = pool;
        this.years = years;
    }

    @Override
    public ResponseEntity<AlertPreview> previewAlerts(Integer weeksPerDot, RuleKind kind, Double deviations, Double falseAlarms,
                                                      Integer recentWeeks, Integer patientsPerWeek) {
        int weeks = Rules.weeks(weeksPerDot);
        int patients = Rules.allowed("patientsPerWeek", patientsPerWeek, Set.of(40, 80, 160));
        Rule rule = Rules.of(kind, deviations, falseAlarms, recentWeeks);
        var result = Replay.run(pool, List.of(rule), patients, weeks, years, SEED).getFirst();
        var byChart = Arrays.stream(Metric.values())
                .map(m -> new ChartAlarms(MonitoringController.name(m), result.falseAlarms()[m.ordinal()])).toList();
        var changes = Arrays.stream(Replay.Change.values()).map(c -> {
            // The chart that would have shown it first, going by how many replays noticed within a month.
            Metric first = Arrays.stream(Metric.values()).max(Comparator.comparingDouble(m -> result.within(c, m.ordinal(), 28))).orElseThrow();
            var noticed = new ChangeNoticed(ChangeNoticed.ChangeEnum.valueOf(c.name()), result.within(c, Replay.ANY, 28),
                    result.within(c, Replay.ANY, 182), MonitoringController.name(first));
            noticed.setMedianDays(result.medianDays(c, Replay.ANY));
            return noticed;
        }).toList();
        return ResponseEntity.ok(new AlertPreview(years, Replay.WEEKS / weeks * Metric.values().length, result.falseAlarms()[Replay.ANY],
                byChart, result.quietYears(), changes));
    }
}
