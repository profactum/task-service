package one.vpl.taskservice;

import io.dropwizard.configuration.EnvironmentVariableSubstitutor;
import io.dropwizard.configuration.SubstitutingSourceProvider;
import io.dropwizard.core.Application;
import io.dropwizard.core.setup.Bootstrap;
import io.dropwizard.core.setup.Environment;
import io.dropwizard.db.DataSourceFactory;
import io.dropwizard.jdbi3.JdbiFactory;
import io.dropwizard.migrations.MigrationsBundle;
import one.vpl.taskservice.api.exception.ApiExceptionMapper;
import one.vpl.taskservice.api.exception.GenericExceptionMapper;
import one.vpl.taskservice.api.exception.JsonParsingExceptionMapper;
import one.vpl.taskservice.auth.PasswordHasher;
import one.vpl.taskservice.auth.TokenAuthenticator;
import one.vpl.taskservice.db.JobDao;
import one.vpl.taskservice.db.SessionDao;
import one.vpl.taskservice.db.UserDao;
import one.vpl.taskservice.db.mapper.JobRowMapper;
import one.vpl.taskservice.db.mapper.UserRowMapper;
import one.vpl.taskservice.health.PostgresHealthCheck;
import one.vpl.taskservice.resources.JobResource;
import one.vpl.taskservice.resources.UserResource;
import one.vpl.taskservice.services.JobExecutionService;
import one.vpl.taskservice.services.JobService;
import one.vpl.taskservice.services.UserService;
import one.vpl.taskservice.websocket.JobEventPublisher;
import one.vpl.taskservice.websocket.WebSocketBootstrap;
import one.vpl.taskservice.websocket.WebSocketSessionRegistry;
import org.jdbi.v3.core.Jdbi;
import org.jdbi.v3.sqlobject.SqlObjectPlugin;

public class TaskServiceApplication extends Application<TaskServiceConfiguration> {

    public static void main(String[] args) throws Exception {
        new TaskServiceApplication().run(args);
    }

    @Override
    public String getName() {
        return "task-service";
    }

    @Override
    public void initialize(Bootstrap<TaskServiceConfiguration> bootstrap) {
        bootstrap.setConfigurationSourceProvider(new SubstitutingSourceProvider(
                bootstrap.getConfigurationSourceProvider(),
                new EnvironmentVariableSubstitutor(false)));

        bootstrap.addBundle(new MigrationsBundle<TaskServiceConfiguration>() {
            @Override
            public DataSourceFactory getDataSourceFactory(TaskServiceConfiguration configuration) {
                return configuration.getDatabase();
            }

            @Override
            public String getMigrationsFileName() {
                return "db/migration/migrations.xml";
            }
        });
    }

    /**
     * Единственная точка сборки зависимостей: всё создается вручную через
     * конструкторы. DI-фреймворк, reflection-сканирование classpath и
     * глобальные изменяемые singleton-объекты не используются.
     */
    @Override
    public void run(TaskServiceConfiguration configuration, Environment environment) {
        final JdbiFactory jdbiFactory = new JdbiFactory();
        // Имя, переданное в JdbiFactory, используется и для метрик, и для
        // health check, который Dropwizard регистрирует автоматически.
        // Оно должно отличаться от имени явного health check ниже.
        final Jdbi jdbi = jdbiFactory.build(environment, configuration.getDatabase(), "jdbi");
        jdbi.installPlugin(new SqlObjectPlugin());
        jdbi.registerRowMapper(new UserRowMapper());
        jdbi.registerRowMapper(new JobRowMapper());

        final UserDao userDao = jdbi.onDemand(UserDao.class);
        final SessionDao sessionDao = jdbi.onDemand(SessionDao.class);
        final JobDao jobDao = jdbi.onDemand(JobDao.class);

        final PasswordHasher passwordHasher = new PasswordHasher();
        final TokenAuthenticator authenticator = new TokenAuthenticator(sessionDao);
        final UserService userService = new UserService(userDao, sessionDao, passwordHasher);

        final WebSocketSessionRegistry sessionRegistry = new WebSocketSessionRegistry();
        final JobEventPublisher eventPublisher =
                new JobEventPublisher(sessionRegistry, environment.getObjectMapper());

        final JobExecutionService executionService =
                new JobExecutionService(jobDao, eventPublisher, configuration.getJobExecutor());
        // Пул исполнителей останавливается вместе с сервером.
        environment.lifecycle().manage(executionService);

        final JobService jobService = new JobService(jobDao, executionService);

        // Незавершенные задания предыдущего запуска переводятся в FAILED
        // до того, как сервер начнет принимать новые запросы.
        jobService.failUnfinishedJobsOnStartup();

        environment.jersey().register(new ApiExceptionMapper());
        environment.jersey().register(new JsonParsingExceptionMapper());
        environment.jersey().register(new GenericExceptionMapper());
        environment.jersey().register(new UserResource(userService));
        environment.jersey().register(new JobResource(jobService, authenticator));

        // Явная проверка доступности PostgreSQL. Идет в дополнение к
        // автоматическому check'у "jdbi" от JdbiFactory.
        environment.healthChecks().register("postgresql", new PostgresHealthCheck(jdbi));

        WebSocketBootstrap.register(environment, authenticator, sessionRegistry);
    }
}
