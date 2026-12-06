package tr.edu.grocery;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.*;

class SessionApiTest {
    private HttpServer server;
    private final HttpClient client = HttpClient.newHttpClient();

    @BeforeEach
    void start() throws Exception {
        server = App.createServer(new InetSocketAddress("127.0.0.1", 0));
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void missingSessionStaysSignedOutWhenRequestIncludesAnOwnerId() throws Exception {
        var response = send(request("/api/session?ownerId=customer-bora")
                .header("X-Customer-Id", "customer-bora").GET());
        assertEquals(401, response.statusCode());
        assertTrue(response.body().contains("AUTH_REQUIRED"));
        assertFalse(response.body().contains("customer-bora"));
        assertEquals(200, send(request("/api/products").GET()).statusCode());
    }

    @Test
    void authenticatedIdentityComesFromTheSessionAndSignOutRevokesIt() throws Exception {
        var login = send(request("/api/session").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"username":"demo-ada","password":"demo-ada-only","ownerId":"customer-bora"}
                        """)));
        assertEquals(200, login.statusCode());
        String setCookie = login.headers().firstValue("Set-Cookie").orElseThrow();
        assertTrue(setCookie.contains("HttpOnly"));
        assertTrue(setCookie.contains("SameSite=Strict"));
        assertFalse(login.body().contains("demo-ada-only"));
        String cookie = setCookie.split(";", 2)[0];

        var session = send(request("/api/session?ownerId=customer-bora")
                .header("Cookie", cookie).header("X-Customer-Id", "customer-bora").GET());
        assertEquals(200, session.statusCode());
        assertTrue(session.body().contains("demo-ada"));
        assertFalse(session.body().contains("customer-bora"));
        assertEquals("no-store", session.headers().firstValue("Cache-Control").orElseThrow());

        var logout = send(request("/api/session").header("Cookie", cookie).DELETE());
        assertEquals(204, logout.statusCode());
        assertTrue(logout.headers().firstValue("Set-Cookie").orElseThrow().contains("Max-Age=0"));
        assertEquals(401, send(request("/api/session").header("Cookie", cookie).GET()).statusCode());
    }

    @Test
    void wrongPasswordAndUnknownAccountReturnTheSameResponse() throws Exception {
        var wrongPassword = signIn("demo-ada", "wrong");
        var unknownAccount = signIn("nobody", "wrong");
        assertEquals(401, wrongPassword.statusCode());
        assertEquals(wrongPassword.body(), unknownAccount.body());
        assertTrue(wrongPassword.headers().firstValue("Set-Cookie").isEmpty());
    }

    private HttpResponse<String> signIn(String username, String password) throws Exception {
        return send(request("/api/session").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString("""
                        {"username":"%s","password":"%s"}
                        """.formatted(username, password))));
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getAddress().getPort() + path));
    }

    private HttpResponse<String> send(HttpRequest.Builder request) throws Exception {
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
