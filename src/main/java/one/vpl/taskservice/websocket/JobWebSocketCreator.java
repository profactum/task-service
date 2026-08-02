package one.vpl.taskservice.websocket;

import org.eclipse.jetty.ee10.websocket.server.JettyServerUpgradeRequest;
import org.eclipse.jetty.ee10.websocket.server.JettyServerUpgradeResponse;
import org.eclipse.jetty.ee10.websocket.server.JettyWebSocketCreator;
import one.vpl.taskservice.auth.TokenAuthenticator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import java.util.UUID;

/**
 * Аутентификация выполняется ДО создания WebSocket-сессии.
 * <p>
 * Контракт JettyWebSocketCreator: если вернуть null, соединение не апгрейдится,
 * и creator сам обязан сформировать HTTP-ответ. Поэтому при недействительном
 * токене возвращается HTTP 401 и WebSocket-сессия не создается и не регистрируется
 * в реестре — до onWebSocketOpen дело не доходит.
 * <p>
 * Токен приходит query-параметром (демонстрационное упрощение), поэтому полный
 * query string нигде не логируется.
 */
public class JobWebSocketCreator implements JettyWebSocketCreator {

    private static final Logger LOG = LoggerFactory.getLogger(JobWebSocketCreator.class);
    private static final String TOKEN_PARAM = "token";

    private final TokenAuthenticator authenticator;
    private final WebSocketSessionRegistry registry;

    public JobWebSocketCreator(TokenAuthenticator authenticator, WebSocketSessionRegistry registry) {
        this.authenticator = authenticator;
        this.registry = registry;
    }

    @Override
    public Object createWebSocket(JettyServerUpgradeRequest request, JettyServerUpgradeResponse response) {
        Optional<UUID> userId;
        try {
            userId = extractToken(request.getRequestURI()).flatMap(authenticator::authenticate);
        } catch (RuntimeException e) {
            LOG.warn("WebSocket upgrade failed due to authentication backend error: {}", e.toString());
            try {
                response.sendError(503, "Service Unavailable");
            } catch (IOException ioException) {
                LOG.warn("Failed to send 503 response for WebSocket upgrade: {}", ioException.toString());
            }
            return null;
        }

        if (userId.isEmpty()) {
            LOG.info("Rejected WebSocket upgrade: missing or invalid token");
            try {
                response.sendError(401, "Unauthorized");
            } catch (IOException e) {
                LOG.warn("Failed to send 401 response for rejected WebSocket upgrade: {}", e.toString());
            }
            return null;
        }

        return new JobWebSocketEndpoint(registry, userId.get());
    }

    /**
     * Разбор query string вручную: значение токена не должно попасть ни в
     * логи, ни в исключения.
     */
    private static Optional<String> extractToken(URI requestUri) {
        if (requestUri == null) {
            return Optional.empty();
        }
        String query = requestUri.getRawQuery();
        if (query == null || query.isEmpty()) {
            return Optional.empty();
        }
        for (String pair : query.split("&")) {
            int separator = pair.indexOf('=');
            if (separator <= 0) {
                continue;
            }
            String name = URLDecoder.decode(pair.substring(0, separator), StandardCharsets.UTF_8);
            if (TOKEN_PARAM.equals(name)) {
                String value = URLDecoder.decode(pair.substring(separator + 1), StandardCharsets.UTF_8);
                return value.isBlank() ? Optional.empty() : Optional.of(value);
            }
        }
        return Optional.empty();
    }
}
