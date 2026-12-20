package monitor.report;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import monitor.MonitorProperties;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class DailyReportJob {

    private final ReportService reports;
    private final MonitorProperties props;
    private final Clock clock;

    public DailyReportJob(ReportService reports, MonitorProperties props, Clock clock) {
        this.reports = reports;
        this.props = props;
        this.clock = clock;
    }

    @Scheduled(cron = "${monitor.reports.cron:0 5 0 * * *}", zone = "UTC")
    public void writeYesterday() {
        writeFor(LocalDate.now(clock).minusDays(1));
    }

    public Path writeFor(LocalDate day) {
        Report report = reports.build(
                day.atStartOfDay(ZoneOffset.UTC).toInstant(),
                day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant());
        Path file = Path.of(props.reports().dir(), "report-" + day + ".html");
        try {
            Files.createDirectories(file.getParent());
            Files.writeString(file, ReportHtml.render(report));
            return file;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
