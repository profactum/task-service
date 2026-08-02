package one.vpl.taskservice.core;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;
import java.util.Set;

/**
 * Модель допустимых переходов статуса задания.
 * <p>
 * Основной жизненный цикл: PENDING -> RUNNING -> (COMPLETED | FAILED).
 * <p>
 * Отдельно выделен аварийный перевод в FAILED (PENDING -> FAILED и
 * RUNNING -> FAILED). Он не является частью нормального жизненного цикла и
 * применяется только в двух случаях: отклонение задания пулом исполнителей и
 * восстановление состояния при рестарте сервиса. Без него задание, не принятое
 * пулом, навсегда осталось бы в PENDING.
 * <p>
 * Класс описывает намерение приложения; фактическая атомарность перехода
 * обеспечивается условным UPDATE в PostgreSQL (WHERE status = :expectedStatus).
 */
public final class JobStatusTransition {

    private static final Map<JobStatus, Set<JobStatus>> NORMAL_TRANSITIONS = new EnumMap<>(JobStatus.class);
    private static final Map<JobStatus, Set<JobStatus>> ABORT_TRANSITIONS = new EnumMap<>(JobStatus.class);

    static {
        NORMAL_TRANSITIONS.put(JobStatus.PENDING, EnumSet.of(JobStatus.RUNNING));
        NORMAL_TRANSITIONS.put(JobStatus.RUNNING, EnumSet.of(JobStatus.COMPLETED, JobStatus.FAILED));
        NORMAL_TRANSITIONS.put(JobStatus.COMPLETED, EnumSet.noneOf(JobStatus.class));
        NORMAL_TRANSITIONS.put(JobStatus.FAILED, EnumSet.noneOf(JobStatus.class));

        ABORT_TRANSITIONS.put(JobStatus.PENDING, EnumSet.of(JobStatus.FAILED));
        ABORT_TRANSITIONS.put(JobStatus.RUNNING, EnumSet.of(JobStatus.FAILED));
        ABORT_TRANSITIONS.put(JobStatus.COMPLETED, EnumSet.noneOf(JobStatus.class));
        ABORT_TRANSITIONS.put(JobStatus.FAILED, EnumSet.noneOf(JobStatus.class));
    }

    private JobStatusTransition() {
    }

    public static boolean isAllowed(JobStatus from, JobStatus to) {
        return NORMAL_TRANSITIONS.get(from).contains(to);
    }

    public static boolean isAbortAllowed(JobStatus from) {
        return ABORT_TRANSITIONS.get(from).contains(JobStatus.FAILED);
    }

    public static void requireAllowed(JobStatus from, JobStatus to) {
        if (!isAllowed(from, to)) {
            throw new IllegalStateException("Illegal job status transition: " + from + " -> " + to);
        }
    }

    public static Set<JobStatus> allowedTargets(JobStatus from) {
        return EnumSet.copyOf(NORMAL_TRANSITIONS.get(from));
    }
}
