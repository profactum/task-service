package one.vpl.taskservice.api.exception;

public class UnauthorizedException extends ApiException {

    private static final long serialVersionUID = 1L;

    private UnauthorizedException(String code, String message) {
        super(401, code, message);
    }

    public static UnauthorizedException invalidCredentials() {
        return new UnauthorizedException("INVALID_CREDENTIALS", "Invalid login or password");
    }

    public static UnauthorizedException invalidToken() {
        return new UnauthorizedException("INVALID_TOKEN", "Missing or invalid authentication token");
    }
}
