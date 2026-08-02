package one.vpl.taskservice;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public class JobExecutorFactory {

    @Min(1)
    @Max(256)
    private int poolSize = 4;

    @Min(1)
    @Max(10_000)
    private int queueCapacity = 16;

    @Min(1)
    @Max(600)
    private int shutdownTimeoutSeconds = 30;

    @JsonProperty
    public int getPoolSize() {
        return poolSize;
    }

    @JsonProperty
    public void setPoolSize(int poolSize) {
        this.poolSize = poolSize;
    }

    @JsonProperty
    public int getQueueCapacity() {
        return queueCapacity;
    }

    @JsonProperty
    public void setQueueCapacity(int queueCapacity) {
        this.queueCapacity = queueCapacity;
    }

    @JsonProperty
    public int getShutdownTimeoutSeconds() {
        return shutdownTimeoutSeconds;
    }

    @JsonProperty
    public void setShutdownTimeoutSeconds(int shutdownTimeoutSeconds) {
        this.shutdownTimeoutSeconds = shutdownTimeoutSeconds;
    }
}
