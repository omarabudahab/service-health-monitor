package monitor;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
public class ServiceChecker {

    private final HttpClient http = HttpClient.newHttpClient();
    private final ObjectMapper mapper;
    private final Clock clock;
    private final CheckStore store;
    private final IncidentService incidents;
    private final Map<String, HealthState> states = new ConcurrentHashMap<>();

    public ServiceChecker(ObjectMapper mapper, Clock clock, CheckStore store, IncidentService incidents) {
        this.mapper = mapper;
        this.clock = clock;
        this.store = store;
        this.incidents = incidents;
    }

    public void check(MonitorProperties.ServiceCfg cfg) {
        apply(cfg, probe(cfg));
    }

    public HealthState.Transition apply(MonitorProperties.ServiceCfg cfg, CheckResult result) {
        store.save("SERVICE", cfg.name(), clock.instant(), result.ok() ? "OK" : "FAIL",
                result.status(), result.latencyMs(), result.detail());
        HealthState.Transition t = states
                .computeIfAbsent(cfg.name(), k -> new HealthState())
                .record(result.ok(), cfg.failuresToDown());
        if (t == HealthState.Transition.WENT_DOWN) {
            incidents.open(cfg.name(), "SERVICE_DOWN", result.detail());
        } else if (t == HealthState.Transition.RECOVERED) {
            incidents.close(cfg.name(), "SERVICE_DOWN");
        }
        return t;
    }

    public CheckResult probe(MonitorProperties.ServiceCfg cfg) {
        long start = System.nanoTime();
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(cfg.url()))
                    .timeout(Duration.ofMillis(cfg.timeoutMs()))
                    .GET()
                    .build();
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
            long ms = (System.nanoTime() - start) / 1_000_000;
            int code = response.statusCode();
            if (code != cfg.expectStatus()) {
                return new CheckResult(false, code, ms, "expected status " + cfg.expectStatus() + " but got " + code);
            }
            String problem = assertBody(response.body(), cfg.jsonField(), cfg.jsonEquals());
            return problem == null
                    ? new CheckResult(true, code, ms, "ok")
                    : new CheckResult(false, code, ms, problem);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new CheckResult(false, 0, -1, "interrupted");
        } catch (Exception e) {
            return new CheckResult(false, 0, -1, e.getClass().getSimpleName() + ": " + e.getMessage());
        }
    }

    public String assertBody(String body, String field, String expected) {
        if (field == null || field.isBlank()) {
            return null;
        }
        try {
            JsonNode node = mapper.readTree(body).at("/" + field.replace('.', '/'));
            if (node.isMissingNode() || node.isNull()) {
                return "field '" + field + "' missing in response";
            }
            if (expected != null && !expected.equals(node.asText())) {
                return "field '" + field + "' was '" + node.asText() + "', expected '" + expected + "'";
            }
            return null;
        } catch (Exception e) {
            return "response is not valid JSON";
        }
    }
}
