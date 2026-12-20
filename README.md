# service-health-monitor

A small Spring Boot app that watches a few HTTP services, a few SQL queries and a log file, opens incidents when something looks wrong, and writes a daily report. It is a learning project and it is not meant to replace real monitoring.

## Why I started

I work on integrations for banking channels, and I kept wondering how you would know that a service, or the server behind it, is unhealthy before users start complaining. I did not have a good answer, so I started with the simplest thing I could think of: tail a log file and count the ERROR lines per minute.

That raised the next question, which was what happens when the log goes quiet. A quiet log can mean everything is fine, or it can mean the server is down. So I added a "stale" check. After that it was natural to add a plain HTTP check, then some SQL queries that look like the things a banking app depends on (a balance lookup, a count of transfers stuck in pending), and then a place to keep the results. It kept growing from there, one question at a time.

## What it does

- Service checks: a list of HTTP endpoints in `application.yml`, checked on a schedule. Each check records the status code, the latency and a simple assertion on the JSON body (a field exists, or equals a value). A service is marked DOWN after N failures in a row and UP again on the first success.
- Query checks: a list of SQL queries run against the datasource. Each run records its duration. A run is SLOW above a threshold and FAILED on an error. A demo H2 database with `accounts`, `transactions` and `transfers` is created and seeded at startup.
- Log watch: tails one or more files, counts ERROR and WARN lines per minute and counts matches for configurable patterns such as `timeout` or `connection refused`. If a file has not been written to for a configured time, or does not exist, it raises `LOG_STALE`.
- Incidents: opened and closed from the checks above, stored in H2. Every incident goes to a console notifier. There is also a generic webhook notifier that posts JSON to a URL from config; it is off by default.
- Reports: `GET /api/report?from=&to=` returns JSON, `GET /report.html` shows the same data as a plain page, and a daily job writes `./reports/report-YYYY-MM-DD.html`.
- Demo mode: a fake "bank" inside the app (`/mock/balance`, `/mock/transfer-status`) that randomly slows down or fails, and a writer that appends to `./logs/mock-server.log`.

## Running the demo

Needs Java 17 and Maven. Nothing else.

```
mvn spring-boot:run
```

Then, from another terminal:

```
curl localhost:8080/api/report
open http://localhost:8080/report.html

curl -X POST 'localhost:8080/mock/outage?on=true'
curl -X POST 'localhost:8080/mock/outage?on=false'

curl -X POST localhost:8080/mock/log/pause
curl -X POST localhost:8080/mock/log/resume

curl localhost:8080/api/logs
curl -X POST localhost:8080/api/report/write
```

What to expect:

- After the outage switch is on, `balance-api` and `transfer-status-api` go DOWN after three failed checks (about 30 seconds) and a console line says so. Switching it off closes the incident on the next good check.
- After the log is paused for 30 seconds, `mock-server` raises `LOG_STALE`. Resuming closes it.
- `statement-scan` is SLOW now and then and `ledger-consistency` fails about one run in ten, on purpose.

`from` and `to` accept either a full instant (`2026-12-20T08:00:00Z`) or a plain date (`2026-12-20`). Without them the report covers the last 24 hours.

To point it at something real, edit `monitor.services`, `monitor.queries` and `monitor.logs` in `src/main/resources/application.yml`. The datasource is the in-memory H2 by default, so incidents and results are lost on restart. To use the webhook, set `monitor.webhook.enabled: true` and `monitor.webhook.url`.

## Sample report

Trimmed output of `/api/report` after a few minutes of the demo:

```
Period: 2026-12-20T10:00:00Z to 2026-12-20T10:20:00Z

Services
  balance-api           checks 118  uptime 96.61%  p50 6 ms   p95 1512 ms
  transfer-status-api   checks 118  uptime 98.31%  p50 4 ms   p95 1507 ms

Queries
  balance-inquiry       runs 118  slow 0   failed 0   avg 3 ms    p95 6 ms
  statement-scan        runs 118  slow 41  failed 0   avg 201 ms  p95 388 ms
  ledger-consistency    runs 118  slow 0   failed 12  avg 1 ms    p95 3 ms
  stuck-transfers       runs 118  slow 0   failed 0   avg 2 ms    p95 4 ms

Incidents
  balance-api    SERVICE_DOWN  opened 10:07:41  closed 10:08:21  duration 0m 40s
  mock-server    LOG_STALE     opened 10:12:03  closed 10:12:55  duration 0m 52s
```

The numbers above are illustrative of the shape of the output, not a measurement.

## What I learned

- "Is it up" and "is it healthy" are different questions. A service can answer 200 with a body that is missing the field the caller needs, so the assertion on the response matters as much as the status code.
- One failed check means very little. Requiring a few failures in a row before declaring DOWN removed most of the noise, at the cost of noticing a real outage a bit later.
- A silent log is a signal in its own right. Checking the file's last write time catches a case that counting ERROR lines never will.
- Tailing a file has more edge cases than I expected: a half-written last line, a file that gets truncated or rotated, and a file that does not exist yet.
- Percentiles tell a different story than averages. The slow tail is where the problems were.
- Making the clock injectable is what made the time-based parts (stale logs, incident durations) testable without waiting.

## What I would do next

- Persist to a file or a real database so history survives a restart.
- Handle log rotation properly instead of only detecting truncation.
- Add rules such as "error rate above X per minute for Y minutes" instead of only looking at staleness.
- Retry and de-duplicate webhook delivery, and add a second notifier.
- Check dependencies of a service, not just the service, so an incident can say which downstream is the likely cause.
- Parse structured logs rather than matching words in text lines.

## Tests

```
mvn test
```

They cover the DOWN and UP transitions, slow and failed query flagging, stale and missing log detection with temporary files and a controllable clock, and the report maths (uptime percentage, percentiles, incident durations).
