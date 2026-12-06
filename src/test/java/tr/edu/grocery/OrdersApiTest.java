package tr.edu.grocery;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Path;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static tr.edu.grocery.OrderPlacementContract.*;

class OrdersApiTest {
    @TempDir
    Path data;
    private final HttpClient client = HttpClient.newHttpClient();
    private HttpServer server;
    private ReservationStore store;
    private Order ada;
    private Order bora;

    @BeforeEach
    void start() throws Exception {
        var clock = Clock.fixed(NOW, ZoneOffset.UTC);
        var slot = new DeliverySlot(FUTURE.slotId(), FUTURE.start(), FUTURE.end(), 3);
        store = SqliteReservationStore.open(data.resolve("orders.db"), CATALOGUE, List.of(slot));
        var placement = new OrderPlacement(CATALOGUE, store, clock);
        var cart = List.of(new CartLine("P3", 1));
        ada = assertInstanceOf(PlacementResult.Placed.class,
                placement.place("customer-ada", cart, FUTURE.slotId(), CONTACT)).order();
        bora = assertInstanceOf(PlacementResult.Placed.class,
                placement.place("customer-bora", cart, FUTURE.slotId(), CONTACT)).order();
        server = App.createServer(new InetSocketAddress("127.0.0.1", 0), CATALOGUE, store, clock);
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void missingSessionCannotListReadOrCancelWithRequestSuppliedIdentity() throws Exception {
        var before = store.snapshot();
        assertEquals(401, send(request("/api/orders?ownerId=customer-ada")
                .header("X-Customer-Id", "customer-ada").GET()).statusCode());
        assertEquals(401, send(request(path(ada)).header("X-Customer-Id", "customer-ada").GET()).statusCode());
        assertEquals(404, cancel(ada, null).statusCode());
        assertEquals(before, store.snapshot());
    }

    @Test
    void listsAndReadsOnlyTheAuthenticatedCustomersOrders() throws Exception {
        String cookie = signInAsAda();
        var list = send(request("/api/orders?ownerId=customer-bora").header("Cookie", cookie)
                .header("X-Customer-Id", "customer-bora").GET());
        assertEquals(200, list.statusCode());
        var orders = JsonParser.parseString(list.body()).getAsJsonObject().getAsJsonArray("orders");
        assertEquals(1, orders.size());
        assertEquals(ada.reference(), orders.get(0).getAsJsonObject().get("reference").getAsString());

        var detail = send(request(path(ada)).header("Cookie", cookie).GET());
        assertEquals("no-store", detail.headers().firstValue("Cache-Control").orElseThrow());
        assertEquals(200, detail.statusCode());
        var order = JsonParser.parseString(detail.body()).getAsJsonObject();
        assertTrue(order.get("canCancel").getAsBoolean());
        assertEquals("2026-12-10T12:00:00+03:00", order.get("cancellableUntil").getAsString());
        assertFalse(order.has("ownerId"));
        assertFalse(order.has("deliveryAddress"));
        assertFalse(order.has("deliveryPhone"));

        var other = send(request(path(bora)).header("Cookie", cookie).GET());
        var unknown = send(request("/api/orders/ORD-999999").header("Cookie", cookie).GET());
        assertEquals(404, other.statusCode());
        assertEquals(unknown.body(), other.body());
    }

    @Test
    void cancelsThroughTheSessionAndKeepsCancelledOrdersVisible() throws Exception {
        String cookie = signInAsAda();
        var before = store.snapshot();
        var other = cancel(bora, cookie);
        assertEquals(404, other.statusCode());
        assertEquals(other.body(), cancel(ada, null).body());
        var unknown = send(request("/api/orders/ORD-999999/cancel").header("Cookie", cookie)
                .POST(HttpRequest.BodyPublishers.noBody()));
        assertEquals(other.body(), unknown.body());
        assertEquals(before, store.snapshot());

        var cancelled = cancel(ada, cookie);
        assertEquals(200, cancelled.statusCode());
        assertEquals("CANCELLED", JsonParser.parseString(cancelled.body()).getAsJsonObject()
                .get("status").getAsString());
        assertEquals(19, store.availableStock("P3"));
        assertEquals(1, store.slotUsage(FUTURE.slotId()));
        var after = store.snapshot();
        assertEquals(cancelled.body(), cancel(ada, cookie).body());
        assertEquals(after, store.snapshot());

        var list = send(request("/api/orders").header("Cookie", cookie).GET());
        assertTrue(list.body().contains("CANCELLED"));
        assertFalse(list.body().contains(bora.reference()));
    }

    @Test
    void rejectsAnOwnersLateCancellationWithoutChangingReservations() throws Exception {
        server.stop(0);
        server = App.createServer(new InetSocketAddress("127.0.0.1", 0), CATALOGUE, store,
                Clock.fixed(NOW.plusSeconds(1), ZoneOffset.UTC));
        server.start();
        String cookie = signInAsAda();
        var before = store.snapshot();

        var response = cancel(ada, cookie);

        assertEquals(409, response.statusCode());
        assertTrue(response.body().contains("CANCELLATION_NOT_ALLOWED"));
        assertEquals(before, store.snapshot());
    }

    @Test
    void listsTheNewestOrderFirstWithoutIncludingOtherCustomers() throws Exception {
        var placement = new OrderPlacement(CATALOGUE, store, Clock.fixed(NOW, ZoneOffset.UTC));
        var newest = assertInstanceOf(PlacementResult.Placed.class,
                placement.place("customer-ada", List.of(new CartLine("P3", 1)), FUTURE.slotId(), CONTACT)).order();
        var response = send(request("/api/orders").header("Cookie", signInAsAda()).GET());

        assertEquals(200, response.statusCode());
        var orders = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("orders");
        assertEquals(2, orders.size());
        // The database counter orders references even for orders created in the same millisecond.
        assertEquals(newest.reference(), orders.get(0).getAsJsonObject().get("reference").getAsString());
        assertEquals(ada.reference(), orders.get(1).getAsJsonObject().get("reference").getAsString());
    }

    @Test
    void reconstructsTheEndOfALegacyOrderAndIncludesTheExactEndBoundary() throws Exception {
        Order legacy = store.inTransaction(tx -> {
            tx.reserveStock("P3", 1);
            tx.reserveSlot(FUTURE.slotId());
            var order = new Order(tx.nextReference(), "customer-ada", FUTURE.slotId(), FUTURE.start(),
                    null, null, null, ada.lines(), ada.totalMinor(), ada.currency(), Order.Status.PLACED);
            tx.saveOrder(order);
            return order;
        });
        server.stop(0);
        server = App.createServer(new InetSocketAddress("127.0.0.1", 0), CATALOGUE, store,
                Clock.fixed(FUTURE.end(), ZoneOffset.UTC));
        server.start();

        var response = send(request(path(legacy)).header("Cookie", signInAsAda()).GET());

        assertEquals(200, response.statusCode());
        var order = JsonParser.parseString(response.body()).getAsJsonObject();
        assertTrue(order.get("createdAt").isJsonNull());
        assertEquals("2026-12-10T14:00:00+03:00", order.getAsJsonObject("slot").get("end").getAsString());
        assertTrue(order.get("deliveryWindowEnded").getAsBoolean());
        assertFalse(order.get("canCancel").getAsBoolean());
    }

    private static final String VALID_PLACEMENT = """
            {
              "items":[{"productId":"P3","quantity":1}],
              "slotId":"S1","deliveryAddress":"Demo address","deliveryPhone":"0000000000",
              "ownerId":"customer-bora"
            }
            """;

    @Test
    void unauthenticatedPlacementDoesNotReserveAnything() throws Exception {
        var before = store.snapshot();
        var response = place(null, VALID_PLACEMENT);
        assertEquals(401, response.statusCode());
        assertTrue(response.body().contains("AUTH_REQUIRED"));
        assertEquals(before, store.snapshot());
    }

    @Test
    void placementBindsOwnerFromSessionAndReturnsCreatedOrder() throws Exception {
        String cookie = signInAsAda();
        var response = place(cookie, VALID_PLACEMENT);

        assertEquals(201, response.statusCode());
        var data = JsonParser.parseString(response.body()).getAsJsonObject();
        String reference = data.get("reference").getAsString();
        assertEquals("/api/orders/" + reference, response.headers().firstValue("Location").orElseThrow());
        assertEquals("PLACED", data.get("status").getAsString());
        var saved = store.findOrder(reference).orElseThrow();
        assertEquals("customer-ada", saved.ownerId());
        assertEquals("Demo address", saved.contact().address());
        assertEquals(17, store.availableStock("P3"));
        assertEquals(3, store.slotUsage(FUTURE.slotId()));
        assertEquals(response.body(), send(request(path(saved)).header("Cookie", cookie).GET()).body());
    }

    @Test
    void placementEnforcesTheFiveUnitLimitBeforeReserving() throws Exception {
        String cookie = signInAsAda();
        var before = store.snapshot();

        var aboveLimit = place(cookie, VALID_PLACEMENT.replace("\"quantity\":1", "\"quantity\":6"));
        assertEquals(422, aboveLimit.statusCode());
        assertEquals("INVALID_QUANTITY", JsonParser.parseString(aboveLimit.body())
                .getAsJsonObject().get("code").getAsString());
        assertEquals(before, store.snapshot());

        var duplicateLines = place(cookie, """
                {"items":[{"productId":"P3","quantity":3},{"productId":"P3","quantity":3}],
                 "slotId":"S1","deliveryAddress":"Demo address","deliveryPhone":"0000000000"}
                """);
        assertEquals(422, duplicateLines.statusCode());
        assertEquals("INVALID_QUANTITY", JsonParser.parseString(duplicateLines.body())
                .getAsJsonObject().get("code").getAsString());
        assertEquals(before, store.snapshot());

        var atLimit = place(cookie, VALID_PLACEMENT.replace("\"quantity\":1", "\"quantity\":5"));
        assertEquals(201, atLimit.statusCode());
        var line = JsonParser.parseString(atLimit.body()).getAsJsonObject()
                .getAsJsonArray("items").get(0).getAsJsonObject();
        assertEquals(5, line.get("quantity").getAsInt());
        assertEquals(13, store.availableStock("P3"));
        assertEquals(3, store.slotUsage(FUTURE.slotId()));
    }

    @Test
    void placedOrderAndReservationsSurviveServerRestart() throws Exception {
        String originalCookie = signInAsAda();
        var response = place(originalCookie, VALID_PLACEMENT);
        assertEquals(201, response.statusCode());
        String path = response.headers().firstValue("Location").orElseThrow();

        server.stop(0);
        store = SqliteReservationStore.open(data.resolve("orders.db"), CATALOGUE, List.of());
        server = App.createServer(new InetSocketAddress("127.0.0.1", 0), CATALOGUE, store,
                Clock.fixed(NOW, ZoneOffset.UTC));
        server.start();

        assertEquals(401, send(request(path).header("Cookie", originalCookie).GET()).statusCode());
        var detail = send(request(path).header("Cookie", signInAsAda()).GET());
        assertEquals(200, detail.statusCode());
        assertEquals(response.body(), detail.body());
        assertEquals(17, store.availableStock("P3"));
        assertEquals(3, store.slotUsage(FUTURE.slotId()));
    }

    @Test
    void placementReportsProductAndSlotProblemsWithoutChangingReservations() throws Exception {
        var before = store.snapshot();
        String cookie = signInAsAda();
        var response = place(cookie, """
                {"items":[{"productId":"P2","quantity":1},{"productId":"P3","quantity":1.5}],
                 "deliveryAddress":"Demo","deliveryPhone":"0000000000"}
                """);
        assertEquals(422, response.statusCode());
        var details = JsonParser.parseString(response.body()).getAsJsonObject().getAsJsonArray("details");
        assertEquals(3, details.size());
        assertEquals("INVALID_QUANTITY", details.get(0).getAsJsonObject().get("code").getAsString());
        assertEquals("INSUFFICIENT_STOCK", details.get(1).getAsJsonObject().get("code").getAsString());
        assertEquals("SLOT_UNAVAILABLE", details.get(2).getAsJsonObject().get("code").getAsString());
        assertEquals(400, place(cookie, """
                {"items":[{"productId":"P3","quantity":1}],"slotId":123}
                """).statusCode());
        assertEquals(before, store.snapshot());
    }

    @Test
    void rejectsUnsupportedMediaTypeAndOversizedPlacementWithoutReserving() throws Exception {
        String cookie = signInAsAda();
        var before = store.snapshot();

        var unsupported = send(request("/api/orders").header("Cookie", cookie)
                .header("Content-Type", "text/plain")
                .POST(HttpRequest.BodyPublishers.ofString(VALID_PLACEMENT)));
        assertEquals(415, unsupported.statusCode());
        assertEquals("UNSUPPORTED_MEDIA_TYPE", JsonParser.parseString(unsupported.body())
                .getAsJsonObject().get("code").getAsString());

        // The JSON remains valid if the size limit is accidentally removed.
        var oversized = place(cookie, VALID_PLACEMENT + " ".repeat(16_384));
        assertEquals(413, oversized.statusCode());
        assertEquals("PAYLOAD_TOO_LARGE", JsonParser.parseString(oversized.body())
                .getAsJsonObject().get("code").getAsString());
        assertEquals(before, store.snapshot());
    }

    @Test
    void anEmptyCartIsRejectedWithoutSlotOrContactErrors() throws Exception {
        var before = store.snapshot();
        var response = place(signInAsAda(), """
                {"items":[]}
                """);

        assertEquals(422, response.statusCode());
        var error = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals("INVALID_CART", error.get("code").getAsString());
        assertFalse(error.has("details"));
        assertEquals(before, store.snapshot());
    }

    @Test
    void invalidContactNamesBothFieldsInOrderWithoutReserving() throws Exception {
        var before = store.snapshot();
        var response = place(signInAsAda(), """
                {"items":[{"productId":"P3","quantity":1}],"slotId":"S1","deliveryAddress":" "}
                """);

        assertEquals(422, response.statusCode());
        var error = JsonParser.parseString(response.body()).getAsJsonObject();
        assertEquals("INVALID_DELIVERY_DETAILS", error.get("code").getAsString());
        var details = error.getAsJsonArray("details");
        assertEquals(2, details.size());
        var address = details.get(0).getAsJsonObject();
        var phone = details.get(1).getAsJsonObject();
        assertEquals("INVALID_DELIVERY_DETAILS", address.get("code").getAsString());
        assertEquals("INVALID_DELIVERY_DETAILS", phone.get("code").getAsString());
        assertEquals("deliveryAddress", address.get("field").getAsString());
        assertEquals("deliveryPhone", phone.get("field").getAsString());
        assertEquals(before, store.snapshot());
    }

    private HttpResponse<String> place(String cookie, String body) throws Exception {
        var request = request("/api/orders?ownerId=customer-bora")
                .header("X-Customer-Id", "customer-bora")
                .header("Content-Type", "application/json");
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return send(request.POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    private String signInAsAda() throws Exception {
        var response = send(request("/api/session").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"username":"demo-ada","password":"demo-ada-only"}
                        """)));
        assertEquals(200, response.statusCode());
        return response.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];
    }

    private HttpResponse<String> cancel(Order order, String cookie) throws Exception {
        var request = request(path(order) + "/cancel?ownerId=customer-bora")
                .header("X-Customer-Id", "customer-bora");
        if (cookie != null) {
            request.header("Cookie", cookie);
        }
        return send(request.POST(HttpRequest.BodyPublishers.ofString("{\"ownerId\":\"customer-bora\"}")));
    }

    private static String path(Order order) {
        return "/api/orders/" + order.reference();
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
