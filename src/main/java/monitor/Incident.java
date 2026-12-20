package monitor;

import java.time.Instant;

public record Incident(long id, String name, String type, Instant openedAt, Instant closedAt, String detail) {}
