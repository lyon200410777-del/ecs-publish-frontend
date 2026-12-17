package dev.showcase.service;

import dev.showcase.dto.LoginInput;
import dev.showcase.dto.PasswordInput;
import dev.showcase.entity.AdminSession;
import dev.showcase.mapper.AdminMapper;
import dev.showcase.security.AdminInterceptor;
import dev.showcase.security.Digests;
import dev.showcase.security.RateLimiter;
import dev.showcase.security.SessionStore;
import dev.showcase.vo.AdminViews.Session;
import dev.showcase.vo.AdminViews.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private static final Duration TTL = Duration.ofHours(12);
    private final SecureRandom random = new SecureRandom();
    private final AdminMapper admins;
    private final SessionStore sessions;
    private final RateLimiter limiter;
    private final BCryptPasswordEncoder encoder;
    private final String dummyHash;
    private final AuditService audit;
    private final HttpServletRequest request;
    private final HttpServletResponse response;

    @Value("${app.origin}") private String origin;
    @Value("${app.require-https-origin}") private boolean requireHttpsOrigin;

    public AuthService(AdminMapper admins, SessionStore sessions, RateLimiter limiter,
                       BCryptPasswordEncoder encoder, AuditService audit,
                       HttpServletRequest request, HttpServletResponse response) {
        this.admins = admins;
        this.sessions = sessions;
        this.limiter = limiter;
        this.encoder = encoder;
        this.dummyHash = encoder.encode("unused-login-placeholder");
        this.audit = audit;
        this.request = request;
        this.response = response;
    }

    @Transactional
    public User login(LoginInput input) {
        var user = admins.findUser(input.username());
        // 未知用户也做一次 BCrypt 校验，降低通过耗时枚举用户名的风险。
        String hash = user == null ? dummyHash : user.passwordHash();
        boolean validPassword = matches(input.password(), hash);
        if (user == null || !validPassword) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid credentials");
        }
        String ip = request.getRemoteAddr();
        limiter.reset(ip);
        String agent = request.getHeader("User-Agent");
        if (agent == null) agent = "";
        if (agent.length() > 512) agent = agent.substring(0, 512);
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = HexFormat.of().formatHex(bytes);
        // 只有浏览器持有原令牌，数据库泄露的 SHA-256 摘要不能直接重放。
        sessions.purgeExpired();
        sessions.create(user.id(), Digests.hex(token), ip, agent, Instant.now().plus(TTL));
        admins.log(user.id(), "login", "user", Long.toString(user.id()), "管理员登录", ip);
        cookie(token, TTL);
        return new User(user.id(), user.username());
    }

    @Transactional
    public void logout(AdminSession actor) {
        sessions.revoke(actor.userId(), actor.id());
        audit.record("logout", "session", actor.id(), "退出登录");
        cookie("", Duration.ZERO);
    }

    @Transactional
    public void password(AdminSession actor, PasswordInput input) {
        var user = admins.lockUser(actor.userId());
        if (!matches(input.currentPassword(), user.passwordHash())) {
            throw ApiException.badRequest("Current password is incorrect");
        }
        if (input.newPassword().getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.badRequest("Password exceeds 72 UTF-8 bytes");
        }
        admins.changePassword(actor.userId(), encoder.encode(input.newPassword()));
        sessions.revokeAll(actor.userId());
        audit.record("password.change", "user", actor.userId(), "修改密码并注销全部会话");
        cookie("", Duration.ZERO);
    }

    public List<Session> sessions(AdminSession actor) {
        return sessions.list(actor.userId(), actor.id());
    }

    @Transactional
    public void revoke(AdminSession actor, long id) {
        ApiException.requireChange(sessions.revoke(actor.userId(), id));
        audit.record("session.revoke", "session", id, "注销会话");
        if (actor.id() == id) cookie("", Duration.ZERO);
    }

    private boolean matches(String raw, String hash) {
        return raw.getBytes(StandardCharsets.UTF_8).length <= 72 && encoder.matches(raw, hash);
    }

    private void cookie(String token, Duration duration) {
        boolean httpsOrigin = origin.toLowerCase(Locale.ROOT).startsWith("https://");
        boolean secure = requireHttpsOrigin || request.isSecure() || httpsOrigin;
        var cookie = ResponseCookie.from(AdminInterceptor.COOKIE, token)
                .path("/api/v1/admin").maxAge(duration).httpOnly(true).secure(secure).sameSite("Strict").build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
