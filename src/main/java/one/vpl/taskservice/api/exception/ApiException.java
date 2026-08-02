package one.vpl.taskservice.api.exception;

/**
 * Базовое исключение прикладного уровня. Несет HTTP-статус и машиночитаемый
 * код ошибки; stack trace клиенту не передается.
 */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final int status;
    private final String code;

    public ApiException(int status, String code, String message) {
        super(message, null, false, false);
        this.status = status;
        this.code = code;
    }

    public int getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }
}
