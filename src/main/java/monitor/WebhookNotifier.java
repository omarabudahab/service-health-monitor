package monitor;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "monitor.webhook.enabled", havingValue = "true")
public class WebhookNotifier implements Notifier {

    private static final Logger log = LoggerFactory.getLogger(WebhookNotifier.class);

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper mapper;
    private final String url;

    public WebhookNotifier(ObjectMapper mapper, MonitorProperties props) {
        this.mapper = mapper;
        this.url = props.webhook().url();
    }

    @Override
    public void opened(Incident incident) {
        post("opened", incident);
    }

    @Override
    public void closed(Incident incident) {
        post("closed", incident);
    }

    private void post(String event, Incident incident) {
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("event", event);
            body.put("name", incident.name());
            body.put("type", incident.type());
            body.put("openedAt", incident.openedAt().toString());
            body.put("closedAt", incident.closedAt() == null ? null : incident.closedAt().toString());
            body.put("detail", incident.detail());
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(5))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(mapper.writeValueAsString(body)))
                    .build();
            HttpResponse<Void> response = http.send(request, HttpResponse.BodyHandlers.discarding());
            if (response.statusCode() >= 300) {
                log.warn("webhook answered {}", response.statusCode());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            log.warn("webhook failed: {}", e.getMessage());
        }
    }
}
