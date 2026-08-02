package one.vpl.taskservice.api.exception;

public class CapacityExceededException extends ApiException {

    private static final long serialVersionUID = 1L;

    public CapacityExceededException() {
        super(503, "EXECUTOR_CAPACITY_EXCEEDED",
                "Job executor is saturated, please retry later");
    }
}
