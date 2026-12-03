package tr.edu.grocery;

import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class CartApiTest {
    private static HttpServer server;
    private static HttpClient client;
    @BeforeAll static void start() throws Exception {
        server = App.createServer(new InetSocketAddress("127.0.0.1", 0), new Catalogue("TRY", List.of(
                new Product("P1", "Apple", 250, 8), new Product("P2", "Milk", 500, 0),
                new Product("P3", "Bread", 400, 3))));
        server.start(); client = HttpClient.newHttpClient();
    }
    @AfterAll static void stop() { if (server != null) server.stop(0); if (client != null) client.close(); }
    @Test void acceptsValidCartWithServerPrices() throws Exception {
        var response = post("{\"items\":[{\"productId\":\"P1\",\"quantity\":2}],\"totalMinor\":1}");
        assertEquals(200, response.statusCode());
        var json = JsonParser.parseString(response.body()).getAsJsonObject();
        assertTrue(json.get("valid").getAsBoolean());
        assertEquals(500, json.get("totalMinor").getAsLong());
        assertEquals("TRY", json.get("currency").getAsString());
    }
    @ParameterizedTest @ValueSource(strings={"0","-1","1.5","6","11","null","\"2\"","true","1e100"})
    void rejectsInvalidJsonQuantities(String quantity) throws Exception {
        assertError(422, "INVALID_QUANTITY", post("{\"items\":[{\"productId\":\"P1\",\"quantity\":"+quantity+"}]}"));
    }
    @Test void rejectsMissingQuantityAndUnknownProduct() throws Exception {
        assertError(422, "INVALID_QUANTITY", post("{\"items\":[{\"productId\":\"P1\"}]}"));
        var response=post("{\"items\":[{\"productId\":\"missing\",\"quantity\":1}]}");
        assertError(422, "UNKNOWN_PRODUCT", response);
        assertEquals("missing", JsonParser.parseString(response.body()).getAsJsonObject()
                .getAsJsonObject("error").get("productId").getAsString());
    }
    @ParameterizedTest @ValueSource(strings={"", "{", "{} trailing", "{items:[]}", "null", "[]", "{\"items\":{}}", "{\"items\":[null]}"})
    void rejectsMalformedOrWrongShape(String body) throws Exception { assertError(400,"INVALID_CART",post(body)); }
    @Test void rejectsEmptyAndOversizedLineList() throws Exception {
        assertError(422,"INVALID_CART",post("{\"items\":[]}"));
        String item="{\"productId\":\"P1\",\"quantity\":1}";
        assertError(422,"INVALID_CART",post("{\"items\":["+String.join(",",java.util.Collections.nCopies(101,item))+"]}"));
    }
    @Test void aggregatesDuplicatesBeforeStockCheck() throws Exception {
        assertError(422,"INSUFFICIENT_STOCK",post("{\"items\":[{\"productId\":\"P3\",\"quantity\":2},{\"productId\":\"P3\",\"quantity\":2}]}"));
        assertError(422,"INVALID_QUANTITY",post("{\"items\":[{\"productId\":\"P1\",\"quantity\":3},{\"productId\":\"P1\",\"quantity\":3}]}"));
    }
    @Test void validationAndRejectionLeaveCatalogueUnchanged() throws Exception {
        String before=request("GET","/api/products",null,null).body();
        post("{\"items\":[{\"productId\":\"P1\",\"quantity\":2}]}");
        assertError(422,"INSUFFICIENT_STOCK",post("{\"items\":[{\"productId\":\"P2\",\"quantity\":1}]}"));
        assertEquals(before,request("GET","/api/products",null,null).body());
        assertEquals(200,post("{\"items\":[{\"productId\":\"P1\",\"quantity\":5}]}").statusCode());
        assertEquals(200,post("{\"items\":[{\"productId\":\"P3\",\"quantity\":3}]}").statusCode());
    }
    @Test void rejectsWrongMediaTypeAndLargeBody() throws Exception {
        assertError(415,"UNSUPPORTED_MEDIA_TYPE",request("POST","/api/cart/validate","{}","text/plain"));
        assertError(413,"PAYLOAD_TOO_LARGE",post(" ".repeat(16385)));
    }
    @Test void enforcesMethodAndExactPath() throws Exception {
        var response=request("GET","/api/cart/validate",null,null);
        assertEquals(405,response.statusCode());
        assertEquals("POST",response.headers().firstValue("Allow").orElseThrow());
        assertEquals(404,request("POST","/api/cart/validate/extra","{}","application/json").statusCode());
    }
    private HttpResponse<String> post(String body) throws Exception {
        return request("POST","/api/cart/validate",body,"application/json; charset=utf-8");
    }
    private HttpResponse<String> request(String method,String path,String body,String type) throws Exception {
        var builder=HttpRequest.newBuilder(URI.create("http://127.0.0.1:"+server.getAddress().getPort()+path))
                .timeout(Duration.ofSeconds(5));
        if(type!=null)builder.header("Content-Type",type);
        return client.send(builder.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString());
    }
    private void assertError(int status,String code,HttpResponse<String> response) {
        assertEquals(status,response.statusCode(),response.body());
        assertTrue(response.headers().firstValue("Content-Type").orElseThrow().startsWith("application/json"));
        var json=JsonParser.parseString(response.body()).getAsJsonObject();
        assertFalse(json.get("valid").getAsBoolean());
        assertEquals(code,json.getAsJsonObject("error").get("code").getAsString());
        assertFalse(json.getAsJsonObject("error").get("message").getAsString().isBlank());
    }
}
