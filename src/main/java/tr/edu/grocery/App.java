package tr.edu.grocery;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Clock;

public final class App {
    private App() {
    }

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("PORT", "8080"));
        HttpServer server = createServer(new InetSocketAddress("0.0.0.0", port));
        Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(1)));
        server.start();
        System.out.println("Listening on port " + server.getAddress().getPort());
    }

    static HttpServer createServer(InetSocketAddress address) throws IOException {
        return createServer(address, Catalogue.fromEnvironment(System.getenv()));
    }

    static HttpServer createServer(InetSocketAddress address, Catalogue catalogue) throws IOException {
        return createServer(address, catalogue, new SlotSchedule(java.time.Clock.systemUTC(), slotId -> 0));
    }

    static HttpServer createServer(InetSocketAddress address, Catalogue catalogue, SlotSchedule slots)
            throws IOException {
        byte[] page;
        try (InputStream input = App.class.getResourceAsStream("/web/index.html")) {
            if (input == null) {
                throw new IOException("Packaged home page is missing");
            }
            page = input.readAllBytes();
        }

        HttpServer server = HttpServer.create(address, 0);
        server.createContext("/api/cart/validate", new CartApi(catalogue));
        var sessionApi = new SessionApi(new CustomerSessions(Clock.systemUTC()));
        server.createContext(SessionApi.PATH, sessionApi);
        server.createContext("/", exchange -> {
            try (exchange) {
                if (!"GET".equals(exchange.getRequestMethod())) {
                    exchange.getResponseHeaders().set("Allow", "GET");
                    exchange.sendResponseHeaders(405, -1);
                    return;
                }
                switch (exchange.getRequestURI().getPath()) {
                    case "/" -> respond(exchange, 200, "text/html; charset=utf-8", page);
                    case "/health" -> respond(exchange, 200, "application/json",
                            "{\"status\":\"ok\"}".getBytes(StandardCharsets.UTF_8));
                    case "/api/products" -> respond(exchange, 200, "application/json; charset=utf-8",
                            catalogue.toJson().getBytes(StandardCharsets.UTF_8));
                    case "/api/slots" -> {
                        // Availability changes with time and orders, so it is never cached.
                        exchange.getResponseHeaders().set("Cache-Control", "no-store");
                        respond(exchange, 200, "application/json; charset=utf-8",
                                slots.toJson().getBytes(StandardCharsets.UTF_8));
                    }
                    default -> exchange.sendResponseHeaders(404, -1);
                }
            }
        });
        return server;
    }

    private static void respond(HttpExchange exchange, int status, String type, byte[] body)
            throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }
}
