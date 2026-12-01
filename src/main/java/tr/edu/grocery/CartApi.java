package tr.edu.grocery;

import com.google.gson.*;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** JSON transport only; validation never reserves stock or a delivery slot. */
final class CartApi implements HttpHandler {
    private static final int MAX_BODY_BYTES = 16_384;
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();
    private final Supplier<Catalogue> catalogues;

    CartApi(Catalogue catalogue) { this(() -> catalogue); }

    /** Reads the catalogue once per request, so validation sees current stock (ADR-0001). */
    CartApi(Supplier<Catalogue> catalogues) { this.catalogues = catalogues; }

    @Override public void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            if (!exchange.getRequestURI().getPath().equals("/api/cart/validate")) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            if (!exchange.getRequestMethod().equals("POST")) {
                exchange.getResponseHeaders().set("Allow", "POST");
                error(exchange, 405, "METHOD_NOT_ALLOWED", "Use POST for cart validation");
                return;
            }
            String type = exchange.getRequestHeaders().getFirst("Content-Type");
            if (type == null || !type.split(";", 2)[0].strip().equalsIgnoreCase("application/json")) {
                error(exchange, 415, "UNSUPPORTED_MEDIA_TYPE", "Use application/json");
                return;
            }
            byte[] body = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
            if (body.length > MAX_BODY_BYTES) {
                error(exchange, 413, "PAYLOAD_TOO_LARGE", "Cart request must not exceed 16384 bytes");
                return;
            }
            List<CartValidator.Line> lines;
            try {
                lines = parse(new String(body, StandardCharsets.UTF_8));
            } catch (JsonParseException | IllegalArgumentException | IllegalStateException e) {
                error(exchange, 400, "INVALID_CART", "Expected a JSON object with an items array of product lines");
                return;
            }
            var result = CartValidator.validate(catalogues.get(), lines);
            send(exchange, result.valid() ? 200 : 422, result);
        }
    }

    private static List<CartValidator.Line> parse(String body) {
        JsonElement root = JSON.fromJson(body, JsonElement.class);
        if (root == null || !root.isJsonObject() || !root.getAsJsonObject().has("items")
                || !root.getAsJsonObject().get("items").isJsonArray()) {
            throw new IllegalArgumentException("Invalid cart shape");
        }
        JsonArray items = root.getAsJsonObject().getAsJsonArray("items");
        // Let the domain return the documented INVALID_CART for an oversized list.
        if (items.size() > CartValidator.MAX_LINES) return List.of();
        List<CartValidator.Line> lines = new ArrayList<>();
        for (JsonElement item : items) {
            if (!item.isJsonObject()) throw new IllegalArgumentException("Invalid line shape");
            JsonObject object = item.getAsJsonObject();
            JsonElement id = object.get("productId"), quantity = object.get("quantity");
            String productId = id != null && id.isJsonPrimitive() && id.getAsJsonPrimitive().isString()
                    ? id.getAsString() : null;
            var amount = quantity != null && quantity.isJsonPrimitive() && quantity.getAsJsonPrimitive().isNumber()
                    ? quantity.getAsBigDecimal() : null;
            lines.add(new CartValidator.Line(productId, amount));
        }
        return lines;
    }

    private void error(HttpExchange exchange, int status, String code, String message) throws IOException {
        send(exchange, status, CartValidator.reject(catalogues.get(), code, message, null));
    }

    private static void send(HttpExchange exchange, int status, CartValidator.Result result) throws IOException {
        byte[] body = JSON.toJson(result).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }
}
