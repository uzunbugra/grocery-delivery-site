package tr.edu.grocery;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

public final class App {
    private App() {
    }

    /** System property read once by the JDK HTTP server when the first server is created. */
    static final String NODELAY_PROPERTY = "sun.net.httpserver.nodelay";

    public static void main(String[] args) throws IOException {
        enableTcpNoDelay();
        Map<String, String> env = System.getenv();
        int port = Integer.parseInt(env.getOrDefault("PORT", "8080"));
        Catalogue catalogue = Catalogue.fromEnvironment(env);
        Path database = databasePath(env);
        SqliteReservationStore store = SqliteReservationStore.open(database, catalogue, List.of());
        HttpServer server = createServer(new InetSocketAddress("0.0.0.0", port), catalogue, store, Clock.systemUTC());
        Runtime.getRuntime().addShutdownHook(new Thread(() -> server.stop(1)));
        server.start();
        System.out.println("Using database " + database.toAbsolutePath());
        System.out.println("Listening on port " + server.getAddress().getPort());
    }

    /**
     * Turns on {@code TCP_NODELAY} for the JDK HTTP server (GDS-21, ADR-0002). Without it, small
     * responses can wait about 40 ms for delayed ACKs. A value passed with {@code -D} is kept, so
     * {@code -Dsun.net.httpserver.nodelay=false} switches it off again. Must run before the first
     * {@code HttpServer.create}, because the JDK reads the property only once.
     */
    static void enableTcpNoDelay() {
        if (System.getProperty(NODELAY_PROPERTY) == null) {
            System.setProperty(NODELAY_PROPERTY, "true");
        }
    }

    /** {@code DATABASE_PATH}, or {@code data/grocery.db} relative to the working directory. */
    static Path databasePath(Map<String, String> env) {
        String configured = env.get("DATABASE_PATH");
        return configured == null || configured.isBlank() ? Path.of("data", "grocery.db") : Path.of(configured);
    }

    /** Without a store: availability comes from the seed. Used by tests that need no database. */
    static HttpServer createServer(InetSocketAddress address) throws IOException {
        return createServer(address, Catalogue.fromEnvironment(System.getenv()));
    }

    static HttpServer createServer(InetSocketAddress address, Catalogue catalogue) throws IOException {
        return createServer(address, catalogue, new SlotSchedule(Clock.systemUTC(), slotId -> 0));
    }

    /** With a fixed slot schedule. Used by slot tests that control the clock and usage. */
    static HttpServer createServer(InetSocketAddress address, Catalogue catalogue, SlotSchedule slots)
            throws IOException {
        return createServer(address, catalogue, null, Clock.systemUTC(), slots);
    }

    /** With a store: every request sees the committed stock and slot usage (ADR-0001). */
    static HttpServer createServer(InetSocketAddress address, Catalogue catalogue, ReservationStore store)
            throws IOException {
        return createServer(address, catalogue, store, Clock.systemUTC());
    }

    static HttpServer createServer(InetSocketAddress address, Catalogue catalogue, ReservationStore store,
                                   Clock clock) throws IOException {
        return createServer(address, catalogue, store, clock,
                new SlotSchedule(clock, store::slotUsage));
    }

    /** Production schedule seeds rolling windows and reconciles CR-02 before advertising them. */
    static HttpServer createServer(InetSocketAddress address, Catalogue catalogue,
            SqliteReservationStore store, Clock clock) throws IOException {
        SlotSchedule slots = new SlotSchedule(clock, store::slotUsage, store::synchronizeSlots);
        // Fail startup rather than advertise capacity inconsistent with existing reservations.
        slots.offers();
        return createServer(address, catalogue, store, clock, slots);
    }

    private static HttpServer createServer(InetSocketAddress address, Catalogue catalogue,
                                           ReservationStore store, Clock clock, SlotSchedule slots) throws IOException {
        Supplier<Catalogue> currentCatalogue = store == null
                ? () -> catalogue : () -> catalogue.withStock(store.stockLevels());
        byte[] page;
        try (InputStream input = App.class.getResourceAsStream("/web/index.html")) {
            if (input == null) {
                throw new IOException("Packaged home page is missing");
            }
            page = input.readAllBytes();
        }

        HttpServer server = HttpServer.create(address, 0);
        server.createContext("/api/cart/validate", new CartApi(currentCatalogue));
        var sessionApi = new SessionApi(new CustomerSessions(clock));
        server.createContext(SessionApi.PATH, sessionApi);
        if (store != null) {
            server.createContext(OrdersApi.PATH, new OrdersApi(store, sessionApi, new OrderPlacement(catalogue, store, clock), clock));
        }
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
                            currentCatalogue.get().toJson().getBytes(StandardCharsets.UTF_8));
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
