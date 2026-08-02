package one.vpl.taskservice.websocket;

/**
 * Абстракция получателя событий. Позволяет реестру сессий не зависеть
 * от классов Jetty и делает его юнит-тестируемым.
 */
public interface JobEventSink {

    void sendText(String payload) throws Exception;

    boolean isOpen();
}
