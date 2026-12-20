package monitor;

public record CheckResult(boolean ok, int status, long latencyMs, String detail) {}
