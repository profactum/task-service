package one.vpl.taskservice.api.exception;

public class ValidationException extends ApiException {

    private static final long serialVersionUID = 1L;

    public ValidationException(String message) {
        super(400, "VALIDATION_ERROR", message);
    }
}
