package one.vpl.taskservice.websocket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import one.vpl.taskservice.api.dto.JobProgressEvent;
import one.vpl.taskservice.core.Job;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class JobEventPublisher {

    private static final Logger LOG = LoggerFactory.getLogger(JobEventPublisher.class);

    private final WebSocketSessionRegistry registry;
    private final ObjectMapper objectMapper;

    public JobEventPublisher(WebSocketSessionRegistry registry, ObjectMapper objectMapper) {
        this.registry = registry;
        this.objectMapper = objectMapper;
    }

    /**
     * Событие маршрутизируется по job.userId(), то есть только владельцу.
     */
    public void publish(Job job) {
        try {
            String payload = objectMapper.writeValueAsString(JobProgressEvent.from(job));
            registry.broadcast(job.userId(), payload);
        } catch (JsonProcessingException e) {
            LOG.warn("Unable to serialize job progress event for job {}", job.id(), e);
        }
    }
}
