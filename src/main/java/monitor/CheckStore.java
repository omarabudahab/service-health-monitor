package monitor;

import java.time.Instant;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class CheckStore {

    private final JdbcTemplate jdbc;

    public CheckStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void save(String kind, String name, Instant at, String outcome, int status, long latencyMs, String detail) {
        String trimmed = detail == null ? null : detail.substring(0, Math.min(detail.length(), 500));
        jdbc.update(
                "INSERT INTO check_results (kind, name, ts, outcome, status, latency_ms, detail) VALUES (?, ?, ?, ?, ?, ?, ?)",
                kind, name, at.toEpochMilli(), outcome, status, latencyMs, trimmed);
    }
}
