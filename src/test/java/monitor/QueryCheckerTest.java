package monitor;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.time.Instant;
import java.util.List;
import monitor.TestSupport.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class QueryCheckerTest {

    private JdbcTemplate jdbc;
    private IncidentService incidents;
    private QueryChecker checker;

    @BeforeEach
    void setUp() {
        jdbc = TestSupport.database();
        MutableClock clock = new MutableClock(Instant.parse("2026-01-10T10:00:00Z"));
        incidents = new IncidentService(jdbc, clock, List.of());
        checker = new QueryChecker(jdbc, clock, new CheckStore(jdbc), incidents);
        jdbc.update("INSERT INTO accounts (id, owner, balance) VALUES (1001, 'sample', 10.00)");
    }

    @Test
    void classifiesByDurationAndFailure() {
        assertEquals("OK", QueryChecker.classify(50, 100, false));
        assertEquals("OK", QueryChecker.classify(100, 100, false));
        assertEquals("SLOW", QueryChecker.classify(101, 100, false));
        assertEquals("FAILED", QueryChecker.classify(5, 100, true));
    }

    @Test
    void flagsSlowQueryAndOpensIncident() {
        var cfg = new MonitorProperties.QueryCfg("balance-inquiry", "SELECT balance FROM accounts WHERE id = 1001", -1);
        assertEquals("SLOW", checker.run(cfg));
        assertEquals("QUERY_SLOW", incidents.all().get(0).type());
    }

    @Test
    void fastQueryIsOkAndClosesEarlierSlowIncident() {
        var slow = new MonitorProperties.QueryCfg("balance-inquiry", "SELECT balance FROM accounts WHERE id = 1001", -1);
        var fast = new MonitorProperties.QueryCfg("balance-inquiry", "SELECT balance FROM accounts WHERE id = 1001", 60000);
        checker.run(slow);
        assertEquals("OK", checker.run(fast));
        assertEquals(false, incidents.all().get(0).closedAt() == null);
    }

    @Test
    void failingQueryIsFailedAndStored() {
        var cfg = new MonitorProperties.QueryCfg("broken", "SELECT * FROM no_such_table", 100);
        assertEquals("FAILED", checker.run(cfg));
        assertEquals("QUERY_FAILED", incidents.all().get(0).type());
        String outcome = jdbc.queryForObject("SELECT outcome FROM check_results WHERE name = 'broken'", String.class);
        assertEquals("FAILED", outcome);
    }
}
