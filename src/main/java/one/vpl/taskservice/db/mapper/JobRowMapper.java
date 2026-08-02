package one.vpl.taskservice.db.mapper;

import one.vpl.taskservice.core.Job;
import one.vpl.taskservice.core.JobStatus;
import org.jdbi.v3.core.mapper.RowMapper;
import org.jdbi.v3.core.statement.StatementContext;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.UUID;

public class JobRowMapper implements RowMapper<Job> {

    @Override
    public Job map(ResultSet rs, StatementContext ctx) throws SQLException {
        return new Job(
                rs.getObject("id", UUID.class),
                rs.getObject("user_id", UUID.class),
                JobStatus.valueOf(rs.getString("status")),
                rs.getInt("progress"),
                rs.getString("error_message"),
                rs.getObject("created_at", OffsetDateTime.class).toInstant(),
                rs.getObject("updated_at", OffsetDateTime.class).toInstant());
    }
}
