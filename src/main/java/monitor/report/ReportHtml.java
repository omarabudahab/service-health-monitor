package monitor.report;

import java.time.Duration;

public final class ReportHtml {

    private ReportHtml() {}

    public static String render(Report report) {
        StringBuilder html = new StringBuilder();
        html.append("<!DOCTYPE html><html><head><meta charset=\"utf-8\"><title>Health report</title>")
                .append("<style>body{font-family:sans-serif;max-width:900px;margin:2em auto;padding:0 1em;color:#222}")
                .append("table{border-collapse:collapse;width:100%;margin-bottom:2em}")
                .append("th,td{border:1px solid #ccc;padding:6px 10px;text-align:left}")
                .append("th{background:#f2f2f2}</style></head><body>");
        html.append("<h1>Health report</h1><p>").append(report.from()).append(" to ").append(report.to()).append("</p>");

        html.append("<h2>Services</h2><table><tr><th>Service</th><th>Checks</th><th>Uptime %</th><th>p50 ms</th><th>p95 ms</th></tr>");
        for (Report.ServiceSummary s : report.services()) {
            row(html, s.name(), s.checks(), s.uptimePercent(), s.p50Ms(), s.p95Ms());
        }
        html.append("</table>");

        html.append("<h2>Queries</h2><table><tr><th>Query</th><th>Runs</th><th>Slow</th><th>Failed</th><th>Avg ms</th><th>p95 ms</th></tr>");
        for (Report.QuerySummary q : report.queries()) {
            row(html, q.name(), q.runs(), q.slow(), q.failed(), q.avgMs(), q.p95Ms());
        }
        html.append("</table>");

        html.append("<h2>Incidents</h2>");
        if (report.incidents().isEmpty()) {
            html.append("<p>None in this period.</p>");
        } else {
            html.append("<table><tr><th>Name</th><th>Type</th><th>Opened</th><th>Closed</th><th>Duration</th><th>Detail</th></tr>");
            for (Report.IncidentSummary i : report.incidents()) {
                row(html, i.name(), i.type(), i.openedAt(), i.stillOpen() ? "still open" : i.closedAt(),
                        format(i.durationSeconds()), i.detail());
            }
            html.append("</table>");
        }
        return html.append("</body></html>").toString();
    }

    private static void row(StringBuilder html, Object... cells) {
        html.append("<tr>");
        for (Object cell : cells) {
            html.append("<td>").append(cell == null ? "-" : escape(String.valueOf(cell))).append("</td>");
        }
        html.append("</tr>");
    }

    private static String format(long seconds) {
        Duration d = Duration.ofSeconds(seconds);
        return d.toMinutes() + "m " + d.toSecondsPart() + "s";
    }

    private static String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }
}
