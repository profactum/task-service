package one.vpl.taskservice.websocket;

import io.dropwizard.core.setup.Environment;
import one.vpl.taskservice.auth.TokenAuthenticator;
import org.eclipse.jetty.ee10.websocket.server.config.JettyWebSocketServletContainerInitializer;

import java.time.Duration;

/**
 * Регистрация WebSocket-эндпойнта в ServletContextHandler, которым управляет
 * Dropwizard.
 *
 * JettyWebSocketServletContainerInitializer.configure(...) обязан вызываться до
 * старта ServletContextHandler; Application.run() выполняется до запуска Jetty,
 * поэтому вызов размещен именно там.
 *
 * Используется native API Jetty 12 (EE10-вариант), а не jakarta.websocket/JSR-356
 * и не API Jetty 9-11.
 */
public final class WebSocketBootstrap {

    public static final String JOBS_PATH = "/ws/jobs";

    private WebSocketBootstrap() {
    }

    public static void register(Environment environment,
                                TokenAuthenticator authenticator,
                                WebSocketSessionRegistry registry) {
        JettyWebSocketServletContainerInitializer.configure(
                environment.getApplicationContext(),
                (servletContext, container) -> {
                    container.setIdleTimeout(Duration.ofMinutes(5));
                    container.setMaxTextMessageSize(64 * 1024);
                    container.addMapping(JOBS_PATH, new JobWebSocketCreator(authenticator, registry));
                });
    }
}
