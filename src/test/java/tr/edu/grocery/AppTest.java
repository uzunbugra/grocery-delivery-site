package tr.edu.grocery;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AppTest {
    private static HttpServer server;
    private static HttpClient client;

    @BeforeAll
    static void startServer() throws IOException {
        server = App.createServer(new InetSocketAddress("127.0.0.1", 0));
        server.start();
        client = HttpClient.newHttpClient();
    }

    @AfterAll
    static void stopServer() {
        if (server != null) {
            server.stop(0);
        }
        if (client != null) {
            client.close();
        }
    }

    @Test
    void returnsJsonHealthStatus() throws Exception {
        HttpResponse<String> response = request("GET", "/health");
        assertEquals(200, response.statusCode());
        assertEquals("application/json", response.headers().firstValue("Content-Type").orElseThrow());
        assertEquals("{\"status\":\"ok\"}", response.body());
    }

    @Test
    void servesThePackagedHomePage() throws Exception {
        HttpResponse<String> response = request("GET", "/");
        assertEquals(200, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("text/html"));
        assertTrue(response.body().contains("<h1>Grocery Delivery Site</h1>"));
    }

    @Test
    void rejectsUnknownPaths() throws Exception {
        assertEquals(404, request("GET", "/health/missing").statusCode());
    }

    @Test
    void rejectsNonGetRequests() throws Exception {
        HttpResponse<String> response = request("POST", "/health");
        assertEquals(405, response.statusCode());
        assertEquals("GET", response.headers().firstValue("Allow").orElseThrow());
    }

    @Test
    void enablesTcpNoDelayUnlessSetExplicitly() {
        String original = System.getProperty(App.NODELAY_PROPERTY);
        try {
            System.clearProperty(App.NODELAY_PROPERTY);
            App.enableTcpNoDelay();
            assertEquals("true", System.getProperty(App.NODELAY_PROPERTY));

            System.setProperty(App.NODELAY_PROPERTY, "false");
            App.enableTcpNoDelay();
            assertEquals("false", System.getProperty(App.NODELAY_PROPERTY));
        } finally {
            if (original == null) {
                System.clearProperty(App.NODELAY_PROPERTY);
            } else {
                System.setProperty(App.NODELAY_PROPERTY, original);
            }
        }
    }

    private HttpResponse<String> request(String method, String path) throws Exception {
        URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path);
        HttpRequest request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(5))
                .method(method, HttpRequest.BodyPublishers.noBody())
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
