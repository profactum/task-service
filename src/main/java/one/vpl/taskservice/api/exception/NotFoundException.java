package one.vpl.taskservice.api.exception;

/**
 * Возвращается и для несуществующего, и для чужого задания: существование
 * чужих заданий не раскрывается.
 */
public class NotFoundException extends ApiException {

    private static final long serialVersionUID = 1L;

    public NotFoundException(String code, String message) {
        super(404, code, message);
    }

    public static NotFoundException job() {
        return new NotFoundException("JOB_NOT_FOUND", "Job not found");
    }
}
