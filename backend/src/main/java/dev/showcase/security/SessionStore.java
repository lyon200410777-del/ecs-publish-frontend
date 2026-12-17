package dev.showcase.security;

import dev.showcase.entity.AdminSession;
import dev.showcase.vo.AdminViews.Session;
import java.time.Instant;
import java.util.List;

// 业务层只使用会话接口，后续更换存储时无需改动登录流程。
public interface SessionStore {
    void create(long userId, String tokenHash, String ip, String userAgent, Instant expiresAt);
    AdminSession find(String tokenHash);
    List<Session> list(long userId, long currentId);
    int revoke(long userId, long id);
    void revokeAll(long userId);
    void purgeExpired();
}
