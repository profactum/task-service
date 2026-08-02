package one.vpl.taskservice.websocket;

import org.eclipse.jetty.websocket.api.Callback;
import org.eclipse.jetty.websocket.api.Session;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/**
 * Endpoint нативного WebSocket API Jetty 12.
 *
 * Реализуется интерфейс Session.Listener.AutoDemanding, а не аннотации:
 * это избавляет от аннотационной (reflection-based) диспетчеризации событий.
 *
 * Экземпляр создается на каждое соединение и уже привязан к аутентифицированному
 * user_id, установленному во время upgrade. Endpoint не принимает user_id из
 * входящих сообщений, поэтому клиент не может подписаться на чужие события.
 */
public class JobWebSocketEndpoint implements Session.Listener.AutoDemanding, JobEventSink {

    private static final Logger LOG = LoggerFactory.getLogger(JobWebSocketEndpoint.class);

    private final WebSocketSessionRegistry registry;
    private final UUID userId;

    private volatile Session session;

    public JobWebSocketEndpoint(WebSocketSessionRegistry registry, UUID userId) {
        this.registry = registry;
        this.userId = userId;
    }

    @Override
    public void onWebSocketOpen(Session session) {
        this.session = session;
        registry.register(userId, this);
        LOG.info("WebSocket session opened for user {}", userId);
    }

    @Override
    public void onWebSocketText(String message) {
        // Канал односторонний: сервер публикует прогресс, входящие сообщения
        // игнорируются, чтобы клиент не мог влиять на подписку.
    }

    @Override
    public void onWebSocketClose(int statusCode, String reason) {
        registry.unregister(userId, this);
        this.session = null;
        LOG.info("WebSocket session closed for user {} with status {}", userId, statusCode);
    }

    @Override
    public void onWebSocketError(Throwable cause) {
        // Сессия обязательно удаляется из реестра и при ошибке, иначе реестр
        // накопит мертвые соединения.
        registry.unregister(userId, this);
        this.session = null;
        LOG.warn("WebSocket session error for user {}: {}", userId, cause.toString());
    }

    @Override
    public void sendText(String payload) {
        Session current = this.session;
        if (current != null && current.isOpen()) {
            current.sendText(payload, Callback.NOOP);
        }
    }

    @Override
    public boolean isOpen() {
        Session current = this.session;
        return current != null && current.isOpen();
    }
}
