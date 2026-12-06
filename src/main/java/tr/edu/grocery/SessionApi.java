package tr.edu.grocery;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpsExchange;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class SessionApi implements HttpHandler {
    static final String PATH = "/api/session";
    private static final String COOKIE = "grocery_session";
    private static final int MAX_BODY_BYTES = 4096;
    private static final Gson JSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();

    private final CustomerSessions sessions;

    SessionApi(CustomerSessions sessions) {
        this.sessions = sessions;
    }

    /** The order handlers must use this resolver as their only source of caller identity. */
    Optional<String> verifiedCustomerId(HttpExchange exchange) {
        return sessions.find(cookie(exchange)).map(CustomerSessions.Customer::id);
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            exchange.getResponseHeaders().set("Cache-Control", "no-store");
            if (!PATH.equals(exchange.getRequestURI().getPath())) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            switch (exchange.getRequestMethod()) {
                case "GET" -> currentSession(exchange);
                case "POST" -> signIn(exchange);
                case "DELETE" -> {
                    sessions.signOut(cookie(exchange));
                    setCookie(exchange, "", 0);
                    exchange.sendResponseHeaders(204, -1);
                }
                default -> {
                    exchange.getResponseHeaders().set("Allow", "GET, POST, DELETE");
                    error(exchange, 405, "METHOD_NOT_ALLOWED", "Use GET, POST or DELETE.");
                }
            }
        }
    }

    private void currentSession(HttpExchange exchange) throws IOException {
        var customer = sessions.find(cookie(exchange));
        if (customer.isPresent()) {
            sendCustomer(exchange, customer.orElseThrow());
        } else {
            error(exchange, 401, "AUTH_REQUIRED", "Sign in to continue.");
        }
    }

    private void signIn(HttpExchange exchange) throws IOException {
        String type = exchange.getRequestHeaders().getFirst("Content-Type");
        if (type == null || !type.split(";", 2)[0].strip().equalsIgnoreCase("application/json")) {
            error(exchange, 415, "UNSUPPORTED_MEDIA_TYPE", "Use application/json.");
            return;
        }
        byte[] body = exchange.getRequestBody().readNBytes(MAX_BODY_BYTES + 1);
        if (body.length > MAX_BODY_BYTES) {
            error(exchange, 413, "PAYLOAD_TOO_LARGE", "Sign-in request is too large.");
            return;
        }

        JsonObject input;
        try {
            input = JSON.fromJson(new String(body, StandardCharsets.UTF_8), JsonObject.class);
        } catch (JsonParseException exception) {
            input = null;
        }
        String username = input == null ? null : string(input.get("username"));
        String password = input == null ? null : string(input.get("password"));
        if (username == null || username.isBlank() || username.length() > 64
                || password == null || password.isEmpty() || password.length() > 128) {
            error(exchange, 400, "INVALID_SIGN_IN", "Enter a username and password.");
            return;
        }

        var signIn = sessions.signIn(username, password, cookie(exchange));
        if (signIn.isEmpty()) {
            error(exchange, 401, "INVALID_CREDENTIALS", "Username or password is incorrect.");
            return;
        }
        var current = signIn.orElseThrow();
        setCookie(exchange, current.token(), CustomerSessions.LIFETIME.toSeconds());
        sendCustomer(exchange, current.customer());
    }

    private static String string(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : null;
    }

    private static String cookie(HttpExchange exchange) {
        String token = null;
        for (String header : exchange.getRequestHeaders().getOrDefault("Cookie", List.of())) {
            for (String pair : header.split(";")) {
                String[] parts = pair.strip().split("=", 2);
                if (parts.length == 2 && COOKIE.equals(parts[0])) {
                    if (token != null) {
                        return null;
                    }
                    token = parts[1];
                }
            }
        }
        return token;
    }

    private static void setCookie(HttpExchange exchange, String value, long maxAge) {
        String secure = exchange instanceof HttpsExchange ? "; Secure" : "";
        exchange.getResponseHeaders().set("Set-Cookie", COOKIE + "=" + value
                + "; Path=/api; HttpOnly; SameSite=Strict; Max-Age=" + maxAge + secure);
    }

    private static void sendCustomer(HttpExchange exchange, CustomerSessions.Customer customer) throws IOException {
        send(exchange, 200, Map.of("username", customer.username()));
    }

    private static void error(HttpExchange exchange, int status, String code, String message) throws IOException {
        send(exchange, status, Map.of("code", code, "message", message));
    }

    private static void send(HttpExchange exchange, int status, Map<String, String> fields) throws IOException {
        byte[] body = JSON.toJson(fields).getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, body.length);
        exchange.getResponseBody().write(body);
    }
}
