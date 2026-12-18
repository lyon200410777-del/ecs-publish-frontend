package dev.showcase;

import dev.showcase.mapper.SiteMapper;
import dev.showcase.service.ApiException;
import dev.showcase.service.ContentSeedRunner;
import dev.showcase.service.SiteService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.MediaType;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class BackendTests extends ApiTest {
    @Test
    void healthAndBuildAreUnwrapped() throws Exception {
        mvc.perform(get("/healthz")).andExpect(status().isOk()).andExpect(content().string("ok\n"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_PLAIN))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().exists("Referrer-Policy"))
                .andExpect(header().string("Permissions-Policy",
                        "camera=(), microphone=(), geolocation=(), payment=(), usb=()"))
                .andExpect(header().doesNotExist("Strict-Transport-Security"))
                .andExpect(header().string("Content-Security-Policy", containsString("img-src 'self' data:")));
        var result = mvc.perform(get("/build-info.json")).andExpect(status().isOk()).andReturn();
        var info = json.readTree(result.getResponse().getContentAsByteArray());
        assertThat(info.size()).isEqualTo(5);
        assertThat(info.has("repository") && info.has("commit") && info.has("buildTime")).isTrue();
        assertThat(info.path("runtime").asText()).startsWith("Java ");
        String version = new ClassPathResource("VERSION").getContentAsString(StandardCharsets.UTF_8).trim();
        assertThat(info.path("version").asText()).isEqualTo(version);
        assertThat(ok(get(API + "/overview")).get("build")).isEqualTo(info);
    }

    @Test
    void readinessStillCachesMetricsAndOverviewOmitsThem(@Autowired SiteService site) throws Exception {
        assertThat(site.runtime()).isSameAs(site.runtime());
        assertThat(ok(get(API + "/readyz")).path("ok").asBoolean()).isTrue();
        assertThat(ok(get(API + "/overview")).has("runtime")).isFalse();
    }

    @Test
    void runtimeRetriesFailedProbesAndCanDisableCaching() {
        var mapper = mock(SiteMapper.class);
        when(mapper.ping()).thenThrow(new DataAccessResourceFailureException("offline")).thenReturn(0, 1);
        var site = new SiteService(mapper, null, null, null, null, null, 5000);
        assertThatThrownBy(site::runtime).isInstanceOf(DataAccessResourceFailureException.class);
        assertThatThrownBy(site::runtime).isInstanceOf(ApiException.class);
        assertThat(site.runtime()).isSameAs(site.runtime());
        verify(mapper, times(3)).ping();

        var uncached = new SiteService(mapper, null, null, null, null, null, 0);
        assertThat(uncached.runtime()).isNotSameAs(uncached.runtime());
        verify(mapper, times(5)).ping();
    }

    @Test
    void overviewAndReadinessIncludeLiveMetricsAndCards() throws Exception {
        var runtime = ok(get(API + "/readyz"));
        assertThat(runtime.path("ok").asBoolean()).isTrue();
        assertThat(runtime.path("latencyMs").asDouble()).isPositive();
        assertThat(runtime.path("memUsedMb").asDouble()).isPositive();
        assertThat(runtime.path("memLimitMb").asLong()).isPositive();
        assertThat(runtime.path("uptimeSec").asLong(-1)).isNotNegative();
        var overview = ok(get(API + "/overview"));
        assertThat(overview.path("posts")).hasSize(4);
        assertThat(overview.path("scripts")).hasSize(2);
        assertThat(overview.path("repos")).hasSize(3);
        assertThat(overview.path("releases").get(0).path("status").asText()).isEqualTo("live");
        assertThat(overview.toString()).doesNotContain("contentMd", "\"content\"", "passwordHash", "tokenHash");
        assertThat(overview.at("/posts/0/displayWeight").asInt()).isEqualTo(98);
        assertThat(overview.at("/scripts/0/lineCount").asInt()).isPositive();
        assertThat(overview.at("/repos/0/publicUrl").asText())
                .isEqualTo("https://github.com/lyon200410777-del/ecs-publish-frontend");
        assertThat(overview.at("/repos/2/publicUrl").asText()).isEmpty();
    }

    @Test
    void seedConvertsMarkdownAndPreservesEditsPerTable(@Autowired ContentSeedRunner runner,
                                                       @Autowired SiteMapper site) throws Exception {
        var post = ok(get(API + "/posts/ecs-2c2g-cicd-architecture"));
        assertThat(post.get("contentMd").asText()).startsWith("写文章本来直接在后台就能发")
                .contains("release-v<版本号>", "GitHub Actions", "MySQL 8.0", "/build-info.json",
                        "/api/v1/readyz", "绝不自动回退数据库")
                .doesNotContain("SQLite WAL", "release-v2.0.", "从 2.0.2 开始").doesNotEndWith("\n");
        assertThat(post.get("excerpt").asText()).contains("GitHub", "ACR").doesNotContain("SQLite");
        var storage = ok(get(API + "/posts/mysql-backup-and-uploads"));
        assertThat(storage.path("title").asText()).contains("配图", "几份").doesNotContain("SQLite");
        assertThat(storage.path("contentMd").asText()).contains("mysqldump", "上传目录", "MySQL 8.0");
        api(get(API + "/posts/go-sqlite-wal-2c2g"), 404);
        assertThat(ok(get(API + "/posts/ssh-pam-async-notify")).path("contentMd").asText())
                .contains("--no-block", "RuntimeMaxSec=45s", "msmtp").doesNotContain("恒返回");
        assertThat(ok(get(API + "/posts/ubuntu-minimal-ecs-check")).path("contentMd").asText())
                .contains("openssl", "certbot.timer", "--no-mail", "inode").doesNotContain("所有外部采集命令");
        assertThat(post.get("publishedAt").asText()).isEqualTo("2026-12-16T00:00:00Z");
        db.update("UPDATE posts SET content_md = 'edited'");
        db.update("DELETE FROM posts WHERE slug = 'ssh-pam-async-notify'");
        db.update("UPDATE repos SET description = 'edited'");
        db.update("UPDATE admin_users SET username = 'renamed'");
        db.update("DELETE FROM scripts");
        runner.run(null);
        runner.run(null);
        var stats = site.stats();
        assertThat(stats.posts()).isEqualTo(3);
        assertThat(stats.scripts()).isEqualTo(2);
        assertThat(stats.releases()).isOne();
        assertThat(db.queryForObject("SELECT username FROM admin_users", String.class)).isEqualTo("renamed");
        assertThat(ok(get(API + "/repos")).at("/0/description").asText()).isEqualTo("edited");
        assertThat(ok(get(API + "/posts/ecs-2c2g-cicd-architecture")).get("contentMd").asText()).isEqualTo("edited");
    }

    @Test
    void flywayMigrationV4ExecutesOnTopOfV1ToV3() {
        assertThat(db.queryForObject(
                "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '4' AND success = TRUE", Integer.class))
                .isOne();
    }

    @ParameterizedTest
    @ValueSource(strings = {"/admin", "/admin/posts/1", "/posts/my-article", "/nested/page"})
    void fallbackForSpaPages(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isOk()).andExpect(content().string(containsString("SPA test")))
                .andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_HTML));
    }

    @Test
    void browserNavigatingToUnknownApiAlsoGetsJson() throws Exception {
        api(get(API + "/nonexistent").accept(MediaType.TEXT_HTML), 404);
    }

    @Test
    void staticAssetsAndMistypedEndpointsNeverReturnSpa() throws Exception {
        mvc.perform(get("/assets/test.js")).andExpect(status().isOk())
                .andExpect(content().string(containsString("window.app")));
        for (String uri : new String[]{"/api", "/api/test", "/api/v1/wrong", "/api/v1/admin/unknown",
                "/assets/missing", "/missing.js", "/uploads/missing.png"}) {
            api(get(uri), 404);
        }
        api(post("/api/v1/no-route"), 404);
        api(get(API + "/releases?limit=0"), 400);
        api(get(API + "/releases?limit=101"), 400);
        api(get(API + "/releases?limit=invalid"), 400);
    }
}
