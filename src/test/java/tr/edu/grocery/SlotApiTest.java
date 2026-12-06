package tr.edu.grocery;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** GDS-12: GET /api/slots (SR-06). */
class SlotApiTest {
    private static HttpClient client;
    private HttpServer server;

    @BeforeAll
    static void createClient() {
        client = HttpClient.newHttpClient();
    }

    @AfterAll
    static void closeClient() {
        client.close();
    }

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    private void start(String now, Map<String, Integer> usage) throws Exception {
        Clock clock = Clock.fixed(Instant.parse(now), ZoneOffset.UTC);
        server = App.createServer(new InetSocketAddress("127.0.0.1", 0),
                new Catalogue("TRY", List.of(new Product("P1", "Milk", 100, 1))),
                new SlotSchedule(clock, id -> usage.getOrDefault(id, 0)));
        server.start();
    }

    private HttpResponse<String> send(String method) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/api/slots"))
                .timeout(Duration.ofSeconds(5))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void listsBookableWindowsWithIstanbulTimesAndAvailability() throws Exception {
        // 17:00 in Istanbul: 18:00 and 19:00 remain today, plus 20 windows on the next two days.
        start("2026-12-03T14:00:00Z", Map.of("S-20261203-19", 3));

        HttpResponse<String> response = send("GET");

        assertEquals(200, response.statusCode());
        assertEquals("application/json; charset=utf-8",
                response.headers().firstValue("Content-Type").orElseThrow());
        assertEquals("no-store", response.headers().firstValue("Cache-Control").orElseThrow());

        JsonObject body = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals("Europe/Istanbul", body.get("timeZone").getAsString());
        JsonArray slots = body.getAsJsonArray("slots");
        assertEquals(22, slots.size());

        JsonObject first = slots.get(0).getAsJsonObject();
        assertEquals("S-20261203-18", first.get("slotId").getAsString());
        assertEquals("2026-12-03T18:00:00+03:00", first.get("start").getAsString());
        assertEquals("2026-12-03T19:00:00+03:00", first.get("end").getAsString());
        assertTrue(first.get("available").getAsBoolean());
        assertEquals(4, first.keySet().size(), "no capacity or usage counts are exposed");

        JsonObject full = slots.get(1).getAsJsonObject();
        assertEquals("S-20261203-19", full.get("slotId").getAsString());
        assertFalse(full.get("available").getAsBoolean(), "a full window is listed as unavailable");
    }

    @Test
    void rejectsOtherMethods() throws Exception {
        start("2026-12-03T14:00:00Z", Map.of());

        HttpResponse<String> response = send("POST");

        assertEquals(405, response.statusCode());
        assertEquals("GET", response.headers().firstValue("Allow").orElseThrow());
    }
    @org.junit.jupiter.api.io.TempDir
    java.nio.file.Path databaseDir;

    @Test
    void productionScheduleAndSqlitePlacementShareTheEveningCapacity() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-12-10T06:00:00Z"), ZoneOffset.UTC);
        Catalogue catalogue = new Catalogue("TRY", List.of(new Product("P1", "Milk", 100, 10)));
        SqliteReservationStore store = SqliteReservationStore.open(databaseDir.resolve("live.db"), catalogue, List.of());
        server = App.createServer(new InetSocketAddress("127.0.0.1", 0), catalogue, store, clock);
        server.start();
        String id = "S-20261210-17";
        assertEquals(3, store.inTransaction(tx -> tx.slot(id).orElseThrow().capacity()).intValue());
        OrderPlacement placement = new OrderPlacement(catalogue, store, clock);
        for (int i = 0; i < 3; i++) {
            org.junit.jupiter.api.Assertions.assertInstanceOf(PlacementResult.Placed.class,
                    placement.place("customer-" + i, List.of(new CartLine("P1", 1)), id,
                            new DeliveryContact("Synthetic address", "0000000000")));
        }
        JsonArray slots = JsonParser.parseString(send("GET").body()).getAsJsonObject().getAsJsonArray("slots");
        JsonObject evening = java.util.stream.StreamSupport.stream(slots.spliterator(), false)
                .map(e -> e.getAsJsonObject()).filter(o -> o.get("slotId").getAsString().equals(id))
                .findFirst().orElseThrow();
        assertFalse(evening.get("available").getAsBoolean());
        assertEquals(4, evening.keySet().size());
        assertEquals(3, store.slotUsage(id));
    }

    @Test
    void productionSchedulePreservesAuthenticatedOrderRoutes() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-12-10T06:00:00Z"), ZoneOffset.UTC);
        Catalogue catalogue = new Catalogue("TRY", List.of(new Product("P1", "Milk", 100, 10)));
        SqliteReservationStore store = SqliteReservationStore.open(databaseDir.resolve("routes.db"), catalogue, List.of());
        server = App.createServer(new InetSocketAddress("127.0.0.1", 0), catalogue, store, clock);
        server.start();
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/api/orders"))
                .timeout(Duration.ofSeconds(5)).GET().build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(401, response.statusCode(), "order routes must remain registered and require a session");
    }

}
