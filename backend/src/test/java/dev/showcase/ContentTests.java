package dev.showcase;

import dev.showcase.dto.PostInput;
import dev.showcase.mapper.PostMapper;
import dev.showcase.security.Digests;
import dev.showcase.service.AuditService;
import dev.showcase.service.ContentSeedRunner;
import dev.showcase.service.PostService;
import jakarta.servlet.http.Cookie;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.delegatesTo;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ContentTests extends ApiTest {
    private static final String POST = """
            {"slug":"new-post","title":"New","excerpt":"Summary","displayWeight":99,
             "contentMd":"## Heading","status":"DRAFT","includeTopology":true,"scriptSlug":"01_host_resource"}
            """;
    private static final String SCRIPT = """
            {"slug":"new-script","displayWeight":60,"content":"echo test\\nexit 0\\n","enabled":false}
            """;
    private static final String REPO = """
            {"name":"new-repo","displayWeight":75,"visibility":"private","publicUrl":"","enabled":false}
            """;

    @Test
    void headDoesNotCountAndGetsDoNotWriteImmediately() throws Exception {
        Cookie cookie = login();
        var created = ok(body(post(ADMIN + "/posts").cookie(cookie), POST.replace("DRAFT", "PUBLISHED")));
        String path = API + "/posts/new-post";
        String adminPath = ADMIN + "/posts/" + created.get("id").asLong();
        mvc.perform(head(path)).andExpect(status().isOk());
        assertThat(ok(get(adminPath).cookie(cookie)).get("viewCount").asLong()).isZero();
        assertThat(ok(get(path)).get("viewCount").asLong()).isOne();
        assertThat(ok(get(path)).get("viewCount").asLong()).isEqualTo(2);
        assertThat(ok(get(adminPath).cookie(cookie)).get("viewCount").asLong()).isEqualTo(2);
        assertThat(ok(get(API + "/posts")).at("/0/viewCount").asLong()).isEqualTo(2);
        assertThat(storedViews("new-post")).isZero();
        posts.flushViews();
        posts.flushViews();
        assertThat(storedViews("new-post")).isEqualTo(2);
        assertThat(ok(get(adminPath).cookie(cookie)).get("viewCount").asLong()).isEqualTo(2);
    }

    @Test
    void shutdownRetriesFailedFlushWithNewViews(@Autowired PostMapper mapper) {
        String slug = "ecs-2c2g-cicd-architecture";
        long before = storedViews(slug);
        var failing = mock(PostMapper.class, delegatesTo(mapper));
        doThrow(new DataAccessResourceFailureException("offline")).when(failing).addViews(slug, 1);
        try (var context = new AnnotationConfigApplicationContext()) {
            context.registerBean(PostService.class, () -> new PostService(failing, null, null));
            context.refresh();
            var service = context.getBean(PostService.class);
            service.visit(slug, true);
            service.flushViews();
            assertThat(storedViews(slug)).isEqualTo(before);
            assertThat(service.visit(slug, true).viewCount()).isEqualTo(before + 2);
        }
        // 容器关闭应重试失败批次，并带上失败后新增的浏览量。
        assertThat(storedViews(slug)).isEqualTo(before + 2);
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void conflictingRenameRollsBackViewsWithoutDroppingTheBuffer(@Autowired PostMapper mapper,
                                                                @Autowired TransactionTemplate tx) throws Exception {
        var service = new PostService(mapper, null, tx);
        String slug = "mysql-backup-and-uploads";
        long before = storedViews(slug);
        var article = service.visit(slug, true);
        String duplicate = POST.replace("new-post", "ecs-2c2g-cicd-architecture");
        PostInput input = json.readValue(duplicate, PostInput.class);
        assertThatThrownBy(() -> service.update(article.id(), input)).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(storedViews(slug)).isEqualTo(before);
        assertThat(service.get(article.id()).viewCount()).isEqualTo(before + 1);
    }

    @Test
    void deleteDiscardsBufferedViewsWithoutWritingTheDeletedRow(@Autowired PostMapper mapper,
                                                                @Autowired TransactionTemplate tx) throws Exception {
        Cookie cookie = login();
        String published = POST.replace("DRAFT", "PUBLISHED");
        var created = ok(body(post(ADMIN + "/posts").cookie(cookie), published));
        var tracked = mock(PostMapper.class, delegatesTo(mapper));
        var service = new PostService(tracked, mock(AuditService.class), tx);
        service.visit("new-post", true);
        service.delete(created.get("id").asLong());
        service.flushViews();
        verify(tracked, never()).addViews(anyString(), anyLong());
    }

    @Test
    void renamePreservesViewsAndReusedSlugsStartAtZero() throws Exception {
        Cookie cookie = login();
        String published = POST.replace("DRAFT", "PUBLISHED");
        var created = ok(body(post(ADMIN + "/posts").cookie(cookie), published));
        String url = ADMIN + "/posts/" + created.get("id").asLong();
        ok(get(API + "/posts/new-post"));
        String renamed = published.replace("new-post", "renamed");
        assertThat(ok(body(put(url).cookie(cookie), renamed)).get("viewCount").asLong()).isOne();
        assertThat(storedViews("renamed")).isOne();
        assertThat(ok(get(API + "/posts/renamed")).get("viewCount").asLong()).isEqualTo(2);
        ok(delete(url).cookie(cookie).header("Origin", ORIGIN));
        ok(body(post(ADMIN + "/posts").cookie(cookie), published));
        ok(body(post(ADMIN + "/posts").cookie(cookie), renamed));
        posts.flushViews();
        assertThat(storedViews("new-post")).isZero();
        assertThat(storedViews("renamed")).isZero();
    }

    private long storedViews(String slug) {
        return db.queryForObject("SELECT view_count FROM posts WHERE slug = ?", Long.class, slug);
    }

    private int todaysSubmissions() throws Exception {
        var activity = ok(get(API + "/overview")).path("postActivity");
        String today = java.time.LocalDate.now(java.time.ZoneId.of("Asia/Shanghai")).toString();
        assertThat(activity.path("through").asText()).isEqualTo(today);
        for (var day : activity.path("days")) {
            if (day.path("activityDate").asText().equals(today)) return day.path("submissions").asInt();
        }
        return 0;
    }

    @Test
    void reseedingPostsPreservesActivity(@Autowired ContentSeedRunner seed) throws Exception {
        String activityQuery = "SELECT activity_date, submissions FROM post_activity ORDER BY activity_date";
        var originalActivity = db.queryForList(activityQuery);
        assertThat(originalActivity).isNotEmpty();
        String postCountQuery = "SELECT COUNT(*) FROM posts";
        int originalPostCount = db.queryForObject(postCountQuery, Integer.class);

        db.update("DELETE FROM posts");
        db.update("DELETE FROM post_activity");
        seed.run(null);
        assertThat(db.queryForList(activityQuery)).isEqualTo(originalActivity);

        db.update("DELETE FROM posts");
        seed.run(null);
        assertThat(db.queryForObject(postCountQuery, Integer.class)).isEqualTo(originalPostCount);
        assertThat(db.queryForList(activityQuery)).isEqualTo(originalActivity);
    }

    @Test
    void countsPublishedRevisionsOnlyOnceAndKeepsHistory() throws Exception {
        var cookie = login();
        int before = todaysSubmissions();
        var draft = ok(body(post(ADMIN + "/posts").cookie(cookie), POST));
        String url = ADMIN + "/posts/" + draft.get("id").asLong();
        ok(body(put(url).cookie(cookie), POST.replace("Heading", "Another draft")));
        assertThat(todaysSubmissions()).isEqualTo(before);
        String live = POST.replace("DRAFT", "PUBLISHED");
        ok(body(put(url).cookie(cookie), live));
        ok(get(API + "/posts/new-post"));
        posts.flushViews();
        ok(body(put(url).cookie(cookie), live));
        assertThat(todaysSubmissions()).isEqualTo(before + 1);
        ok(body(put(url).cookie(cookie), live.replace("Heading", "Second")));
        ok(body(put(url).cookie(cookie), live.replace("Heading", "Third")));
        ok(body(put(url).cookie(cookie), POST));
        assertThat(todaysSubmissions()).isEqualTo(before + 3);
        ok(body(put(url).cookie(cookie), live));
        ok(delete(url).cookie(cookie).header("Origin", ORIGIN));
        assertThat(todaysSubmissions()).isEqualTo(before + 4);
        ok(body(post(ADMIN + "/posts").cookie(cookie), live));
        api(body(post(ADMIN + "/posts").cookie(cookie), live), 409);
        assertThat(todaysSubmissions()).isEqualTo(before + 5);
    }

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
        assertThat(storedViews("new-post")).isEqualTo(2);
        ok(delete(url).cookie(cookie).header("Origin", ORIGIN));
        api(get(url).cookie(cookie), 404);
        assertThat(audit(cookie)).contains("post.create", "post.update", "post.delete").doesNotContain("Revised");
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void concurrentViewsDoNotLoseIncrements() throws Exception {
        String slug = "mysql-backup-and-uploads";
        long before = storedViews(slug);
        var results = new HashSet<Long>();
        try (var pool = Executors.newFixedThreadPool(6)) {
            var requests = new ArrayList<Future<Long>>();
            var flushes = new ArrayList<Future<?>>();
            for (int i = 0; i < 24; i++) {
                requests.add(pool.submit(() -> ok(get(API + "/posts/" + slug)).get("viewCount").asLong()));
                if (i % 4 == 3) flushes.add(pool.submit(posts::flushViews));
            }
            for (var result : requests) results.add(result.get());
            for (var flush : flushes) flush.get();
        }
        assertThat(results).hasSize(24).contains(before + 1, before + 24);
        posts.flushViews();
        assertThat(storedViews(slug)).isEqualTo(before + 24);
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
