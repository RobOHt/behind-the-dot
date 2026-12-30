package dev.robinzhong.dot.web;

import static org.junit.jupiter.api.Assertions.*;

import com.atlassian.oai.validator.OpenApiInteractionValidator;
import com.atlassian.oai.validator.model.Request;
import com.atlassian.oai.validator.model.SimpleRequest;
import com.atlassian.oai.validator.model.SimpleResponse;
import dev.robinzhong.dot.engine.Pool;
import java.io.*;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;
import java.util.zip.GZIPInputStream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** The running service on a real Postgres. Every answer is also checked against openapi.yaml. */
@Testcontainers
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ApiTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:18-alpine");

    @LocalServerPort
    int port;

    static final HttpClient http = HttpClient.newHttpClient();
    static final JsonMapper json = new JsonMapper();
    static final OpenApiInteractionValidator contract = OpenApiInteractionValidator.createFor(Path.of("openapi.yaml").toUri().toString()).build();
    static final Map<String, Integer> YEARS = Map.of("steady", 2, "second-hospital", 3, "labs-missing", 4, "fahrenheit", 5);
    static final LocalDate START = LocalDate.parse("2026-01-05");

    /** A patient straight from the files, without the database. */
    record Row(int id, int minute, int hours, int onset, TreeMap<Integer, Float> scores) {
        boolean known(long now) {
            return minute + 60L * (onset > 0 ? onset : hours) <= now;
        }

        /** The scores that count, those before the onset. An onset that nobody knows of yet lies ahead anyway. */
        private Collection<Map.Entry<Integer, Float>> counted(long now) {
            int until = (int) Math.min(9999, Math.floorDiv(now - minute, 60L));
            return scores.headMap(until, true).entrySet().stream().filter(s -> onset == 0 || s.getKey() < onset).toList();
        }

        float peak(long now) {
            return counted(now).stream().map(Map.Entry::getValue).max(Float::compare).orElse(0f);
        }

        Integer firstFlag(long now) {
            return counted(now).stream().filter(s -> s.getValue() >= 0.06f).map(Map.Entry::getKey).findFirst().orElse(null);
        }
    }

    static final Map<Integer, List<Row>> rows = new HashMap<>();

    @BeforeAll
    static void readFiles() throws IOException {
        Map<Integer, TreeMap<Integer, Float>> scores = new HashMap<>();
        lines("scores.csv.gz", c -> scores.computeIfAbsent(Integer.valueOf(c[0]), k -> new TreeMap<>()).put(Integer.valueOf(c[1]), Float.valueOf(c[2])));
        lines("calendar.csv.gz", c -> {
            rows.computeIfAbsent(Integer.valueOf(c[1]), k -> new ArrayList<>()).add(new Row(Integer.parseInt(c[0]), Integer.parseInt(c[3]),
                    Integer.parseInt(c[6]), c[7].isEmpty() ? 0 : Integer.parseInt(c[7]), scores.get(Integer.valueOf(c[0]))));
        });
    }

    private static void lines(String file, java.util.function.Consumer<String[]> each) throws IOException {
        try (var in = new BufferedReader(new InputStreamReader(new GZIPInputStream(Files.newInputStream(Path.of("../data", file)))))) {
            in.readLine();
            for (String line; (line = in.readLine()) != null; ) each.accept(line.split(",", -1));
        }
    }

    private JsonNode get(String path, int status) {
        try {
            HttpResponse<String> answer = http.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(), HttpResponse.BodyHandlers.ofString());
            assertEquals(status, answer.statusCode(), answer.body());
            var response = SimpleResponse.Builder.status(status).withContentType(answer.headers().firstValue("content-type").orElseThrow()).withBody(answer.body()).build();
            var report = contract.validateResponse(URI.create(path).getPath(), Request.Method.GET, response);
            assertFalse(report.hasErrors(), () -> report.getMessages().toString());
            return json.readTree(answer.body());
        } catch (IOException | InterruptedException e) {
            throw new AssertionError(e);
        }
    }

    /** The heart of it. The SQL has to give what a slow and simple count over the files gives, on any day. */
    @ParameterizedTest
    @CsvSource({"steady,,1", "steady,2026-02-10,1", "second-hospital,2026-07-20,1", "second-hospital,,4", "labs-missing,2026-11-03,2", "fahrenheit,2026-08-31,1", "fahrenheit,2026-01-06,4"})
    void chartsAgreeWithTheFiles(String slug, String asOf, int weeks) {
        JsonNode body = get("/api/cohorts/" + slug + "/dashboard?weeksPerDot=" + weeks + (asOf == null ? "" : "&asOf=" + asOf), 200);
        long now = (asOf == null ? 9999 : java.time.temporal.ChronoUnit.DAYS.between(START, LocalDate.parse(asOf))) * 1440;
        int dots = body.get("charts").get(0).get("dots").size();
        assertEquals(Math.min(52 / weeks, (int) Math.ceil(now / (weeks * 10080.0))), dots);
        for (int i = 0; i < dots; i++) {
            int open = 0, flagged = 0, caught = 0, admitted = 0, flaggedSoFar = 0;
            List<Float> septic = new ArrayList<>(), healthy = new ArrayList<>();
            for (Row r : rows.get(YEARS.get(slug))) {
                if (r.minute / (weeks * 10080) != i) continue;
                if (now <= r.minute) continue;
                admitted++;
                boolean known = r.known(now);
                float peak = r.peak(now);
                if (peak >= 0.06f) flaggedSoFar++;
                if (!known) {
                    open++;
                    continue;
                }
                (r.onset > 0 ? septic : healthy).add(peak);
                if (peak >= 0.06f) {
                    flagged++;
                    if (r.onset > 0) caught++;
                }
            }
            double pairs = 0;
            for (float s : septic) for (float h : healthy) pairs += s > h ? 1 : s == h ? 0.5 : 0;
            String where = slug + " " + asOf + " dot " + i;
            JsonNode precision = dot(body, 0, i), recall = dot(body, 1, i), auc = dot(body, 2, i), rate = dot(body, 3, i);
            assertEquals(open, rate.get("open").asInt(), where);
            assertEquals(admitted, rate.get("patients").asInt(), where);
            assertEquals(admitted, rate.get("size").asInt(), where);
            assertEquals(flaggedSoFar, rate.get("hits").asInt(), where);
            assertEquals(flagged, precision.get("size").asInt(), where);
            assertEquals(caught, precision.get("hits").asInt(), where);
            assertEquals(septic.size(), recall.get("size").asInt(), where);
            assertEquals(caught, recall.get("hits").asInt(), where);
            if (septic.isEmpty() || healthy.isEmpty()) assertNull(auc.get("value"), where);
            else assertEquals(pairs / septic.size() / healthy.size(), auc.get("value").asDouble(), 1e-9, where);
        }
    }

    private static JsonNode dot(JsonNode body, int chart, int i) {
        return body.get("charts").get(chart).get("dots").get(i);
    }

    /** The findings page says so. */
    @Test
    void precisionReadsTooLowOnMostMondays() {
        JsonNode whole = get("/api/cohorts/steady/dashboard", 200);
        int low = 0;
        for (int week = 0; week < 52; week++) {
            JsonNode monday = get("/api/cohorts/steady/dashboard?asOf=" + START.plusWeeks(week + 1), 200);
            if (dot(monday, 0, week).get("value").asDouble() < dot(whole, 0, week).get("value").asDouble()) low++;
        }
        assertEquals(41, low);
    }

    @Test
    void onlyJudgedDotsRaiseAnAlarm() {
        JsonNode body = get("/api/cohorts/steady/dashboard?rule=standard-error-band&deviations=1&asOf=2026-06-15", 200);
        for (JsonNode chart : body.get("charts")) {
            JsonNode dots = chart.get("dots");
            assertEquals("waiting", dots.get(dots.size() - 1).get("state").asString());
            assertFalse(dots.get(dots.size() - 1).get("alarm").asBoolean());
            assertEquals("judged", dots.get(dots.size() - 2).get("state").asString());
        }
        // On Wednesday two days have passed, which is enough for the alert rate and for nothing else.
        JsonNode wednesday = get("/api/cohorts/steady/dashboard?asOf=2026-06-17", 200);
        assertEquals("waiting", dot(wednesday, 0, 22).get("state").asString());
        assertEquals("judged", dot(wednesday, 3, 22).get("state").asString());
        JsonNode midweek = get("/api/cohorts/steady/dashboard?asOf=2026-06-17", 200).get("charts").get(0).get("dots");
        assertEquals("running", midweek.get(midweek.size() - 1).get("state").asString());
    }

    /** Fixed answers for a few charts. The first is the picture at the top of the README. */
    @Test
    void raisesTheseAlarms() {
        JsonNode narrow = get("/api/cohorts/steady/dashboard?rule=standard-error-band&deviations=2", 200);
        assertEquals(List.of(40, 34, 42, 36), alarms(narrow, "alarm").stream().map(List::size).toList());
        JsonNode mine = get("/api/cohorts/steady/dashboard?falseAlarms=2&recentWeeks=8", 200);
        assertEquals(List.of(List.of(), List.of(), List.of(), List.of()), alarms(mine, "alarm"));
        JsonNode heat = get("/api/cohorts/fahrenheit/dashboard?falseAlarms=2&recentWeeks=8", 200);
        assertEquals(java.util.stream.IntStream.range(26, 52).boxed().toList(), alarms(heat, "alarm").get(3));
        assertEquals(List.of(25, 18, 7, 26), alarms(heat, "trendAlarm").stream().map(List::size).toList());
        assertEquals(List.of(2, 43, 47, 48), alarms(get("/api/cohorts/second-hospital/dashboard?rule=period-band&deviations=3", 200), "alarm").get(0));
        for (JsonNode body : List.of(narrow, mine, heat)) {
            for (JsonNode chart : body.get("charts")) {
                for (JsonNode d : chart.get("dots")) {
                    double v = d.get("value").asDouble();
                    assertEquals(v < d.get("low").asDouble() - 1e-9 || v > d.get("high").asDouble() + 1e-9, d.get("alarm").asBoolean());
                }
            }
        }
        // 7 of 27 against 219 of 712 in the validation set, from scipy.stats.betabinom
        assertEquals(3 / 27.0, dot(get("/api/cohorts/steady/dashboard?falseAlarms=2", 200), 0, 0).get("low").asDouble(), 1e-12);
        assertEquals(15 / 27.0, dot(get("/api/cohorts/steady/dashboard?falseAlarms=2", 200), 0, 0).get("high").asDouble(), 1e-12);
    }

    private static List<List<Integer>> alarms(JsonNode body, String kind) {
        List<List<Integer>> out = new ArrayList<>();
        for (JsonNode chart : body.get("charts")) {
            List<Integer> at = new ArrayList<>();
            for (JsonNode d : chart.get("dots")) if (d.get(kind).asBoolean()) at.add(d.get("index").asInt());
            out.add(at);
        }
        return out;
    }

    @ParameterizedTest
    @CsvSource({"second-hospital,35,", "labs-missing,29,2026-08-04", "steady,0,2026-01-09"})
    void everyPatientIsInTheRightGroup(String slug, int week, String asOf) {
        long now = (asOf == null ? 9999 : java.time.temporal.ChronoUnit.DAYS.between(START, LocalDate.parse(asOf))) * 1440;
        JsonNode stays = get("/api/cohorts/" + slug + "/dots/" + week + "/stays" + (asOf == null ? "" : "?asOf=" + asOf), 200);
        Map<Integer, Row> expected = new HashMap<>();
        for (Row r : rows.get(YEARS.get(slug))) if (r.minute / 10080 == week && r.minute < now) expected.put(r.id, r);
        assertEquals(expected.size(), stays.size());
        Set<String> groups = new HashSet<>();
        for (JsonNode s : stays) {
            Row r = expected.get(s.get("id").asInt());
            Integer flag = r.firstFlag(now);
            String group = !r.known(now) ? "open" : r.onset > 0 ? (flag != null ? "caught" : "missed") : flag != null ? "false_alarm" : "quiet";
            groups.add(group);
            assertEquals(group, s.get("group").asString());
            assertEquals(flag != null, s.get("flagged").asBoolean());
            assertEquals(flag, s.get("flaggedAtHour") == null ? null : s.get("flaggedAtHour").asInt());
            assertEquals(r.known(now) && r.onset > 0 ? r.onset : null, s.get("onsetHour") == null ? null : s.get("onsetHour").asInt());
            if (s.get("peak") != null) assertEquals(r.peak(now), s.get("peak").floatValue());
        }
        assertTrue(groups.size() >= 4 || week == 0, groups.toString());
    }

    @Test
    void thePatientsBehindADotAddUpToIt() {
        JsonNode dot = dot(get("/api/cohorts/labs-missing/dashboard?asOf=2026-08-04", 200), 1, 29);
        JsonNode stays = get("/api/cohorts/labs-missing/dots/29/stays?asOf=2026-08-04", 200);
        Map<String, Integer> groups = new HashMap<>();
        stays.forEach(s -> groups.merge(s.get("group").asString(), 1, Integer::sum));
        assertEquals(dot.get("patients").asInt(), stays.size());
        assertEquals(dot.get("open").asInt(), groups.get("open"));
        assertEquals(dot.get("hits").asInt(), groups.getOrDefault("caught", 0));
        assertEquals(dot.get("size").asInt(), groups.getOrDefault("caught", 0) + groups.getOrDefault("missed", 0));
    }

    @Test
    void scoresStopAtTheChosenDay() {
        Row late = rows.get(2).stream().filter(r -> r.hours > 100).findFirst().orElseThrow();
        LocalDate day = START.plusDays(late.minute / 1440 + 2);
        JsonNode then = get("/api/stays/" + late.id + "/scores?asOf=" + day, 200), whole = get("/api/stays/" + late.id + "/scores", 200);
        assertEquals(late.scores.size(), whole.get("scores").size());
        assertEquals(late.scores.lastKey(), whole.get("scores").get(late.scores.size() - 1).get("hour").asInt());
        then.get("scores").forEach(x -> assertTrue(x.get("hour").asInt() <= 48));
        get("/api/stays/" + late.id + "/scores?asOf=" + START, 404);
        assertEquals(late.scores.size(), get("/api/stays/" + late.id + "/scores?asOf=%2B999999999-12-31", 200).get("scores").size());
    }

    @Test
    void theValidationSetGivesTheSameBaselineAsTheEngine() throws IOException {
        JsonNode charts = get("/api/cohorts/steady/dashboard", 200).get("charts");
        Pool pool = Pool.read(new FileInputStream("../data/stays.csv.gz"));
        var validation = pool.firstHospital.subList(pool.firstHospital.size() - 4000, pool.firstHospital.size());
        var tally = Pool.tally(validation, Pool.Feed.NORMAL);
        assertEquals(tally.auc(), charts.get(2).get("expected").asDouble(), 1e-9);
        assertEquals((double) tally.caught() / tally.septic(), charts.get(1).get("expected").asDouble(), 1e-12);
    }

    @Test
    void previewsAnAlert() {
        JsonNode narrow = get("/api/alert-preview?rule=standard-error-band&deviations=2", 200), mine = get("/api/alert-preview?falseAlarms=2&recentWeeks=8", 200);
        assertTrue(narrow.get("falseAlarms").asDouble() > 100);
        assertTrue(mine.get("falseAlarms").asDouble() < 2.5);
        // In Fahrenheit everybody is flagged, and only the alert rate can show that after nine days.
        JsonNode heat = mine.get("changes").get(2);
        assertEquals("fahrenheit", heat.get("change").asString());
        assertEquals("alert_rate", heat.get("firstChart").asString());
        assertEquals(9, heat.get("medianDays").asInt());
        assertEquals("alert_rate", mine.get("changes").get(0).get("firstChart").asString());
        assertTrue(get("/api/alert-preview?rule=period-band&deviations=1", 200).get("falseAlarms").asDouble()
                > 10 * get("/api/alert-preview?rule=period-band&deviations=3", 200).get("falseAlarms").asDouble());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/cohorts/steady/dashboard?weeksPerDot=3", "/api/cohorts/steady/dashboard?asOf=2020-01-01", "/api/cohorts/steady/dashboard?asOf=soon",
        "/api/cohorts/steady/dashboard?rule=none", "/api/cohorts/steady/dashboard?falseAlarms=0", "/api/cohorts/steady/dashboard?falseAlarms=NaN",
        "/api/cohorts/steady/dashboard?rule=period-band&deviations=9", "/api/cohorts/steady/dashboard?recentWeeks=5", "/api/cohorts/steady/dots/52/stays",
        "/api/cohorts/steady/dots/13/stays?weeksPerDot=4", "/api/cohorts/steady/dots/x/stays", "/api/alert-preview?patientsPerWeek=100000", "/api/stays/0/scores",
        "/api/stays/5000/scores?asOf=-999999999-01-01"})
    void saysWhatIsWrongWithAQuestion(String path) {
        assertEquals(400, get(path, 400).get("status").asInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/cohorts/nope/dashboard", "/api/cohorts/validation/dashboard", "/api/stays/99999999/scores"})
    void doesNotFindWhatIsNotThere(String path) {
        get(path, 404);
    }
}
