package dev.showcase.vo;

import dev.showcase.vo.ContentViews.*;
import dev.showcase.vo.AdminViews.AuditLog;
import java.time.LocalDate;
import java.util.List;

public final class SiteViews {
    private SiteViews() {}

    public record BuildInfo(String version, String repository, String commit, String buildTime, String runtime) {}

    public record RuntimeInfo(boolean ok, double latencyMs, double memUsedMb, long memLimitMb, long uptimeSec) {}

    public record ActivityDay(LocalDate activityDate, int submissions) {}
    public record PostActivity(LocalDate start, LocalDate through, List<ActivityDay> days) {}

    public record Overview(BuildInfo build, List<PostCard> posts, List<ScriptCard> scripts,
                           List<Repo> repos, List<Release> releases, PostActivity postActivity) {}

    public record Stats(long posts, long publishedPosts, long views, long scripts, long repos, long releases) {}

    public record Dashboard(Stats stats, RuntimeInfo runtime, List<AuditLog> auditLogs) {}
}
