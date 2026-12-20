package monitor.demo;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Random;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/mock")
@ConditionalOnProperty(name = "monitor.demo.enabled", havingValue = "true", matchIfMissing = true)
public class MockBankController {

    private final MockLogWriter logWriter;
    private final Random random = new Random();
    private volatile boolean outage;

    public MockBankController(MockLogWriter logWriter) {
        this.logWriter = logWriter;
    }

    @GetMapping("/balance")
    public ResponseEntity<Map<String, Object>> balance(@RequestParam(defaultValue = "1001") long account)
            throws InterruptedException {
        ResponseEntity<Map<String, Object>> failure = misbehave("balance");
        if (failure != null) {
            return failure;
        }
        BigDecimal balance = BigDecimal.valueOf(random.nextInt(500000), 2);
        return ResponseEntity.ok(Map.of("accountId", account, "balance", balance, "currency", "USD"));
    }

    @GetMapping("/transfer-status")
    public ResponseEntity<Map<String, Object>> transferStatus(@RequestParam(defaultValue = "77") long id)
            throws InterruptedException {
        ResponseEntity<Map<String, Object>> failure = misbehave("transfer-status");
        if (failure != null) {
            return failure;
        }
        String status = random.nextInt(4) == 0 ? "PENDING" : "SETTLED";
        return ResponseEntity.ok(Map.of("transferId", id, "status", status));
    }

    @PostMapping("/outage")
    public Map<String, Object> outage(@RequestParam boolean on) {
        outage = on;
        return Map.of("outage", outage);
    }

    @PostMapping("/log/pause")
    public Map<String, Object> pauseLog() {
        logWriter.setPaused(true);
        return Map.of("logPaused", true);
    }

    @PostMapping("/log/resume")
    public Map<String, Object> resumeLog() {
        logWriter.setPaused(false);
        return Map.of("logPaused", false);
    }

    @GetMapping("/state")
    public Map<String, Object> state() {
        return Map.of("outage", outage, "logPaused", logWriter.isPaused());
    }

    private ResponseEntity<Map<String, Object>> misbehave(String operation) throws InterruptedException {
        if (outage) {
            logWriter.write("ERROR", operation + " connection refused: upstream unavailable");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("error", "unavailable"));
        }
        double r = random.nextDouble();
        if (r < 0.08) {
            logWriter.write("ERROR", operation + " timeout waiting for core-ledger");
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", "internal"));
        }
        if (r < 0.20) {
            Thread.sleep(1500);
            logWriter.write("WARN", operation + " slow response, 1500 ms");
            return null;
        }
        logWriter.write("INFO", operation + " served");
        return null;
    }
}
