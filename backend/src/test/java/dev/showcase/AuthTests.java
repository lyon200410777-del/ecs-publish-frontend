package dev.showcase;

import dev.showcase.security.Digests;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class AuthTests extends ApiTest {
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
                {"currentPassword":"test-password","newPassword":"next-password"}
                """;
        api(body(put(ADMIN + "/password").cookie(first), change.replace("test-password", "wrong")), 400);
        ok(body(put(ADMIN + "/password").cookie(first), change));
        api(get(ADMIN + "/me").cookie(first), 401);
        api(get(ADMIN + "/me").cookie(second), 401);
        api(body(post(ADMIN + "/login"), LOGIN), 401);
        ok(body(post(ADMIN + "/login"), LOGIN.replace("test-password", "next-password")));
        String hash = db.queryForObject("SELECT password_hash FROM admin_users", String.class);
        assertThat(hash).startsWith("$2").doesNotContain("next-password");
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
        assertThat(dashboard.at("/stats/publishedPosts").asInt()).isEqualTo(4);
        assertThat(dashboard.at("/runtime/ok").asBoolean()).isTrue();
        assertThat(dashboard.at("/auditLogs/0/action").asText()).isEqualTo("login");
        assertThat(dashboard.toString()).doesNotContain("password", "tokenHash");
    }
}
