package one.vpl.taskservice.api.exception;

import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import one.vpl.taskservice.api.dto.ErrorResponse;

/**
 * Единый JSON-формат ответа об ошибке для всех прикладных исключений.
 * Логирование здесь не выполняется: ApiException — ожидаемый результат
 * работы сервисного слоя, он уже обработан там, где возник.
 */
public class ApiExceptionMapper implements ExceptionMapper<ApiException> {

    @Override
    public Response toResponse(ApiException exception) {
        return Response.status(exception.getStatus())
                .type(MediaType.APPLICATION_JSON_TYPE)
                .entity(new ErrorResponse(exception.getCode(), exception.getMessage()))
                .build();
    }
}
