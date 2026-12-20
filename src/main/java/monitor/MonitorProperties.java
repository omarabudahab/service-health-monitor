package monitor;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties(prefix = "monitor")
public record MonitorProperties(
        List<ServiceCfg> services,
        List<QueryCfg> queries,
        List<LogCfg> logs,
        Webhook webhook,
        Reports reports) {

    public MonitorProperties {
        services = services == null ? List.of() : services;
        queries = queries == null ? List.of() : queries;
        logs = logs == null ? List.of() : logs;
        webhook = webhook == null ? new Webhook(false, null) : webhook;
        reports = reports == null ? new Reports("./reports") : reports;
    }

    public record ServiceCfg(
            String name,
            String url,
            @DefaultValue("3000") long timeoutMs,
            @DefaultValue("200") int expectStatus,
            String jsonField,
            String jsonEquals,
            @DefaultValue("3") int failuresToDown) {}

    public record QueryCfg(String name, String sql, @DefaultValue("200") long slowMs) {}

    public record LogCfg(
            String name,
            String path,
            @DefaultValue("120") long staleAfterSeconds,
            List<String> patterns) {

        public LogCfg {
            patterns = patterns == null ? List.of() : patterns;
        }
    }

    public record Webhook(@DefaultValue("false") boolean enabled, String url) {}

    public record Reports(@DefaultValue("./reports") String dir) {}
}
