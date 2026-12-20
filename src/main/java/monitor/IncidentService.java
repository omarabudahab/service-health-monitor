package monitor;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;

@Service
public class IncidentService {

    private static final RowMapper<Incident> MAPPER = (rs, i) -> {
        long opened = rs.getLong("opened_at");
        long closed = rs.getLong("closed_at");
        Instant closedAt = rs.wasNull() ? null : Instant.ofEpochMilli(closed);
        return new Incident(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getString("type"),
                Instant.ofEpochMilli(opened),
                closedAt,
                rs.getString("detail"));
    };

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final List<Notifier> notifiers;

    public IncidentService(JdbcTemplate jdbc, Clock clock, List<Notifier> notifiers) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.notifiers = notifiers;
    }

    public void open(String name, String type, String detail) {
        if (findOpen(name, type) != null) {
            return;
        }
        jdbc.update("INSERT INTO incidents (name, type, opened_at, detail) VALUES (?, ?, ?, ?)",
                name, type, clock.instant().toEpochMilli(), detail);
        Incident created = findOpen(name, type);
        notifiers.forEach(n -> n.opened(created));
    }

    public void close(String name, String type) {
        Incident open = findOpen(name, type);
        if (open == null) {
            return;
        }
        Instant now = clock.instant();
        jdbc.update("UPDATE incidents SET closed_at = ? WHERE id = ?", now.toEpochMilli(), open.id());
        Incident closed = new Incident(open.id(), open.name(), open.type(), open.openedAt(), now, open.detail());
        notifiers.forEach(n -> n.closed(closed));
    }

    public List<Incident> all() {
        return jdbc.query("SELECT * FROM incidents ORDER BY opened_at", MAPPER);
    }

    private Incident findOpen(String name, String type) {
        List<Incident> found = jdbc.query(
                "SELECT * FROM incidents WHERE name = ? AND type = ? AND closed_at IS NULL", MAPPER, name, type);
        return found.isEmpty() ? null : found.get(0);
    }
}
