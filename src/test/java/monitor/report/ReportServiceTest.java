package monitor.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder;
import org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType;

class ReportServiceTest {

    private static final Instant FROM = Instant.parse("2026-01-10T00:00:00Z");
    private static final Instant TO = Instant.parse("2026-01-11T00:00:00Z");

    private JdbcTemplate jdbc;
    private ReportService service;

    @BeforeEach
    void setUp() {
        jdbc = new JdbcTemplate(new EmbeddedDatabaseBuilder()
                .generateUniqueName(true)
                .setType(EmbeddedDatabaseType.H2)
                .addScript("schema.sql")
                .build());
        service = new ReportService(jdbc, Clock.fixed(Instant.parse("2026-01-12T00:00:00Z"), ZoneOffset.UTC));
    }

    private void check(String kind, String name, int minute, String outcome, long latency) {
        jdbc.update("INSERT INTO check_results (kind, name, ts, outcome, status, latency_ms) VALUES (?, ?, ?, ?, 0, ?)",
                kind, name, FROM.plusSeconds(minute * 60L).toEpochMilli(), outcome, latency);
    }

    @Test
    void computesUptimeAndLatencyPercentilesPerService() {
        for (int i = 1; i <= 8; i++) {
            check("SERVICE", "balance-api", i, "OK", i * 10L);
        }
        check("SERVICE", "balance-api", 9, "FAIL", 500);
        check("SERVICE", "balance-api", 10, "FAIL", -1);

        Report report = service.build(FROM, TO);
        Report.ServiceSummary s = report.services().get(0);
        assertEquals("balance-api", s.name());
        assertEquals(10, s.checks());
        assertEquals(80.0, s.uptimePercent());
        assertEquals(50L, s.p50Ms());
        assertEquals(500L, s.p95Ms());
    }

    @Test
    void countsSlowAndFailedQueries() {
        check("QUERY", "balance-inquiry", 1, "OK", 10);
        check("QUERY", "balance-inquiry", 2, "SLOW", 400);
        check("QUERY", "balance-inquiry", 3, "FAILED", 5);
        check("QUERY", "balance-inquiry", 4, "OK", 30);

        Report.QuerySummary q = service.build(FROM, TO).queries().get(0);
        assertEquals(4, q.runs());
        assertEquals(1, q.slow());
        assertEquals(1, q.failed());
        assertEquals(147L, q.avgMs());
        assertEquals(400L, q.p95Ms());
    }

    @Test
    void ignoresChecksOutsideTheRange() {
        check("SERVICE", "balance-api", 5, "OK", 10);
        jdbc.update("INSERT INTO check_results (kind, name, ts, outcome, status, latency_ms) VALUES ('SERVICE','balance-api',?, 'FAIL', 0, 1)",
                TO.plusSeconds(60).toEpochMilli());
        Report.ServiceSummary s = service.build(FROM, TO).services().get(0);
        assertEquals(1, s.checks());
        assertEquals(100.0, s.uptimePercent());
    }

    @Test
    void incidentDurationsAreComputedForClosedAndOpenIncidents() {
        jdbc.update("INSERT INTO incidents (name, type, opened_at, closed_at, detail) VALUES ('balance-api','SERVICE_DOWN',?,?, 'down')",
                FROM.plusSeconds(3600).toEpochMilli(), FROM.plusSeconds(3600 + 300).toEpochMilli());
        jdbc.update("INSERT INTO incidents (name, type, opened_at, detail) VALUES ('mock-server','LOG_STALE',?, 'stale')",
                FROM.plusSeconds(7200).toEpochMilli());
        jdbc.update("INSERT INTO incidents (name, type, opened_at, closed_at, detail) VALUES ('old','SERVICE_DOWN',?,?, 'x')",
                FROM.minusSeconds(9000).toEpochMilli(), FROM.minusSeconds(8000).toEpochMilli());

        List<Report.IncidentSummary> incidents = service.build(FROM, TO).incidents();
        assertEquals(2, incidents.size());
        assertEquals(300, incidents.get(0).durationSeconds());
        assertFalse(incidents.get(0).stillOpen());
        assertTrue(incidents.get(1).stillOpen());
        assertEquals(TO.getEpochSecond() - FROM.getEpochSecond() - 7200, incidents.get(1).durationSeconds());
    }

    @Test
    void htmlRendersNamesAndEscapesDetail() {
        jdbc.update("INSERT INTO incidents (name, type, opened_at, detail) VALUES ('svc','SERVICE_DOWN',?, '<b>boom</b>')",
                FROM.plusSeconds(60).toEpochMilli());
        check("SERVICE", "balance-api", 1, "OK", 12);
        String html = ReportHtml.render(service.build(FROM, TO));
        assertTrue(html.contains("balance-api"));
        assertTrue(html.contains("&lt;b&gt;boom&lt;/b&gt;"));
        assertFalse(html.contains("<b>boom"));
    }
}
