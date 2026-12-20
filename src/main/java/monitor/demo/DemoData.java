package monitor.demo;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "monitor.demo.enabled", havingValue = "true", matchIfMissing = true)
public class DemoData implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    public DemoData(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public static long pauseMs(long ms) throws InterruptedException {
        Thread.sleep(ms);
        return ms;
    }

    @Override
    public void run(ApplicationArguments args) {
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM accounts", Integer.class);
        if (existing != null && existing > 0) {
            return;
        }
        jdbc.update("INSERT INTO accounts (id, owner, balance) VALUES (1001, 'sample-owner-1', 2500.00)");
        jdbc.update("INSERT INTO accounts (id, owner, balance) VALUES (1002, 'sample-owner-2', 130.75)");
        jdbc.update("INSERT INTO accounts (id, owner, balance) VALUES (1003, 'sample-owner-3', 98000.10)");
        jdbc.update("INSERT INTO accounts (id, owner, balance) VALUES (1004, 'sample-owner-4', 0.00)");

        jdbc.update("INSERT INTO transactions (account_id, amount, kind, created_at) "
                + "VALUES (1001, -40.00, 'DEBIT', DATEADD('HOUR', -3, CURRENT_TIMESTAMP))");
        jdbc.update("INSERT INTO transactions (account_id, amount, kind, created_at) "
                + "VALUES (1002, 500.00, 'CREDIT', DATEADD('HOUR', -1, CURRENT_TIMESTAMP))");

        jdbc.update("INSERT INTO transfers (from_account, to_account, amount, status, created_at) "
                + "VALUES (1001, 1002, 75.00, 'SETTLED', DATEADD('HOUR', -2, CURRENT_TIMESTAMP))");
        jdbc.update("INSERT INTO transfers (from_account, to_account, amount, status, created_at) "
                + "VALUES (1003, 1001, 20.00, 'PENDING', DATEADD('MINUTE', -5, CURRENT_TIMESTAMP))");
        jdbc.update("INSERT INTO transfers (from_account, to_account, amount, status, created_at) "
                + "VALUES (1003, 1004, 310.00, 'PENDING', DATEADD('MINUTE', -95, CURRENT_TIMESTAMP))");
    }
}
