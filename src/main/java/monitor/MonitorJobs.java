package monitor;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class MonitorJobs {

    private final MonitorProperties props;
    private final ServiceChecker services;
    private final QueryChecker queries;
    private final LogWatcher logs;

    public MonitorJobs(MonitorProperties props, ServiceChecker services, QueryChecker queries, LogWatcher logs) {
        this.props = props;
        this.services = services;
        this.queries = queries;
        this.logs = logs;
    }

    @Scheduled(initialDelay = 5000, fixedDelayString = "${monitor.interval-ms:10000}")
    void checkServices() {
        props.services().forEach(services::check);
    }

    @Scheduled(initialDelay = 5000, fixedDelayString = "${monitor.interval-ms:10000}")
    void checkQueries() {
        props.queries().forEach(queries::run);
    }

    @Scheduled(initialDelay = 3000, fixedDelayString = "${monitor.log-interval-ms:2000}")
    void watchLogs() {
        props.logs().forEach(logs::check);
    }
}
