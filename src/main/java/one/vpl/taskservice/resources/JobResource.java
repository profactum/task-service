package one.vpl.taskservice.resources;

import jakarta.ws.rs.GET;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.POST;
import jakarta.ws.rs.Path;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.Produces;
import jakarta.ws.rs.core.HttpHeaders;
import jakarta.ws.rs.core.MediaType;
import jakarta.ws.rs.core.Response;
import one.vpl.taskservice.api.dto.CreateJobResponse;
import one.vpl.taskservice.api.dto.JobResponse;
import one.vpl.taskservice.api.exception.NotFoundException;
import one.vpl.taskservice.auth.AuthenticatedUser;
import one.vpl.taskservice.auth.TokenAuthenticator;
import one.vpl.taskservice.core.Job;
import one.vpl.taskservice.services.JobService;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Resource stateless: состояние заданий живет только в PostgreSQL,
 * никакие изменяемые поля здесь не хранятся.
 */
@Path("/api/jobs")
@Produces(MediaType.APPLICATION_JSON)
public class JobResource {

    private final JobService jobService;
    private final TokenAuthenticator authenticator;

    public JobResource(JobService jobService, TokenAuthenticator authenticator) {
        this.jobService = jobService;
        this.authenticator = authenticator;
    }

    /**
     * Возвращает 202 немедленно: HTTP-поток не ждет завершения фонового задания.
     * При переполнении пула JobExecutionService выбрасывает прикладное
     * исключение, которое маппер превращает в 503.
     */
    @POST
    public Response create(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization) {
        AuthenticatedUser user = authenticator.requireUser(authorization);
        Job job = jobService.createJob(user.userId());
        return Response.status(Response.Status.ACCEPTED)
                .location(URI.create("/api/jobs/" + job.id()))
                .entity(new CreateJobResponse(job.id().toString(), job.status().name()))
                .build();
    }

    @GET
    public List<JobResponse> list(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization) {
        AuthenticatedUser user = authenticator.requireUser(authorization);
        return jobService.listJobs(user.userId()).stream()
                .map(JobResponse::from)
                .toList();
    }

    @GET
    @Path("/{jobId}")
    public JobResponse get(@HeaderParam(HttpHeaders.AUTHORIZATION) String authorization,
                           @PathParam("jobId") String jobId) {
        AuthenticatedUser user = authenticator.requireUser(authorization);
        return JobResponse.from(jobService.getJob(user.userId(), parseJobId(jobId)));
    }

    /**
     * Синтаксически некорректный идентификатор трактуется как отсутствующее
     * задание: клиент не должен различать эти случаи.
     */
    private static UUID parseJobId(String jobId) {
        try {
            return UUID.fromString(jobId);
        } catch (IllegalArgumentException e) {
            throw NotFoundException.job();
        }
    }
}
