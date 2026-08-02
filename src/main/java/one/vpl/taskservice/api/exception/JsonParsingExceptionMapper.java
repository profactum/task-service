package one.vpl.taskservice.api.exception;

import com.fasterxml.jackson.core.JsonProcessingException;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import jakarta.ws.rs.ext.ExceptionMapper;
import one.vpl.taskservice.api.dto.ErrorResponse;

/**
 * Некорректный JSON в теле запроса — ошибка клиента (400), а не 500.
 * Текст исключения Jackson наружу не отдается: он может содержать фрагмент
 * тела запроса, а тело запроса может содержать пароль.
 */
public class JsonParsingExceptionMapper implements ExceptionMapper<JsonProcessingException> {

    @Override
    public Response toResponse(JsonProcessingException exception) {
        return Response.status(400)
                .type(MediaType.APPLICATION_JSON_TYPE)
                .entity(new ErrorResponse("MALFORMED_JSON", "Request body is not valid JSON"))
                .build();
    }
}
