package dev.showcase.service;

import dev.showcase.dto.ReleaseInput;
import dev.showcase.mapper.SiteMapper;
import dev.showcase.security.ContentSanitizer;
import dev.showcase.vo.ContentViews.Release;
import dev.showcase.vo.SiteViews.*;
import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SiteService {
    private final SiteMapper site;
    private final BuildInfo build;
    private final PostService posts;
    private final ScriptService scripts;
    private final RepoService repos;
    private final AuditService audit;
    private final long cacheNanos;
    private volatile Snapshot cached;

    private record Snapshot(RuntimeInfo info, long sampledAt) {}

    public SiteService(SiteMapper site, BuildInfo build, PostService posts, ScriptService scripts,
                       RepoService repos, AuditService audit, @Value("${app.runtime-cache-ms:5000}") long cacheMs) {
        this.site = site;
        this.build = build;
        this.posts = posts;
        this.scripts = scripts;
        this.repos = repos;
        this.audit = audit;
        this.cacheNanos = TimeUnit.MILLISECONDS.toNanos(cacheMs);
    }

    public RuntimeInfo runtime() {
        if (cacheNanos <= 0) return sample();
        Snapshot current = cached;
        if (fresh(current)) return current.info();
        synchronized (this) {
            // 同时过期的请求只探测一次，失败时不刷新快照或延长旧快照的寿命。
            if (fresh(cached)) return cached.info();
            RuntimeInfo info = sample();
            cached = new Snapshot(info, System.nanoTime());
            return info;
        }
    }

    private boolean fresh(Snapshot snapshot) {
        return snapshot != null && System.nanoTime() - snapshot.sampledAt() < cacheNanos;
    }

    private RuntimeInfo sample() {
        long start = System.nanoTime();
        if (site.ping() != 1) throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "Database unavailable");
        double latencyMs = (System.nanoTime() - start) / 1_000_000.0;
        Runtime jvm = Runtime.getRuntime();
        double usedMb = (jvm.totalMemory() - jvm.freeMemory()) / 1048576.0;
        long uptime = ManagementFactory.getRuntimeMXBean().getUptime() / 1000;
        return new RuntimeInfo(true, latencyMs, usedMb, jvm.maxMemory() / 1048576, uptime);
    }

    public Overview overview() {
        return new Overview(build, posts.list("PUBLISHED"), scripts.list(true),
                repos.list(true), releases(10), posts.activity());
    }

    public Dashboard dashboard() {
        return new Dashboard(site.stats(), runtime(), audit.recent(10));
    }

    public List<Release> releases(int limit) {
        return site.releases(limit);
    }

    @Transactional
    public void recordRelease(ReleaseInput input) {
        ContentSanitizer.check(input.version(), input.imageDigest(), input.note());
        // 降级旧版本与插入新版本同时提交，插入失败时原 live 仍然有效。
        if ("live".equals(input.status())) site.retireLive();
        site.insertRelease(input);
    }
}
