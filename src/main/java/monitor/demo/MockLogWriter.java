package monitor.demo;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Clock;
import java.util.Random;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "monitor.demo.enabled", havingValue = "true", matchIfMissing = true)
public class MockLogWriter {

    private final Path file;
    private final Clock clock;
    private final Random random = new Random();
    private volatile boolean paused;

    public MockLogWriter(@Value("${monitor.demo.log-path:./logs/mock-server.log}") String path, Clock clock) {
        this.file = Path.of(path);
        this.clock = clock;
    }

    public synchronized void write(String level, String message) {
        if (paused) {
            return;
        }
        try {
            if (file.getParent() != null) {
                Files.createDirectories(file.getParent());
            }
            Files.writeString(file, clock.instant() + " " + level + " " + message + System.lineSeparator(),
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void setPaused(boolean paused) {
        this.paused = paused;
    }

    public boolean isPaused() {
        return paused;
    }

    @Scheduled(fixedDelay = 2000)
    void background() {
        double r = random.nextDouble();
        if (r < 0.05) {
            write("ERROR", "timeout calling card-switch after 3000 ms");
        } else if (r < 0.08) {
            write("ERROR", "connection refused by ledger-db replica");
        } else if (r < 0.20) {
            write("WARN", "slow response from core-ledger, 1400 ms");
        } else {
            write("INFO", "heartbeat ok");
        }
    }
}
