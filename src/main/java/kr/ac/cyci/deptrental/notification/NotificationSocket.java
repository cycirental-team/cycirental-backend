package kr.ac.cyci.deptrental.notification;

import java.util.concurrent.ConcurrentHashMap;
import kr.ac.cyci.deptrental.auth.AuthService;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.socket.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.socket.WebSocketHandler;
import java.util.Map;

@Component
public class NotificationSocket extends TextWebSocketHandler implements HandshakeInterceptor {
    private final AuthService auth;
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    public NotificationSocket(AuthService auth) { this.auth = auth; }
    @Override public boolean beforeHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler, Map<String, Object> attributes) {
        String header = request.getHeaders().getFirst("Authorization");
        String token = header != null && header.startsWith("Bearer ") ? header.substring(7) : null;
        try { attributes.put("userId", auth.authenticate(token).getId()); attributes.put("token", token); return true; }
        catch (RuntimeException ex) { response.setStatusCode(HttpStatus.UNAUTHORIZED); return false; }
    }
    @Override public void afterHandshake(ServerHttpRequest request, ServerHttpResponse response, WebSocketHandler handler, Exception exception) {}
    @Override public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        sessions.put(session.getId(), session);
        synchronized (session) { session.sendMessage(new TextMessage("ready")); }
    }
    @Override public void afterConnectionClosed(WebSocketSession session, CloseStatus status) { sessions.remove(session.getId()); }
    @Override public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception { sessions.remove(session.getId()); session.close(); }
    @TransactionalEventListener
    public void changed(NotificationService.Changed event) {
        for (WebSocketSession session : sessions.values()) {
            if (!event.userId().equals(session.getAttributes().get("userId"))) continue;
            try {
                auth.authenticate((String) session.getAttributes().get("token"));
                synchronized (session) { if (session.isOpen()) session.sendMessage(new TextMessage("changed")); }
            } catch (Exception ex) {
                sessions.remove(session.getId());
                try { session.close(); } catch (Exception ignored) {}
            }
        }
    }
}
