package dev.showcase.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.node.ObjectNode;
import dev.showcase.dto.*;
import dev.showcase.mapper.AdminMapper;
import dev.showcase.mapper.SiteMapper;
import dev.showcase.vo.SiteViews.BuildInfo;
import jakarta.validation.Validator;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.StringJoiner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class ContentSeedRunner implements ApplicationRunner {
    private final ObjectMapper json;
    private final Validator validator;
    private final PostService posts;
    private final ScriptService scripts;
    private final RepoService repos;
    private final SiteService site;
    private final SiteMapper counts;
    private final AdminMapper admins;
    private final BuildInfo build;

    @Value("${app.admin-username}") private String username;
    @Value("${app.admin-password-hash}") private String passwordHash;

    public ContentSeedRunner(ObjectMapper json, Validator validator, PostService posts, ScriptService scripts,
                             RepoService repos, SiteService site, SiteMapper counts, AdminMapper admins, BuildInfo build) {
        this.json = json.copy().setPropertyNamingStrategy(PropertyNamingStrategies.SNAKE_CASE);
        this.validator = validator;
        this.posts = posts;
        this.scripts = scripts;
        this.repos = repos;
        this.site = site;
        this.counts = counts;
        this.admins = admins;
        this.build = build;
    }

    @Override
    @Transactional(rollbackFor = IOException.class)
    public void run(ApplicationArguments args) throws IOException {
        // 逐表判空后才读种子文件，重启或换镜像不能覆盖管理员的修改。
        var stats = counts.stats();
        if (stats.scripts() == 0) seedScripts();
        if (stats.posts() == 0) seedPosts();
        if (stats.repos() == 0) {
            for (JsonNode row : rows("repos.json")) repos.insert(decode(row, RepoInput.class));
        }
        if (stats.releases() == 0) {
            site.recordRelease(new ReleaseInput(build.version(), "", "live", 0, ""));
        }
        if (admins.countUsers() == 0) seedAdmin();
    }

    private void seedAdmin() {
        if (username.isBlank() && passwordHash.isBlank()) return;
        boolean validHash = passwordHash.matches("[$]2[aby][$]1[0-5][$][./A-Za-z0-9]{53}");
        if (username.isBlank() || username.length() > 64 || !validHash) {
            throw new IllegalStateException("Invalid initial admin configuration");
        }
        admins.insertUser(username, passwordHash);
    }

    private void seedPosts() throws IOException {
        // 只在活动表为空时补记整批种子，避免仅清空文章表后重复累计历史次数。
        boolean recordActivity = !posts.hasActivity();
        for (JsonNode row : rows("posts.json")) {
            ObjectNode post = (ObjectNode) row;
            LocalDate date = LocalDate.parse(post.path("published_at").asText());
            post.put("published_at", date.atStartOfDay().toInstant(ZoneOffset.UTC).toString());
            post.put("status", "PUBLISHED");
            post.put("content_md", markdown(post.path("sections")));
            posts.seed(decode(post, PostInput.class), recordActivity);
        }
    }

    private String markdown(JsonNode sections) {
        StringJoiner blocks = new StringJoiner("\n\n");
        for (JsonNode section : sections) {
            String heading = section.path("heading").asText("").strip();
            String paragraph = section.path("paragraph").asText("").strip();
            if (!heading.isEmpty()) blocks.add("## " + heading);
            if (!paragraph.isEmpty()) blocks.add(paragraph);
            StringJoiner bullets = new StringJoiner("\n");
            for (JsonNode bullet : section.path("bullets")) {
                if (!bullet.asText().isBlank()) bullets.add("- " + bullet.asText().strip());
            }
            if (bullets.length() > 0) blocks.add(bullets.toString());
        }
        return blocks.toString();
    }

    private void seedScripts() throws IOException {
        for (JsonNode row : rows("scripts.json")) {
            String file = row.path("file").asText();
            if (!file.matches("[a-zA-Z0-9_-]+")) throw new IOException("Invalid seed filename");
            var source = new ClassPathResource("content/scripts/" + file);
            ((ObjectNode) row).put("content", source.getContentAsString(StandardCharsets.UTF_8));
            scripts.insert(decode(row, ScriptInput.class));
        }
    }

    private JsonNode rows(String name) throws IOException {
        try (var stream = new ClassPathResource("content/" + name).getInputStream()) {
            JsonNode rows = json.readTree(stream);
            if (!rows.isArray()) throw new IOException("Expected seed array");
            return rows;
        }
    }

    private <T> T decode(JsonNode node, Class<T> type) throws IOException {
        T value = json.treeToValue(node, type);
        if (!validator.validate(value).isEmpty()) throw new IOException("Invalid seed data");
        return value;
    }
}
