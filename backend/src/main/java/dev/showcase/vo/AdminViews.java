package dev.showcase.vo;

import java.time.Instant;

public final class AdminViews {
    private AdminViews() {}

    public record User(long id, String username) {}

    public record Session(long id, String ip, String userAgent, Instant expiresAt, Instant createdAt,
                          boolean current) {}

    public record AuditLog(long id, Long userId, String action, String targetType, String targetKey,
                           String summary, String ip, Instant createdAt) {}

    public record Upload(String url) {}
}
