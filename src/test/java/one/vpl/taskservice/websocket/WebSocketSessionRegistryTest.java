package one.vpl.taskservice.websocket;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WebSocketSessionRegistryTest {

    private static final class RecordingSink implements JobEventSink {

        private final List<String> received = new CopyOnWriteArrayList<>();
        private final boolean failing;
        private boolean open = true;

        RecordingSink(boolean failing) {
            this.failing = failing;
        }

        @Override
        public void sendText(String payload) {
            if (failing) {
                throw new IllegalStateException("connection is broken");
            }
            received.add(payload);
        }

        @Override
        public boolean isOpen() {
            return open;
        }
    }

    @Test
    void deliversEventToAllSessionsOfTheSameUser() {
        WebSocketSessionRegistry registry = new WebSocketSessionRegistry();
        UUID userId = UUID.randomUUID();
        RecordingSink first = new RecordingSink(false);
        RecordingSink second = new RecordingSink(false);

        registry.register(userId, first);
        registry.register(userId, second);
        assertEquals(2, registry.sessionCount(userId));

        registry.broadcast(userId, "event");

        assertEquals(List.of("event"), new ArrayList<>(first.received));
        assertEquals(List.of("event"), new ArrayList<>(second.received));
    }

    @Test
    void doesNotDeliverEventsToOtherUsers() {
        WebSocketSessionRegistry registry = new WebSocketSessionRegistry();
        UUID owner = UUID.randomUUID();
        UUID stranger = UUID.randomUUID();
        RecordingSink ownerSink = new RecordingSink(false);
        RecordingSink strangerSink = new RecordingSink(false);

        registry.register(owner, ownerSink);
        registry.register(stranger, strangerSink);

        registry.broadcast(owner, "event");

        assertEquals(1, ownerSink.received.size());
        assertTrue(strangerSink.received.isEmpty());
    }

    @Test
    void removesSessionOnUnregisterAndDropsEmptyUserEntry() {
        WebSocketSessionRegistry registry = new WebSocketSessionRegistry();
        UUID userId = UUID.randomUUID();
        RecordingSink sink = new RecordingSink(false);

        registry.register(userId, sink);
        registry.unregister(userId, sink);

        assertEquals(0, registry.sessionCount(userId));
        assertEquals(0, registry.userCount());
    }

    @Test
    void failingSessionDoesNotBlockOtherSessions() {
        WebSocketSessionRegistry registry = new WebSocketSessionRegistry();
        UUID userId = UUID.randomUUID();
        RecordingSink broken = new RecordingSink(true);
        RecordingSink healthy = new RecordingSink(false);

        registry.register(userId, broken);
        registry.register(userId, healthy);

        registry.broadcast(userId, "event");

        assertEquals(List.of("event"), new ArrayList<>(healthy.received));
        // Сломанная сессия удаляется из реестра, здоровая остается.
        assertEquals(1, registry.sessionCount(userId));
    }

    @Test
    void closedSessionIsRemovedOnBroadcast() {
        WebSocketSessionRegistry registry = new WebSocketSessionRegistry();
        UUID userId = UUID.randomUUID();
        RecordingSink sink = new RecordingSink(false);

        registry.register(userId, sink);
        sink.open = false;

        registry.broadcast(userId, "event");

        assertTrue(sink.received.isEmpty());
        assertEquals(0, registry.sessionCount(userId));
    }

    @Test
    void broadcastToUnknownUserIsNoOp() {
        WebSocketSessionRegistry registry = new WebSocketSessionRegistry();
        registry.broadcast(UUID.randomUUID(), "event");
        assertEquals(0, registry.userCount());
    }
}
