package one.vpl.taskservice.resources;

import jakarta.ws.rs.Consumes;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import one.vpl.taskservice.api.dto.LoginRequest;
import one.vpl.taskservice.api.dto.LoginResponse;
import one.vpl.taskservice.api.dto.RegisterRequest;
import one.vpl.taskservice.api.dto.RegisterResponse;
import one.vpl.taskservice.api.exception.ValidationException;
import one.vpl.taskservice.core.User;
import one.vpl.taskservice.services.UserService;

/**
 * Resource не хранит состояния и не логирует запросы: логирование выполняется
 * в сервисном слое, чтобы не дублировать записи об одном и том же событии.
 */
@Path("/api/users")
@Produces(MediaType.APPLICATION_JSON)
@Consumes(MediaType.APPLICATION_JSON)
public class UserResource {

    private final UserService userService;

    public UserResource(UserService userService) {
        this.userService = userService;
    }

    @POST
    @Path("/register")
    public Response register(RegisterRequest request) {
        if (request == null) {
            throw new ValidationException("Request body is required");
        }
        User user = userService.register(request.login(), request.password());
        return Response.status(Response.Status.CREATED)
                .entity(new RegisterResponse(user.id().toString(), user.login()))
                .build();
    }

    @POST
    @Path("/login")
    public Response login(LoginRequest request) {
        if (request == null) {
            throw new ValidationException("Request body is required");
        }
        UserService.LoginResult result = userService.login(request.login(), request.password());
        return Response.ok(new LoginResponse(result.token(), result.userId().toString())).build();
    }
}
