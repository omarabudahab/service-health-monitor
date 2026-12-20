package monitor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.List;
import monitor.TestSupport.MutableClock;
import monitor.TestSupport.RecordingNotifier;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class ServiceCheckerTest {

    private final MonitorProperties.ServiceCfg cfg =
            new MonitorProperties.ServiceCfg("balance-api", "http://unused", 1000, 200, null, null, 2);

    private JdbcTemplate jdbc;
    private MutableClock clock;
    private RecordingNotifier notifier;
    private IncidentService incidents;
    private ServiceChecker checker;

    @BeforeEach
    void setUp() {
        jdbc = TestSupport.database();
        clock = new MutableClock(Instant.parse("2026-01-10T10:00:00Z"));
        notifier = new RecordingNotifier();
        incidents = new IncidentService(jdbc, clock, List.of(notifier));
        checker = new ServiceChecker(new ObjectMapper(), clock, new CheckStore(jdbc), incidents);
    }

    @Test
    void opensIncidentAfterConsecutiveFailuresAndClosesOnRecovery() {
        CheckResult bad = new CheckResult(false, 500, 40, "expected status 200 but got 500");
        CheckResult good = new CheckResult(true, 200, 35, "ok");

        checker.apply(cfg, bad);
        assertEquals(0, incidents.all().size());

        clock.advanceSeconds(10);
        checker.apply(cfg, bad);
        assertEquals(1, incidents.all().size());
        assertNull(incidents.all().get(0).closedAt());

        clock.advanceSeconds(10);
        checker.apply(cfg, bad);
        assertEquals(1, incidents.all().size());

        clock.advanceSeconds(10);
        checker.apply(cfg, good);
        Incident incident = incidents.all().get(0);
        assertNotNull(incident.closedAt());
        assertEquals(20, incident.closedAt().getEpochSecond() - incident.openedAt().getEpochSecond());
        assertEquals(List.of("opened:SERVICE_DOWN", "closed:SERVICE_DOWN"), notifier.events);
    }

    @Test
    void storesEveryCheck() {
        checker.apply(cfg, new CheckResult(true, 200, 20, "ok"));
        checker.apply(cfg, new CheckResult(false, 0, -1, "timeout"));
        Integer rows = jdbc.queryForObject("SELECT COUNT(*) FROM check_results", Integer.class);
        assertEquals(2, rows);
    }

    @Test
    void responseAssertionChecksFieldPresenceAndValue() {
        String body = "{\"status\":\"SETTLED\",\"data\":{\"balance\":12.5}}";
        assertNull(checker.assertBody(body, "status", null));
        assertNull(checker.assertBody(body, "data.balance", null));
        assertNull(checker.assertBody(body, "status", "SETTLED"));
        assertNotNull(checker.assertBody(body, "status", "FAILED"));
        assertNotNull(checker.assertBody(body, "missing", null));
        assertNotNull(checker.assertBody("not json", "status", null));
        assertNull(checker.assertBody("not json", null, null));
    }
}
