package monitor.report;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class ReportService {

    private record Row(String kind, String name, String outcome, long latencyMs) {}

    private final JdbcTemplate jdbc;
    private final Clock clock;

    public ReportService(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public Report build(Instant from, Instant to) {
        List<Row> rows = jdbc.query(
                "SELECT kind, name, outcome, latency_ms FROM check_results WHERE ts >= ? AND ts <= ?",
                (rs, i) -> new Row(rs.getString(1), rs.getString(2), rs.getString(3), rs.getLong(4)),
                from.toEpochMilli(), to.toEpochMilli());

        List<Report.ServiceSummary> services = new ArrayList<>();
        group(rows, "SERVICE").forEach((name, list) -> {
            int ok = (int) list.stream().filter(r -> r.outcome().equals("OK")).count();
            List<Long> latencies = latencies(list);
            services.add(new Report.ServiceSummary(name, list.size(), Stats.uptimePercent(ok, list.size()),
                    Stats.percentile(latencies, 0.50), Stats.percentile(latencies, 0.95)));
        });

        List<Report.QuerySummary> queries = new ArrayList<>();
        group(rows, "QUERY").forEach((name, list) -> {
            int slow = (int) list.stream().filter(r -> r.outcome().equals("SLOW")).count();
            int failed = (int) list.stream().filter(r -> r.outcome().equals("FAILED")).count();
            List<Long> latencies = latencies(list.stream().filter(r -> !r.outcome().equals("FAILED")).toList());
            queries.add(new Report.QuerySummary(name, list.size(), slow, failed,
                    Stats.average(latencies), Stats.percentile(latencies, 0.95)));
        });

        return new Report(from, to, services, queries, incidents(from, to));
    }

    private List<Report.IncidentSummary> incidents(Instant from, Instant to) {
        Instant now = clock.instant();
        Instant horizon = now.isBefore(to) ? now : to;
        return jdbc.query(
                "SELECT name, type, opened_at, closed_at, detail FROM incidents "
                        + "WHERE opened_at <= ? AND (closed_at IS NULL OR closed_at >= ?) ORDER BY opened_at",
                (rs, i) -> {
                    Instant opened = Instant.ofEpochMilli(rs.getLong("opened_at"));
                    long closedMs = rs.getLong("closed_at");
                    Instant closed = rs.wasNull() ? null : Instant.ofEpochMilli(closedMs);
                    Instant end = closed != null ? closed : horizon;
                    long seconds = Math.max(0, end.getEpochSecond() - opened.getEpochSecond());
                    return new Report.IncidentSummary(rs.getString("name"), rs.getString("type"), opened, closed,
                            seconds, closed == null, rs.getString("detail"));
                },
                to.toEpochMilli(), from.toEpochMilli());
    }

    private Map<String, List<Row>> group(List<Row> rows, String kind) {
        return rows.stream()
                .filter(r -> r.kind().equals(kind))
                .collect(Collectors.groupingBy(Row::name, TreeMap::new, Collectors.toList()));
    }

    private List<Long> latencies(List<Row> rows) {
        List<Long> values = rows.stream().map(Row::latencyMs).filter(v -> v >= 0).collect(Collectors.toList());
        Collections.sort(values);
        return values;
    }
}
