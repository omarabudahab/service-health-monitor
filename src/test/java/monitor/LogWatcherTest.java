package monitor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import monitor.TestSupport.MutableClock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LogWatcherTest {

    @TempDir
    Path dir;

    private MutableClock clock;
    private IncidentService incidents;
    private LogWatcher watcher;
    private MonitorProperties.LogCfg cfg;
    private Path log;

    @BeforeEach
    void setUp() throws IOException {
        clock = new MutableClock(Instant.parse("2026-01-10T10:00:30Z"));
        incidents = new IncidentService(TestSupport.database(), clock, List.of());
        watcher = new LogWatcher(clock, incidents);
        log = dir.resolve("server.log");
        Files.writeString(log, "");
        touch();
        cfg = new MonitorProperties.LogCfg("server", log.toString(), 60, List.of("timeout", "connection refused"));
    }

    private void touch() throws IOException {
        Files.setLastModifiedTime(log, FileTime.from(clock.instant()));
    }

    private void append(String text) throws IOException {
        Files.writeString(log, text, StandardOpenOption.APPEND);
        touch();
    }

    @Test
    void countsErrorsWarningsAndPatternsPerMinute() throws IOException {
        watcher.check(cfg);
        append("2026-01-10T10:00:31Z ERROR Timeout calling switch\n"
                + "2026-01-10T10:00:32Z WARN slow\n"
                + "2026-01-10T10:00:33Z ERROR connection refused by db\n"
                + "2026-01-10T10:00:34Z INFO fine\n");
        watcher.check(cfg);

        LogWatcher.MinuteCount minute = watcher.recent("server", 5).get(0);
        assertEquals(2, minute.errors());
        assertEquals(1, minute.warns());
        assertEquals(1, minute.patternHits().get("timeout"));
        assertEquals(1, minute.patternHits().get("connection refused"));
    }

    @Test
    void ignoresPartialLastLineUntilItIsComplete() throws IOException {
        watcher.check(cfg);
        append("ERROR first\nERROR seco");
        watcher.check(cfg);
        assertEquals(1, watcher.recent("server", 5).get(0).errors());
        append("nd\n");
        watcher.check(cfg);
        assertEquals(2, watcher.recent("server", 5).get(0).errors());
    }

    @Test
    void raisesStaleWhenNothingIsWrittenForTooLongAndClearsWhenWritesResume() throws IOException {
        assertFalse(watcher.check(cfg).stale());

        clock.advanceSeconds(61);
        LogWatcher.LogStatus status = watcher.check(cfg);
        assertTrue(status.stale());
        assertEquals("LOG_STALE", incidents.all().get(0).type());
        assertNotNull(status.detail());

        append("INFO back\n");
        assertFalse(watcher.check(cfg).stale());
        assertNotNull(incidents.all().get(0).closedAt());
    }

    @Test
    void missingFileIsStale() {
        var missing = new MonitorProperties.LogCfg("gone", dir.resolve("nope.log").toString(), 60, List.of());
        LogWatcher.LogStatus status = watcher.check(missing);
        assertTrue(status.stale());
        assertTrue(status.detail().contains("missing"));
        assertEquals("LOG_STALE", incidents.all().get(0).type());
    }

    @Test
    void notStaleExactlyAtTheLimit() throws IOException {
        clock.advanceSeconds(60);
        assertFalse(watcher.check(cfg).stale());
    }
}
