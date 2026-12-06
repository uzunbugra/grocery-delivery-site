package tr.edu.grocery;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The running service reads availability from the SQLite store (ADR-0001 action item 6). */
class PersistentAppTest {
    private static final Catalogue CATALOGUE = new Catalogue("TRY", List.of(
            new Product("A1", "Apple", 150, 1),
            new Product("B2", "Bread", 300, 3)));

    private static HttpClient client;
    private HttpServer server;

    @TempDir
    Path dir;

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

    @Test
    void catalogueShowsLiveAvailabilityFromTheStore() throws Exception {
        ReservationStore store = SqliteReservationStore.open(dir.resolve("grocery.db"), CATALOGUE, List.of());
        start(store);
        assertTrue(product("A1").get("inStock").getAsBoolean());

        reserve(store, "A1", 1);

        assertFalse(product("A1").get("inStock").getAsBoolean());
        assertTrue(product("B2").get("inStock").getAsBoolean());
    }

    @Test
    void cartValidationChecksLiveStock() throws Exception {
        ReservationStore store = SqliteReservationStore.open(dir.resolve("grocery.db"), CATALOGUE, List.of());
        start(store);
        reserve(store, "B2", 2);

        HttpResponse<String> tooMany = validate("B2", 2);
        HttpResponse<String> enough = validate("B2", 1);

        assertEquals(422, tooMany.statusCode());
        assertEquals("INSUFFICIENT_STOCK", JsonParser.parseString(tooMany.body()).getAsJsonObject()
                .getAsJsonObject("error").get("code").getAsString());
        assertEquals(200, enough.statusCode());
    }

    @Test
    void availabilitySurvivesARestart() throws Exception {
        Path file = dir.resolve("grocery.db");
        reserve(SqliteReservationStore.open(file, CATALOGUE, List.of()), "A1", 1);

        start(SqliteReservationStore.open(file, CATALOGUE, List.of()));

        assertFalse(product("A1").get("inStock").getAsBoolean());
    }

    @Test
    void databasePathDefaultsToTheDataDirectoryAndCanBeOverridden() {
        assertEquals(Path.of("data", "grocery.db"), App.databasePath(Map.of()));
        assertEquals(Path.of("/app/data/grocery.db"),
                App.databasePath(Map.of("DATABASE_PATH", "/app/data/grocery.db")));
    }

    private void start(ReservationStore store) throws Exception {
        server = App.createServer(new InetSocketAddress("127.0.0.1", 0), CATALOGUE, store);
        server.start();
    }

    private static void reserve(ReservationStore store, String productId, int quantity) {
        store.inTransaction(tx -> {
            tx.reserveStock(productId, quantity);
            return null;
        });
    }

    private JsonObject product(String productId) throws Exception {
        HttpResponse<String> response = send(HttpRequest.newBuilder(uri("/api/products")).GET());
        assertEquals(200, response.statusCode());
        for (var element : JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("products")) {
            if (element.getAsJsonObject().get("productId").getAsString().equals(productId)) {
                return element.getAsJsonObject();
            }
        }
        throw new AssertionError("Missing product " + productId);
    }

    private HttpResponse<String> validate(String productId, int quantity) throws Exception {
        String body = "{\"items\":[{\"productId\":\"" + productId + "\",\"quantity\":" + quantity + "}]}";
        return send(HttpRequest.newBuilder(uri("/api/cart/validate"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private URI uri(String path) {
        return URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
    }

    private static HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.timeout(Duration.ofSeconds(5)).build(), HttpResponse.BodyHandlers.ofString());
    }
}
