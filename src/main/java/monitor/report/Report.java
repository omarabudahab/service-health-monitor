package monitor.report;

import java.time.Instant;
import java.util.List;

public record Report(
        Instant from,
        Instant to,
        List<ServiceSummary> services,
        List<QuerySummary> queries,
        List<IncidentSummary> incidents) {

    public record ServiceSummary(String name, int checks, Double uptimePercent, Long p50Ms, Long p95Ms) {}

    public record QuerySummary(String name, int runs, int slow, int failed, Long avgMs, Long p95Ms) {}

    public record IncidentSummary(
            String name,
            String type,
            Instant openedAt,
            Instant closedAt,
            long durationSeconds,
            boolean stillOpen,
            String detail) {}
}
