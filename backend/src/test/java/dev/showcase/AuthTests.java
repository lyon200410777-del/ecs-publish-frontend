package dev.showcase;

import dev.showcase.security.AdminInterceptor;
import dev.showcase.security.Digests;
import dev.showcase.security.InMemoryRateLimiter;
import dev.showcase.security.SessionStore;
import dev.showcase.service.ContentSeedRunner;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.config.AutowireCapableBeanFactory;
import org.springframework.boot.autoconfigure.web.ServerProperties;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class AuthTests extends ApiTest {
    @MockitoSpyBean BCryptPasswordEncoder encoder;

    @Test
    void onlyLoopbackAndDockerGatewayAreTrustedByDefault(@Autowired ServerProperties server) {
        assertThat(server.getForwardHeadersStrategy()).isEqualTo(ServerProperties.ForwardHeadersStrategy.NATIVE);
        var remote = server.getTomcat().getRemoteip();
        assertThat(remote.getRemoteIpHeader()).isEqualToIgnoringCase("X-Forwarded-For");
        assertThat(remote.getProtocolHeader()).isEqualToIgnoringCase("X-Forwarded-Proto");
        String proxies = remote.getInternalProxies();
        assertThat("127.0.0.1").matches(proxies);
        assertThat("::1").matches(proxies);
        assertThat("0:0:0:0:0:0:0:1").matches(proxies);
        assertThat("172.17.0.1").matches(proxies);
        assertThat("172.17.0.2").doesNotMatch(proxies);
        assertThat("192.168.1.1").doesNotMatch(proxies);
    }

    @Test
    void loginWindowsAreBoundedAndResetIndependently() {
        var limiter = new InMemoryRateLimiter();
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.tryAcquire("oldest")).isTrue();
            assertThat(limiter.tryAcquire("second")).isTrue();
        }
        for (int i = 2; i < 10_000; i++) assertThat(limiter.tryAcquire("ip-" + i)).isTrue();
        assertThat(limiter.tryAcquire("oldest")).isFalse();
        assertThat(limiter.tryAcquire("new")).isTrue();
        assertThat(limiter.tryAcquire("second")).isFalse();
        assertThat(limiter.tryAcquire("oldest")).isTrue();
        for (int i = 1; i < 5; i++) assertThat(limiter.tryAcquire("new")).isTrue();
        assertThat(limiter.tryAcquire("new")).isFalse();
        limiter.reset("new");
        assertThat(limiter.tryAcquire("new")).isTrue();
    }

    @Test
    void productionRequiresAnAbsoluteHttpsOrigin(@Autowired SessionStore sessions) {
        var limiter = new InMemoryRateLimiter();
        for (String invalid : new String[]{"", "http://example.org", "https://example.org/", "https:///path",
                "https://user@example.org", "https://example.org?q=1", "https://example.org#fragment",
                "https://example.org:65536", "https://example.org:", "https://not a host"}) {
            assertThatThrownBy(() -> new AdminInterceptor(sessions, limiter, invalid, true))
                    .isInstanceOf(IllegalStateException.class).hasMessageContaining("APP_ORIGIN");
        }
        assertThatCode(() -> new AdminInterceptor(sessions, limiter, "https://example.org", true))
                .doesNotThrowAnyException();
        assertThatCode(() -> new AdminInterceptor(sessions, limiter, "HTTPS://example.org:8443", true))
                .doesNotThrowAnyException();
    }

    @Test
    void unknownUsernameStillChecksABcryptHash() throws Exception {
        api(body(post(ADMIN + "/login"), LOGIN.replace("admin", "unknown")), 401);
        verify(encoder).matches(eq("test-password"), startsWith("$2a$10$"));
    }

    @Test
    void seedRejectsOutOfRangeBcryptCosts(@Autowired AutowireCapableBeanFactory beans) {
        var runner = beans.createBean(ContentSeedRunner.class);
        String hash = db.queryForObject("SELECT password_hash FROM admin_users", String.class);
        db.update("DELETE FROM admin_users");
        for (String cost : new String[]{"09", "16"}) {
            ReflectionTestUtils.setField(runner, "passwordHash", hash.replace("$10$", "$" + cost + "$"));
            assertThatThrownBy(() -> runner.run(null)).isInstanceOf(IllegalStateException.class);
        }
    }

    @Test
    void requiresSameOriginForEveryWriteIncludingLogin() throws Exception {
        api(get(ADMIN + "/me"), 401);
        api(post(ADMIN + "/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN), 403);
        api(post(ADMIN + "/login").contentType(MediaType.APPLICATION_JSON).content(LOGIN)
                .header("Origin", "http://localhost.attacker.test"), 403);
        Cookie cookie = login();
        api(post(ADMIN + "/logout").cookie(cookie), 403);
        api(get(ADMIN + "/dashboard").cookie(cookie).header("Origin", "https://other.test"), 403);
        api(delete(ADMIN + "/posts/1").cookie(cookie).header("Origin", "null"), 403);
        assertThat(ok(get(ADMIN + "/me").cookie(cookie)).get("username").asText()).isEqualTo("admin");
        api(get(ADMIN + "/me").cookie(new Cookie("admin_session", "forged")), 401);
    }

    @Test
    void storesOnlyDigestAndRevokesByNumericId() throws Exception {
        var response = signedIn();
        assertThat(response.getHeader("Set-Cookie")).contains("HttpOnly", "SameSite=Strict", "Path=/api/v1/admin");
        Cookie first = response.getCookie("admin_session");
        String digest = db.queryForObject("SELECT token_hash FROM admin_sessions", String.class);
        assertThat(digest).isEqualTo(Digests.hex(first.getValue())).isNotEqualTo(first.getValue());
        Cookie second = login();
        var sessions = ok(get(ADMIN + "/sessions").cookie(second));
        assertThat(sessions).hasSize(2);
        assertThat(sessions.toString()).doesNotContain("token", digest, first.getValue(), second.getValue());
        assertThat(sessions.at("/0/current").asBoolean()).isTrue();
        assertThat(sessions.at("/1/current").asBoolean()).isFalse();
        long id = sessions.at("/1/id").asLong();
        ok(delete(ADMIN + "/sessions/" + id).cookie(second).header("Origin", ORIGIN));
        api(get(ADMIN + "/me").cookie(first), 401);
        api(delete(ADMIN + "/sessions/" + id).cookie(second).header("Origin", ORIGIN), 404);
        var log = ok(get(ADMIN + "/audit-logs").cookie(second));
        assertThat(log.toString()).contains("session.revoke", "login").doesNotContain(digest, first.getValue());
        ok(post(ADMIN + "/logout").cookie(second).header("Origin", ORIGIN));
        api(get(ADMIN + "/me").cookie(second), 401);
    }

    @Test
    void expiredSessionIsRejected() throws Exception {
        Cookie cookie = login();
        db.update("UPDATE admin_sessions SET expires_at = '2020-01-01 00:00:00'");
        api(get(ADMIN + "/me").cookie(cookie), 401);
        assertThat(ok(get(ADMIN + "/sessions").cookie(login()))).hasSize(1);
    }

    @Test
    void passwordChangeInvalidatesAllExistingSessions() throws Exception {
        Cookie first = login();
        Cookie second = login();
        String change = """
                {"currentPassword":"test-password","newPassword":"new-password"}
                """;
        api(body(put(ADMIN + "/password").cookie(first), change.replace("new-password", "12345678")), 400);
        api(body(put(ADMIN + "/password").cookie(first), change.replace("test-password", "wrong")), 400);
        ok(body(put(ADMIN + "/password").cookie(first), change));
        api(get(ADMIN + "/me").cookie(first), 401);
        api(get(ADMIN + "/me").cookie(second), 401);
        api(body(post(ADMIN + "/login"), LOGIN), 401);
        ok(body(post(ADMIN + "/login"), LOGIN.replace("test-password", "new-password")));
        String hash = db.queryForObject("SELECT password_hash FROM admin_users", String.class);
        assertThat(hash).startsWith("$2").doesNotContain("new-password");
    }

    @Test
    void loginLimitIsPerAddressAndCannotBeBypassedWithForwardedHeader() throws Exception {
        for (int i = 0; i < 6; i++) {
            var request = body(post(ADMIN + "/login"), LOGIN.replace("test-password", "bad"));
            request.header("X-Forwarded-For", "10.0.0." + i);
            request.with(r -> {
                r.setRemoteAddr("192.0.2.42");
                return r;
            });
            api(request, i < 5 ? 401 : 429);
        }
        login();
    }

    @Test
    void dashboardContainsCountsAndRecentAuditedActivity() throws Exception {
        var dashboard = ok(get(ADMIN + "/dashboard").cookie(login()));
        assertThat(dashboard.at("/stats/publishedPosts").asInt()).isEqualTo(3);
        assertThat(dashboard.at("/runtime/ok").asBoolean()).isTrue();
        assertThat(dashboard.at("/auditLogs/0/action").asText()).isEqualTo("login");
        assertThat(dashboard.toString()).doesNotContain("password", "tokenHash");
    }
}
