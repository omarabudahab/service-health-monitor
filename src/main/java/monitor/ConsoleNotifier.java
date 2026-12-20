package monitor;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class ConsoleNotifier implements Notifier {

    private static final Logger log = LoggerFactory.getLogger(ConsoleNotifier.class);

    @Override
    public void opened(Incident incident) {
        log.warn("INCIDENT OPENED {} {} - {}", incident.type(), incident.name(), incident.detail());
    }

    @Override
    public void closed(Incident incident) {
        log.info("INCIDENT CLOSED {} {} after {}s", incident.type(), incident.name(),
                incident.closedAt().getEpochSecond() - incident.openedAt().getEpochSecond());
    }
}
