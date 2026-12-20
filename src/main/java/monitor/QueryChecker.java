package monitor;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class QueryChecker {

    private final JdbcTemplate jdbc;
    private final Clock clock;
    private final CheckStore store;
    private final IncidentService incidents;

    public QueryChecker(JdbcTemplate jdbc, Clock clock, CheckStore store, IncidentService incidents) {
        this.jdbc = jdbc;
        this.clock = clock;
        this.store = store;
        this.incidents = incidents;
    }

    public static String classify(long durationMs, long slowMs, boolean failed) {
        if (failed) {
            return "FAILED";
        }
        return durationMs > slowMs ? "SLOW" : "OK";
    }

    public String run(MonitorProperties.QueryCfg cfg) {
        long start = System.nanoTime();
        boolean failed = false;
        String detail;
        try {
            List<Map<String, Object>> rows = jdbc.queryForList(cfg.sql());
            detail = rows.isEmpty() ? "no rows" : String.valueOf(rows.get(0).values().iterator().next());
        } catch (Exception e) {
            failed = true;
            detail = e.getMessage();
        }
        long ms = (System.nanoTime() - start) / 1_000_000;
        String outcome = classify(ms, cfg.slowMs(), failed);
        store.save("QUERY", cfg.name(), clock.instant(), outcome, 0, ms, detail);
        update(cfg.name(), "QUERY_FAILED", outcome.equals("FAILED"), detail);
        update(cfg.name(), "QUERY_SLOW", outcome.equals("SLOW"), "took " + ms + " ms, limit " + cfg.slowMs() + " ms");
        return outcome;
    }

    private void update(String name, String type, boolean bad, String detail) {
        if (bad) {
            incidents.open(name, type, detail);
        } else {
            incidents.close(name, type);
        }
    }
}
