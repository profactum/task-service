package one.vpl.taskservice.api.exception;

public class ConflictException extends ApiException {

    private static final long serialVersionUID = 1L;

    public ConflictException(String code, String message) {
        super(409, code, message);
    }

    public static ConflictException loginAlreadyExists() {
        return new ConflictException("LOGIN_ALREADY_EXISTS", "User with this login already exists");
    }
}
