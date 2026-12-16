package tr.edu.grocery;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CatalogueApiTest {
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

    @Test
    void returnsProductsWithPriceCurrencyAndAvailabilityButNotStockCounts() throws Exception {
        start(new Catalogue("TRY", List.of(
                new Product("A1", "Apple", 150, 3),
                new Product("B2", "Bread", 0, 0))));

        HttpResponse<String> response = get("/api/products");

        assertEquals(200, response.statusCode());
        assertEquals("application/json; charset=utf-8",
                response.headers().firstValue("Content-Type").orElseThrow());
        assertEquals("{\"currency\":\"TRY\",\"products\":["
                + "{\"productId\":\"A1\",\"name\":\"Apple\",\"unitPriceMinor\":150,\"currency\":\"TRY\",\"inStock\":true},"
                + "{\"productId\":\"B2\",\"name\":\"Bread\",\"unitPriceMinor\":0,\"currency\":\"TRY\",\"inStock\":false}"
                + "]}", response.body());
    }

    @Test
    void returnsAnEmptyListForAnEmptyCatalogue() throws Exception {
        start(new Catalogue("TRY", List.of()));

        HttpResponse<String> response = get("/api/products");

        assertEquals(200, response.statusCode());
        assertEquals("{\"currency\":\"TRY\",\"products\":[]}", response.body());
    }

    @Test
    void escapesProductNamesAsJsonStrings() throws Exception {
        start(new Catalogue("TRY", List.of(new Product("Q1", "Say \"çay\"\n\\ tea", 100, 1))));

        assertEquals("{\"currency\":\"TRY\",\"products\":["
                + "{\"productId\":\"Q1\",\"name\":\"Say \\\"çay\\\"\\n\\\\ tea\",\"unitPriceMinor\":100,"
                + "\"currency\":\"TRY\",\"inStock\":true}]}", get("/api/products").body());
    }

    @Test
    void defaultServerReturnsTheSameSeededCatalogueOnEveryRequest() throws Exception {
        server = App.createServer(new InetSocketAddress("127.0.0.1", 0));
        server.start();

        String first = get("/api/products").body();

        assertEquals(first, get("/api/products").body());
        assertTrue(first.startsWith("{\"currency\":\"TRY\",\"products\":[{\"productId\":\"P01\""));
        assertTrue(first.contains("\"inStock\":false"));
        assertFalse(first.contains("availableStock"));
    }

    @Test
    void rejectsNonGetRequests() throws Exception {
        start(new Catalogue("TRY", List.of()));

        HttpResponse<String> response = send("POST", "/api/products");

        assertEquals(405, response.statusCode());
        assertEquals("GET", response.headers().firstValue("Allow").orElseThrow());
    }

    private void start(Catalogue catalogue) throws Exception {
        server = App.createServer(new InetSocketAddress("127.0.0.1", 0), catalogue);
        server.start();
    }

    private HttpResponse<String> get(String path) throws Exception {
        return send("GET", path);
    }

    private HttpResponse<String> send(String method, String path) throws Exception {
        URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(5))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
    @Test
    void packagedCatalogueExposesAllOneHundredProductsWithoutStockCounts() throws Exception {
        start(Catalogue.seeded());
        HttpResponse<String> response = get("/api/products");
        assertEquals(200, response.statusCode());
        var products = com.google.gson.JsonParser.parseString(response.body()).getAsJsonObject()
                .getAsJsonArray("products");
        assertEquals(100, products.size());
        assertEquals("P01", products.get(0).getAsJsonObject().get("productId").getAsString());
        assertEquals("P100", products.get(99).getAsJsonObject().get("productId").getAsString());
        for (var item : products) {
            assertEquals(java.util.Set.of("productId", "name", "unitPriceMinor", "currency", "inStock"),
                    item.getAsJsonObject().keySet());
        }
        assertFalse(products.get(99).getAsJsonObject().get("inStock").getAsBoolean());
    }

}
