package monitor.report;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import monitor.LogWatcher;
import monitor.MonitorProperties;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReportController {

    private final ReportService reports;
    private final DailyReportJob dailyJob;
    private final LogWatcher logs;
    private final MonitorProperties props;
    private final Clock clock;

    public ReportController(ReportService reports, DailyReportJob dailyJob, LogWatcher logs,
                            MonitorProperties props, Clock clock) {
        this.reports = reports;
        this.dailyJob = dailyJob;
        this.logs = logs;
        this.props = props;
        this.clock = clock;
    }

    @GetMapping("/api/report")
    public Report report(@RequestParam(required = false) String from, @RequestParam(required = false) String to) {
        return build(from, to);
    }

    @GetMapping(value = "/report.html", produces = MediaType.TEXT_HTML_VALUE)
    public String html(@RequestParam(required = false) String from, @RequestParam(required = false) String to) {
        return ReportHtml.render(build(from, to));
    }

    @GetMapping("/api/logs")
    public Map<String, List<LogWatcher.MinuteCount>> logCounts() {
        Map<String, List<LogWatcher.MinuteCount>> out = new LinkedHashMap<>();
        props.logs().forEach(cfg -> out.put(cfg.name(), logs.recent(cfg.name(), 30)));
        return out;
    }

    @PostMapping("/api/report/write")
    public Map<String, String> write(@RequestParam(required = false) String date) {
        LocalDate day = date == null ? LocalDate.now(clock) : LocalDate.parse(date);
        return Map.of("file", dailyJob.writeFor(day).toString());
    }

    private Report build(String from, String to) {
        Instant end = parse(to, clock.instant(), true);
        Instant start = parse(from, end.minus(Duration.ofHours(24)), false);
        return reports.build(start, end);
    }

    private static Instant parse(String value, Instant fallback, boolean endOfDay) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        if (value.length() == 10) {
            LocalDate day = LocalDate.parse(value);
            return (endOfDay ? day.plusDays(1) : day).atStartOfDay(ZoneOffset.UTC).toInstant();
        }
        return Instant.parse(value);
    }
}
