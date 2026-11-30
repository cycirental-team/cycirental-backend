package kr.ac.cyci.deptrental.notification;

import static org.junit.jupiter.api.Assertions.*;
import java.net.URI;
import java.net.http.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class NotificationIntegrationTest {
    @LocalServerPort int port;
    @Autowired NotificationService service;
    @Autowired JdbcTemplate jdbc;
    HttpClient client = HttpClient.newHttpClient();

    @Test void savedNotificationsArePrivateAndSentAfterCommit() throws Exception {
        String first = login("20269881");
        String second = login("20269882");
        Long userId = jdbc.queryForObject("select user_id from users where student_number = ?", Long.class, "20269881");
        var received = new CompletableFuture<String>();
        var ready = new CompletableFuture<Void>();
        WebSocket socket = client.newWebSocketBuilder().header("Authorization", "Bearer " + first)
            .buildAsync(URI.create("ws://127.0.0.1:" + port + "/ws/notifications"), new WebSocket.Listener() {
                @Override public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
                    if ("ready".contentEquals(data)) ready.complete(null); else received.complete(data.toString());
                    ws.request(1); return null;
                }
            }).get(5, TimeUnit.SECONDS);
        ready.get(5, TimeUnit.SECONDS);
        service.create(userId, null, "GENERAL", "테스트 알림");
        assertEquals("changed", received.get(5, TimeUnit.SECONDS));
        var list = send("GET", "/api/notifications", first, null);
        assertEquals(200, list.statusCode());
        assertTrue(list.body().contains("테스트 알림"));
        var matcher = Pattern.compile("\\\"id\\\":(\\d+)").matcher(list.body());
        assertTrue(matcher.find());
        String id = matcher.group(1);
        assertFalse(send("GET", "/api/notifications", second, null).body().contains("테스트 알림"));
        assertEquals(404, send("PATCH", "/api/notifications/" + id + "/read", second, null).statusCode());
        assertEquals(401, send("GET", "/api/notifications", null, null).statusCode());
        var read = send("PATCH", "/api/notifications/" + id + "/read", first, null);
        assertEquals(200, read.statusCode());
        assertFalse(read.body().contains("\"readAt\":null"));
        assertEquals(200, send("PATCH", "/api/notifications/" + id + "/read", first, null).statusCode());
        socket.sendClose(WebSocket.NORMAL_CLOSURE, "done").get(5, TimeUnit.SECONDS);
    }
    private String login(String number) throws Exception {
        send("POST", "/api/auth/signup", null, "{\"studentNumber\":\"" + number + "\",\"password\":\"password123\",\"displayName\":\"알림 테스트\",\"phoneNumber\":\"01012345678\"}");
        var response = send("POST", "/api/auth/login", null, "{\"studentNumber\":\"" + number + "\",\"password\":\"password123\"}");
        var matcher = Pattern.compile("\\\"accessToken\\\":\\\"([^\\\"]+)\\\"").matcher(response.body());
        assertTrue(matcher.find(), response.body()); return matcher.group(1);
    }
    private HttpResponse<String> send(String method, String path, String token, String json) throws Exception {
        var b = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).header("Content-Type", "application/json");
        if (token != null) b.header("Authorization", "Bearer " + token);
        return client.send(b.method(method, json == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(json)).build(), HttpResponse.BodyHandlers.ofString());
    }
}
