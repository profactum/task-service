package one.vpl.taskservice.health;

import com.codahale.metrics.health.HealthCheck;
import org.jdbi.v3.core.Jdbi;

/**
 * Легкая проверка через управляемый Dropwizard DataSource.
 * withHandle() гарантирует возврат соединения в пул: незакрытых соединений
 * health check не оставляет.
 */
public class PostgresHealthCheck extends HealthCheck {

    private final Jdbi jdbi;

    public PostgresHealthCheck(Jdbi jdbi) {
        this.jdbi = jdbi;
    }

    @Override
    protected Result check() {
        Integer value = jdbi.withHandle(handle ->
                handle.createQuery("SELECT 1").mapTo(Integer.class).one());
        if (value != null && value == 1) {
            return Result.healthy();
        }
        return Result.unhealthy("Unexpected response from PostgreSQL");
    }
}
