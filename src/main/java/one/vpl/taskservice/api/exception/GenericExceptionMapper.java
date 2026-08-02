package one.vpl.taskservice.api.exception;

import jakarta.ws.rs.WebApplicationException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import one.vpl.taskservice.api.dto.ErrorResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Последний рубеж обработки ошибок: приводит любые непредвиденные исключения
 * к единому JSON-формату. Stack trace логируется здесь ровно один раз
 * и не отдается клиенту.
 */
public class GenericExceptionMapper implements ExceptionMapper<Throwable> {

    private static final Logger LOG = LoggerFactory.getLogger(GenericExceptionMapper.class);

    @Override
    public Response toResponse(Throwable throwable) {
        if (throwable instanceof ApiException apiException) {
            return Response.status(apiException.getStatus())
                    .type(MediaType.APPLICATION_JSON_TYPE)
                    .entity(new ErrorResponse(apiException.getCode(), apiException.getMessage()))
                    .build();
        }

        if (throwable instanceof WebApplicationException webApplicationException) {
            int status = webApplicationException.getResponse().getStatus();
            return Response.status(status)
                    .type(MediaType.APPLICATION_JSON_TYPE)
                    .entity(new ErrorResponse(codeForStatus(status), messageForStatus(status)))
                    .build();
        }

        LOG.error("Unhandled exception while processing request", throwable);
        return Response.status(500)
                .type(MediaType.APPLICATION_JSON_TYPE)
                .entity(new ErrorResponse("INTERNAL_ERROR", "Internal server error"))
                .build();
    }

    private static String codeForStatus(int status) {
        return switch (status) {
            case 400 -> "BAD_REQUEST";
            case 401 -> "INVALID_TOKEN";
            case 404 -> "NOT_FOUND";
            case 405 -> "METHOD_NOT_ALLOWED";
            case 415 -> "UNSUPPORTED_MEDIA_TYPE";
            default -> "REQUEST_ERROR";
        };
    }

    private static String messageForStatus(int status) {
        return switch (status) {
            case 400 -> "Malformed request";
            case 401 -> "Missing or invalid authentication token";
            case 404 -> "Resource not found";
            case 405 -> "Method not allowed";
            case 415 -> "Unsupported media type";
            default -> "Request could not be processed";
        };
    }
}
