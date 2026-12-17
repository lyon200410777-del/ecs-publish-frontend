package dev.showcase.vo;

import java.time.Instant;

public final class ContentViews {
    private ContentViews() {}

    public record PostCard(long id, String slug, String title, String excerpt, String coverKey,
                           String pillClass, String status, int displayWeight, boolean includeTopology,
                           String scriptSlug, long viewCount, Instant publishedAt, Instant createdAt, Instant updatedAt) {
        public PostCard withPendingViews(long delta) {
            if (delta == 0) return this;
            return new PostCard(id, slug, title, excerpt, coverKey, pillClass, status, displayWeight,
                    includeTopology, scriptSlug, viewCount + delta, publishedAt, createdAt, updatedAt);
        }
    }

    public record Post(long id, String slug, String title, String excerpt, String coverKey,
                       String pillClass, String status, int displayWeight, boolean includeTopology,
                       String scriptSlug, long viewCount, Instant publishedAt, Instant createdAt, Instant updatedAt,
                       String contentMd) {
        public Post withPendingViews(long delta) {
            if (delta == 0) return this;
            return new Post(id, slug, title, excerpt, coverKey, pillClass, status, displayWeight,
                    includeTopology, scriptSlug, viewCount + delta, publishedAt, createdAt, updatedAt, contentMd);
        }
    }

    public record ScriptCard(long id, String slug, int displayWeight, String tagline, String flow,
                             String sourcePath, int lineCount, String sha256, boolean enabled,
                             Instant createdAt, Instant updatedAt) {}

    public record Script(long id, String slug, int displayWeight, String tagline, String flow,
                         String sourcePath, int lineCount, String sha256, boolean enabled,
                         Instant createdAt, Instant updatedAt, String content) {}

    public record Repo(long id, String name, int displayWeight, String language, String pillClass,
                       String visibility, String publicUrl, String role, String description, String architecture,
                       boolean enabled, Instant createdAt, Instant updatedAt) {}

    public record Release(long id, String version, String imageDigest, String status,
                          int durationSec, String note, Instant deployedAt) {}
}
