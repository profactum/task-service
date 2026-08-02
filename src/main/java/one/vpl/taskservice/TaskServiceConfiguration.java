package one.vpl.taskservice;

import com.fasterxml.jackson.annotation.JsonProperty;
import io.dropwizard.core.Configuration;
import io.dropwizard.db.DataSourceFactory;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

public class TaskServiceConfiguration extends Configuration {

    @Valid
    @NotNull
    private DataSourceFactory database = new DataSourceFactory();

    @Valid
    @NotNull
    private JobExecutorFactory jobExecutor = new JobExecutorFactory();

    @JsonProperty("database")
    public DataSourceFactory getDatabase() {
        return database;
    }

    @JsonProperty("database")
    public void setDatabase(DataSourceFactory database) {
        this.database = database;
    }

    @JsonProperty("jobExecutor")
    public JobExecutorFactory getJobExecutor() {
        return jobExecutor;
    }

    @JsonProperty("jobExecutor")
    public void setJobExecutor(JobExecutorFactory jobExecutor) {
        this.jobExecutor = jobExecutor;
    }
}
