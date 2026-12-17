package dev.showcase;

import dev.showcase.security.Digests;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class ContentTests extends ApiTest {
    private static final String POST = """
            {"slug":"new-post","title":"New","excerpt":"Summary","displayWeight":99,
             "contentMd":"## Heading","status":"DRAFT","includeTopology":true,"scriptSlug":"ops-ecs-check"}
            """;
    private static final String SCRIPT = """
            {"slug":"new-script","displayWeight":60,"content":"echo test\\nexit 0\\n","enabled":false}
            """;
    private static final String REPO = """
            {"name":"new-repo","displayWeight":75,"visibility":"private","publicUrl":"","enabled":false}
            """;

    @Test
    void draftPublishEditAndDeletePost() throws Exception {
        var cookie = login();
        var created = ok(body(post(ADMIN + "/posts").cookie(cookie), POST));
        String url = ADMIN + "/posts/" + created.get("id").asLong();
        assertThat(created.get("publishedAt").isNull()).isTrue();
        api(get(API + "/posts/new-post"), 404);
        assertThat(ok(get(API + "/posts")).toString()).doesNotContain("new-post", "contentMd");
        assertThat(ok(get(ADMIN + "/posts?status=DRAFT").cookie(cookie)).toString())
                .contains("new-post").doesNotContain("contentMd");
        var draft = ok(get(url).cookie(cookie));
        assertThat(draft.get("viewCount").asInt()).isZero();
        assertThat(draft.get("contentMd").asText()).isEqualTo("## Heading");
        var published = ok(body(put(url).cookie(cookie), POST.replace("DRAFT", "PUBLISHED")));
        assertThat(published.get("publishedAt").isNull()).isFalse();
        assertThat(ok(get(API + "/posts/new-post")).get("viewCount").asInt()).isOne();
        assertThat(ok(get(API + "/posts/new-post")).get("viewCount").asInt()).isEqualTo(2);
        var edited = ok(body(put(url).cookie(cookie), POST.replace("Heading", "Revised")));
        assertThat(edited.get("contentMd").asText()).isEqualTo("## Revised");
        assertThat(edited.get("viewCount").asInt()).isEqualTo(2);
        ok(delete(url).cookie(cookie).header("Origin", ORIGIN));
        api(get(url).cookie(cookie), 404);
        assertThat(audit(cookie)).contains("post.create", "post.update", "post.delete").doesNotContain("Revised");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentViewsDoNotLoseIncrements() throws Exception {
        String slug = "go-sqlite-wal-2c2g";
        long before = db.queryForObject("SELECT view_count FROM posts WHERE slug = ?", Long.class, slug);
        var results = new HashSet<Long>();
        try (var pool = Executors.newFixedThreadPool(6)) {
            var requests = new ArrayList<Future<Long>>();
            for (int i = 0; i < 24; i++) {
                requests.add(pool.submit(() -> ok(get(API + "/posts/" + slug)).get("viewCount").asLong()));
            }
            for (var result : requests) results.add(result.get());
        }
        assertThat(results).hasSize(24).contains(before + 1, before + 24);
        assertThat(db.queryForObject("SELECT view_count FROM posts WHERE slug = ?", Long.class, slug))
                .isEqualTo(before + 24);
    }

    @Test
    void publicScriptDetailOnlyServesEnabledScripts() throws Exception {
        String url = API + "/scripts/new-script";
        api(get(url), 404);
        Cookie cookie = login();
        var created = ok(body(post(ADMIN + "/scripts").cookie(cookie), SCRIPT));
        api(get(url), 404);

        String adminUrl = ADMIN + "/scripts/" + created.get("id").asLong();
        ok(body(put(adminUrl).cookie(cookie), SCRIPT.replace("false", "true")));
        var detail = ok(get(url));
        assertThat(detail.get("slug").asText()).isEqualTo("new-script");
        assertThat(detail.get("content").asText()).isEqualTo("echo test\nexit 0\n");
        assertThat(ok(get(API + "/scripts")).toString()).contains("new-script").doesNotContain("\"content\"");
    }

    @Test
    void scriptBodyStaysOutOfCardsAndMetadataIsDerived() throws Exception {
        Cookie cookie = login();
        var created = ok(body(post(ADMIN + "/scripts").cookie(cookie), SCRIPT));
        String url = ADMIN + "/scripts/" + created.get("id").asLong();
        assertThat(created.get("lineCount").asInt()).isEqualTo(2);
        assertThat(created.get("sha256").asText()).isEqualTo(Digests.hex("echo test\nexit 0\n"));
        assertThat(ok(get(API + "/scripts")).toString()).doesNotContain("new-script", "\"content\"");
        assertThat(ok(get(ADMIN + "/scripts").cookie(cookie)).toString()).contains("new-script")
                .doesNotContain("\"content\"");
        ok(body(put(url).cookie(cookie), SCRIPT.replace("false", "true").replace("test", "edited")));
        assertThat(ok(get(url).cookie(cookie)).get("content").asText()).contains("edited");
        assertThat(ok(get(API + "/scripts")).toString()).contains("new-script");
        ok(delete(url).cookie(cookie).header("Origin", ORIGIN));
        api(get(url).cookie(cookie), 404);
        assertThat(audit(cookie)).contains("script.create", "script.update", "script.delete");
    }

    @Test
    void reposEnforcePrivateUrlInBothServiceAndDatabase() throws Exception {
        Cookie cookie = login();
        String linked = REPO.replace("\"publicUrl\":\"\"", "\"publicUrl\":\"https://example.org/project\"");
        api(body(post(ADMIN + "/repos").cookie(cookie), linked), 400);
        api(body(post(ADMIN + "/repos").cookie(cookie), linked.replace("private", "public")
                .replace("https://example.org/project", "javascript:alert(1)")), 400);
        var created = ok(body(post(ADMIN + "/repos").cookie(cookie), REPO));
        String url = ADMIN + "/repos/" + created.get("id").asLong();
        assertThat(ok(get(API + "/repos")).toString()).doesNotContain("new-repo");
        assertThat(ok(get(ADMIN + "/repos").cookie(cookie)).toString()).contains("new-repo");
        assertThatThrownBy(() -> db.update("UPDATE repos SET public_url = 'https://example.org' WHERE name = 'new-repo'"))
                .isInstanceOf(DataIntegrityViolationException.class);
        ok(body(put(url).cookie(cookie), linked.replace("private", "public").replace("false", "true")));
        assertThat(ok(get(url).cookie(cookie)).get("publicUrl").asText()).isEqualTo("https://example.org/project");
        assertThat(ok(get(API + "/repos")).toString()).contains("https://example.org/project");
        ok(delete(url).cookie(cookie).header("Origin", ORIGIN));
        api(get(url).cookie(cookie), 404);
        assertThat(audit(cookie)).contains("repo.create", "repo.update", "repo.delete");
    }

    @Test
    void rejectsSensitiveContentInvalidWeightsDuplicatesAndMalformedJson() throws Exception {
        Cookie cookie = login();
        String secret = "ghp_synthetic";
        var rejected = api(body(post(ADMIN + "/posts").cookie(cookie), POST.replace("Heading", secret)), 400);
        assertThat(rejected.toString()).doesNotContain(secret);
        api(body(post(ADMIN + "/scripts").cookie(cookie), SCRIPT.replace("echo", secret)), 400);
        api(body(post(ADMIN + "/repos").cookie(cookie), REPO.replace("new-repo", secret)), 400);
        api(body(post(ADMIN + "/posts").cookie(cookie), POST.replace("99", "101")), 400);
        api(body(post(ADMIN + "/posts").cookie(cookie), "{"), 400);
        ok(body(post(ADMIN + "/posts").cookie(cookie), POST));
        var conflict = api(body(post(ADMIN + "/posts").cookie(cookie), POST), 409);
        assertThat(conflict.toString()).doesNotContain("SQL", "INSERT", "new-post");
        assertThat(audit(cookie)).doesNotContain(secret);
    }

    private String audit(Cookie cookie) throws Exception {
        return ok(get(ADMIN + "/audit-logs").cookie(cookie)).toString();
    }
}
