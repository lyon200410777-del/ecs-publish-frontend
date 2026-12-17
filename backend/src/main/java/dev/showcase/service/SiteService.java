package dev.showcase.service;

import dev.showcase.dto.ReleaseInput;
import dev.showcase.mapper.SiteMapper;
import dev.showcase.security.ContentSanitizer;
import dev.showcase.vo.ContentViews.Release;
import dev.showcase.vo.SiteViews.*;
import java.lang.management.ManagementFactory;
import java.util.List;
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

    public SiteService(SiteMapper site, BuildInfo build, PostService posts, ScriptService scripts,
                       RepoService repos, AuditService audit) {
        this.site = site;
        this.build = build;
        this.posts = posts;
        this.scripts = scripts;
        this.repos = repos;
        this.audit = audit;
    }

    public RuntimeInfo runtime() {
        long start = System.nanoTime();
        site.ping();
        double latencyMs = (System.nanoTime() - start) / 1_000_000.0;
        Runtime jvm = Runtime.getRuntime();
        double usedMb = (jvm.totalMemory() - jvm.freeMemory()) / 1048576.0;
        long uptime = ManagementFactory.getRuntimeMXBean().getUptime() / 1000;
        return new RuntimeInfo(true, latencyMs, usedMb, jvm.maxMemory() / 1048576, uptime);
    }

    public Overview overview() {
        return new Overview(build, runtime(), posts.list("PUBLISHED"), scripts.list(true),
                repos.list(true), releases(10));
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
