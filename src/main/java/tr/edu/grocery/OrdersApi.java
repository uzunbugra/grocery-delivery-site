package tr.edu.grocery;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

final class OrdersApi implements HttpHandler {
    static final String PATH = "/api/orders";
    private static final Pattern ORDER_PATH = Pattern.compile(PATH + "/([^/]+)(/cancel)?");
    private static final Gson JSON = new GsonBuilder().serializeNulls().create();
    private static final DateTimeFormatter ISTANBUL_TIME = DateTimeFormatter.ISO_OFFSET_DATE_TIME
            .withZone(ZoneId.of("Europe/Istanbul"));
    private static final Comparator<Order> NEWEST_FIRST = Comparator
            .comparingInt((Order order) -> order.reference().length()).thenComparing(Order::reference).reversed();

    private final ReservationStore store;
    private final SessionApi sessions;
    private final Clock clock;
    private final OrderCancellation cancellation;

    OrdersApi(ReservationStore store, SessionApi sessions, Clock clock) {
        this.store = store;
        this.sessions = sessions;
        this.clock = clock;
        this.cancellation = new OrderCancellation(store, clock);
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            String path = exchange.getRequestURI().getPath();
            var match = ORDER_PATH.matcher(path);
            boolean list = PATH.equals(path);
            if (!list && !match.matches()) {
                notFound(exchange);
                return;
            }
            boolean cancel = !list && match.group(2) != null;
            String method = cancel ? "POST" : "GET";
            if (!method.equals(exchange.getRequestMethod())) {
                exchange.getResponseHeaders().set("Allow", method);
                error(exchange, 405, "METHOD_NOT_ALLOWED", "Use " + method + " for this request.");
                return;
            }

            var owner = sessions.verifiedCustomerId(exchange);
            if (owner.isEmpty()) {
                if (cancel) {
                    notFound(exchange);
                } else {
                    error(exchange, 401, "AUTH_REQUIRED", "Sign in to see your orders.");
                }
                return;
            }

            String ownerId = owner.orElseThrow();
            if (list) {
                Instant now = clock.instant();
                var orders = store.ordersForOwner(ownerId).stream().sorted(NEWEST_FIRST)
                        .map(order -> OrderView.of(order, now)).toList();
                send(exchange, 200, Map.of("orders", orders));
            } else if (cancel) {
                cancel(exchange, ownerId, match.group(1));
            } else {
                var order = store.findOrder(match.group(1)).filter(found -> found.ownerId().equals(ownerId));
                if (order.isPresent()) {
                    send(exchange, 200, OrderView.of(order.orElseThrow(), clock.instant()));
                } else {
                    notFound(exchange);
                }
            }
        }
    }

    private void cancel(HttpExchange exchange, String ownerId, String reference) throws IOException {
        switch (cancellation.cancel(ownerId, reference)) {
            case OrderCancellation.Cancelled result ->
                    send(exchange, 200, OrderView.of(result.order(), clock.instant()));
            case OrderCancellation.Rejected result -> {
                if (result.code() == ErrorCode.CANCELLATION_NOT_ALLOWED) {
                    error(exchange, 409, result.code().name(), "Online cancellation has closed. Call the store.");
                } else {
                    notFound(exchange);
                }
            }
        }
    }

    private record LineView(String productId, String name, int quantity, long unitPriceMinor, long lineTotalMinor) {
        static LineView of(OrderLine line) {
            return new LineView(line.productId(), line.productNameSnapshot(), line.quantity(),
                    line.unitPriceMinorSnapshot(), line.lineTotalMinor());
        }
    }

    private record SlotView(String slotId, String start, String end) {
    }

    private record OrderView(String reference, Order.Status status, String createdAt, List<LineView> items,
                             long totalMinor, String currency, SlotView slot, boolean deliveryWindowEnded,
                             String cancellableUntil, boolean canCancel) {
        static OrderView of(Order order, Instant now) {
            Instant cutoff = CancellationPolicy.cutoff(order.slotStart());
            // Schema-1 orders recorded only the start, and all project delivery slots are one hour.
            Instant end = order.slotEnd() == null ? order.slotStart().plus(Duration.ofHours(1)) : order.slotEnd();
            var slot = new SlotView(order.slotId(), ISTANBUL_TIME.format(order.slotStart()), ISTANBUL_TIME.format(end));
            String createdAt = order.createdAt() == null ? null : ISTANBUL_TIME.format(order.createdAt());
            return new OrderView(order.reference(), order.status(), createdAt,
                    order.lines().stream().map(LineView::of).toList(), order.totalMinor(), order.currency(), slot,
                    !now.isBefore(end), ISTANBUL_TIME.format(cutoff),
                    order.status() == Order.Status.PLACED && !now.isAfter(cutoff));
        }
    }

    private static void notFound(HttpExchange exchange) throws IOException {
        error(exchange, 404, "ORDER_NOT_FOUND", "Order not found.");
    }

    private static void error(HttpExchange exchange, int status, String code, String message) throws IOException {
        send(exchange, status, Map.of("code", code, "message", message));
    }

    private static void send(HttpExchange exchange, int status, Object result) throws IOException {
        byte[] body = JSON.toJson(result).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }
}
