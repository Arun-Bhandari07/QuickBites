package com.quickbites.notification;

import java.security.Principal;
import java.util.concurrent.ConcurrentHashMap;
import java.io.IOException;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.*;
import org.springframework.web.socket.config.annotation.*;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;

// The authenticated upgrade binds each socket to its principal. Only invalidation hints travel here.
@Configuration
@EnableWebSocket
class Updates extends TextWebSocketHandler implements WebSocketConfigurer {
    private final ConcurrentHashMap<String,WebSocketSession> connections = new ConcurrentHashMap<>();

    @Override public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(this,"/api/v1/updates");
    }

    @Override public void afterConnectionEstablished(WebSocketSession session) throws IOException {
        if (session.getPrincipal()==null) { session.close(CloseStatus.POLICY_VIOLATION); return; }
        connections.put(session.getId(),new ConcurrentWebSocketSessionDecorator(session,2000,8192));
    }

    @Override public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        connections.remove(session.getId());
    }

    void notify(String username) {
        connections.forEach((id,session) -> {
            Principal principal = session.getPrincipal();
            if (principal != null && principal.getName().equals(username)) {
                try { session.sendMessage(new TextMessage("{\"type\":\"INBOX_CHANGED\"}")); }
                catch (IOException | RuntimeException failure) {
                    connections.remove(id);
                    try { session.close(); } catch (IOException ignored) { /* disconnected */ }
                }
            }
        });
    }
}
