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
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @LocalServerPort
    int port;

    static final HttpClient http = HttpClient.newHttpClient();
    static final JsonMapper json = new JsonMapper();
    static final OpenApiInteractionValidator contract = OpenApiInteractionValidator.createFor(Path.of("openapi.yaml").toUri().toString()).build();
    static final Map<String, Integer> YEARS = Map.of("steady", 2, "second-hospital", 3, "labs-missing", 4, "fahrenheit", 5);
    static final LocalDate START = LocalDate.parse("2026-01-05");

    /** A patient straight from the files, without the database. */
    record Row(int id, int minute, int hours, int onset, TreeMap<Integer, Float> scores) {}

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
            int open = 0, flagged = 0, caught = 0;
            List<Float> septic = new ArrayList<>(), healthy = new ArrayList<>();
            for (Row r : rows.get(YEARS.get(slug))) {
                if (r.minute / (weeks * 10080) != i) continue;
                var seen = r.scores.headMap((int) Math.min(9999, Math.floorDiv(now - r.minute, 60L)), true);
                if (now <= r.minute || seen.isEmpty()) continue; // not scored yet, so nobody has heard of this patient
                boolean known = r.minute + 60L * (r.onset > 0 ? r.onset : r.hours) <= now;
                if (!known) {
                    open++;
                    continue;
                }
                float peak = 0;
                for (var s : seen.entrySet()) if (r.onset == 0 || s.getKey() < r.onset) peak = Math.max(peak, s.getValue());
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
            assertEquals(septic.size() + healthy.size() + open, rate.get("patients").asInt(), where);
            assertEquals(flagged, precision.get("size").asInt(), where);
            assertEquals(caught, precision.get("hits").asInt(), where);
            assertEquals(septic.size(), recall.get("size").asInt(), where);
            assertEquals(caught, recall.get("hits").asInt(), where);
            assertEquals(flagged, rate.get("hits").asInt(), where);
            if (septic.isEmpty() || healthy.isEmpty()) assertNull(auc.get("value"), where);
            else assertEquals(pairs / septic.size() / healthy.size(), auc.get("value").asDouble(), 1e-9, where);
        }
    }

    private static JsonNode dot(JsonNode body, int chart, int i) {
        return body.get("charts").get(chart).get("dots").get(i);
    }

    @Test
    void onlyJudgedDotsRaiseAnAlarm() {
        JsonNode body = get("/api/cohorts/steady/dashboard?rule=whole-set-band&deviations=1&asOf=2026-06-15", 200);
        for (JsonNode chart : body.get("charts")) {
            JsonNode dots = chart.get("dots");
            assertEquals("waiting", dots.get(dots.size() - 1).get("state").asString());
            assertEquals("judged", dots.get(dots.size() - 2).get("state").asString());
            assertFalse(dots.get(dots.size() - 1).get("alarm").asBoolean());
        }
        JsonNode midweek = get("/api/cohorts/steady/dashboard?asOf=2026-06-17", 200).get("charts").get(0).get("dots");
        assertEquals("running", midweek.get(midweek.size() - 1).get("state").asString());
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
        JsonNode narrow = get("/api/alert-preview?rule=whole-set-band&deviations=2", 200), mine = get("/api/alert-preview?falseAlarms=2&recentWeeks=8", 200);
        assertTrue(narrow.get("falseAlarms").asDouble() > 100);
        assertTrue(mine.get("falseAlarms").asDouble() < 2.5);
        assertEquals(3, mine.get("changes").size());
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "/api/cohorts/steady/dashboard?weeksPerDot=3", "/api/cohorts/steady/dashboard?asOf=2020-01-01", "/api/cohorts/steady/dashboard?asOf=soon",
        "/api/cohorts/steady/dashboard?rule=none", "/api/cohorts/steady/dashboard?falseAlarms=0", "/api/cohorts/steady/dashboard?falseAlarms=NaN",
        "/api/cohorts/steady/dashboard?rule=period-band&deviations=9", "/api/cohorts/steady/dashboard?recentWeeks=5", "/api/cohorts/steady/dots/52/stays",
        "/api/cohorts/steady/dots/13/stays?weeksPerDot=4", "/api/cohorts/steady/dots/x/stays", "/api/alert-preview?patientsPerWeek=100000", "/api/stays/0/scores"})
    void saysWhatIsWrongWithAQuestion(String path) {
        assertEquals(400, get(path, 400).get("status").asInt());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/cohorts/nope/dashboard", "/api/cohorts/validation/dashboard", "/api/stays/99999999/scores"})
    void doesNotFindWhatIsNotThere(String path) {
        get(path, 404);
    }
}
