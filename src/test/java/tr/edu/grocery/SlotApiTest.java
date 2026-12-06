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
        start("2026-12-03T14:00:00Z", Map.of("S-20261203-19", 4));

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
}
