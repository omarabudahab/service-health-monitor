package monitor;

import java.io.IOException;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

@Component
public class LogWatcher {

    public record LogStatus(String name, boolean stale, String detail) {}

    public record MinuteCount(Instant minute, int errors, int warns, Map<String, Integer> patternHits) {}

    private static final Pattern ERROR = Pattern.compile("\\bERROR\\b");
    private static final Pattern WARN = Pattern.compile("\\bWARN(ING)?\\b");
    private static final long KEEP_SECONDS = 2 * 60 * 60;

    private static class Bucket {
        int errors;
        int warns;
        final Map<String, Integer> hits = new TreeMap<>();
    }

    private static class FileState {
        long position = -1;
        final TreeMap<Long, Bucket> buckets = new TreeMap<>();
    }

    private final Clock clock;
    private final IncidentService incidents;
    private final Map<String, FileState> states = new HashMap<>();

    public LogWatcher(Clock clock, IncidentService incidents) {
        this.clock = clock;
        this.incidents = incidents;
    }

    public synchronized LogStatus check(MonitorProperties.LogCfg cfg) {
        Path path = Path.of(cfg.path());
        LogStatus status;
        try {
            if (!Files.exists(path)) {
                states.computeIfAbsent(cfg.name(), k -> new FileState()).position = 0;
                status = new LogStatus(cfg.name(), true, "log file missing: " + path);
            } else {
                readNew(cfg, path);
                Instant lastWrite = Files.getLastModifiedTime(path).toInstant();
                long idle = Duration.between(lastWrite, clock.instant()).getSeconds();
                boolean stale = idle > cfg.staleAfterSeconds();
                status = new LogStatus(cfg.name(), stale,
                        stale ? "no writes for " + idle + "s, limit " + cfg.staleAfterSeconds() + "s"
                                : "last write " + idle + "s ago");
            }
        } catch (IOException e) {
            status = new LogStatus(cfg.name(), true, "cannot read log: " + e.getMessage());
        }
        if (status.stale()) {
            incidents.open(cfg.name(), "LOG_STALE", status.detail());
        } else {
            incidents.close(cfg.name(), "LOG_STALE");
        }
        return status;
    }

    public synchronized List<MinuteCount> recent(String name, int minutes) {
        FileState state = states.get(name);
        List<MinuteCount> out = new ArrayList<>();
        if (state == null) {
            return out;
        }
        long from = clock.instant().truncatedTo(ChronoUnit.MINUTES).getEpochSecond() - 60L * (minutes - 1);
        state.buckets.tailMap(from).forEach((sec, b) ->
                out.add(new MinuteCount(Instant.ofEpochSecond(sec), b.errors, b.warns, Map.copyOf(b.hits))));
        return out;
    }

    private void readNew(MonitorProperties.LogCfg cfg, Path path) throws IOException {
        FileState state = states.computeIfAbsent(cfg.name(), k -> new FileState());
        long size = Files.size(path);
        if (state.position < 0) {
            state.position = size;
            return;
        }
        if (size < state.position) {
            state.position = 0;
        }
        if (size == state.position) {
            return;
        }
        byte[] buf = new byte[(int) Math.min(size - state.position, 4_000_000L)];
        try (RandomAccessFile file = new RandomAccessFile(path.toFile(), "r")) {
            file.seek(state.position);
            file.readFully(buf);
        }
        int end = -1;
        for (int i = buf.length - 1; i >= 0; i--) {
            if (buf[i] == '\n') {
                end = i;
                break;
            }
        }
        if (end < 0) {
            return;
        }
        state.position += end + 1;
        long minute = clock.instant().truncatedTo(ChronoUnit.MINUTES).getEpochSecond();
        Bucket bucket = state.buckets.computeIfAbsent(minute, k -> new Bucket());
        for (String line : new String(buf, 0, end + 1, StandardCharsets.UTF_8).split("\n")) {
            count(cfg, bucket, line);
        }
        state.buckets.headMap(minute - KEEP_SECONDS).clear();
    }

    private void count(MonitorProperties.LogCfg cfg, Bucket bucket, String line) {
        if (ERROR.matcher(line).find()) {
            bucket.errors++;
        } else if (WARN.matcher(line).find()) {
            bucket.warns++;
        }
        String lower = line.toLowerCase();
        for (String pattern : cfg.patterns()) {
            if (lower.contains(pattern.toLowerCase())) {
                bucket.hits.merge(pattern, 1, Integer::sum);
            }
        }
    }
}
