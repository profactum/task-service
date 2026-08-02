package one.vpl.taskservice.websocket;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Потокобезопасный реестр WebSocket-сессий: user_id -> набор сессий.
 * Один пользователь может держать несколько одновременных соединений.
 *
 * Ключевое свойство маршрутизации: broadcast(...) принимает user_id и
 * физически не может доставить событие сессиям другого пользователя —
 * набор сессий выбирается по ключу, а не фильтрацией после выборки.
 *
 * Set создается через ConcurrentHashMap.newKeySet(), поэтому регистрация,
 * удаление и обход не требуют внешней синхронизации. Пустые наборы удаляются
 * атомарно через compute(), чтобы не накапливать мусор по отключившимся
 * пользователям и не потерять сессию, зарегистрированную в момент удаления.
 */
public class WebSocketSessionRegistry {

    private static final Logger LOG = LoggerFactory.getLogger(WebSocketSessionRegistry.class);

    private final ConcurrentHashMap<UUID, Set<JobEventSink>> sessionsByUser = new ConcurrentHashMap<>();

    public void register(UUID userId, JobEventSink sink) {
        sessionsByUser.compute(userId, (key, existing) -> {
            Set<JobEventSink> sinks = existing == null ? ConcurrentHashMap.newKeySet() : existing;
            sinks.add(sink);
            return sinks;
        });
    }

    public void unregister(UUID userId, JobEventSink sink) {
        sessionsByUser.compute(userId, (key, existing) -> {
            if (existing == null) {
                return null;
            }
            existing.remove(sink);
            return existing.isEmpty() ? null : existing;
        });
    }

    /**
     * Отправляет payload всем сессиям владельца.
     * Ошибка отправки в одну сессию не прерывает рассылку остальным и не
     * распространяется в вызывающий поток — фоновая задача не должна падать
     * из-за оборвавшегося клиента.
     */
    public void broadcast(UUID userId, String payload) {
        Set<JobEventSink> sinks = sessionsByUser.get(userId);
        if (sinks == null || sinks.isEmpty()) {
            return;
        }
        for (JobEventSink sink : sinks) {
            try {
                if (sink.isOpen()) {
                    sink.sendText(payload);
                } else {
                    unregister(userId, sink);
                }
            } catch (Exception e) {
                LOG.debug("Failed to deliver event to a WebSocket session, dropping it from the registry", e);
                unregister(userId, sink);
            }
        }
    }

    public int sessionCount(UUID userId) {
        Set<JobEventSink> sinks = sessionsByUser.get(userId);
        return sinks == null ? 0 : sinks.size();
    }

    public Set<JobEventSink> sessions(UUID userId) {
        Set<JobEventSink> sinks = sessionsByUser.get(userId);
        return sinks == null ? Set.of() : Collections.unmodifiableSet(sinks);
    }

    public int userCount() {
        return sessionsByUser.size();
    }
}
