package dev.showcase.controller;

import dev.showcase.service.AccessLogStore;
import dev.showcase.service.AuditService;
import dev.showcase.service.MonitorService;
import dev.showcase.service.SiteService;
import dev.showcase.service.UploadService;
import dev.showcase.vo.AdminViews.AuditLog;
import dev.showcase.vo.AdminViews.Upload;
import dev.showcase.vo.ApiResponse;
import dev.showcase.vo.ContentViews.Release;
import dev.showcase.vo.MonitorViews.AccessEntry;
import dev.showcase.vo.MonitorViews.MonitorSnapshot;
import dev.showcase.vo.SiteViews.Dashboard;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.io.IOException;
import java.util.List;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminController {
    private final SiteService site;
    private final AuditService audit;
    private final UploadService uploads;
    private final MonitorService monitor;
    private final AccessLogStore accessLogs;

    public AdminController(SiteService site, AuditService audit, UploadService uploads,
                           MonitorService monitor, AccessLogStore accessLogs) {
        this.site = site;
        this.audit = audit;
        this.uploads = uploads;
        this.monitor = monitor;
        this.accessLogs = accessLogs;
    }

    @GetMapping("/dashboard")
    ApiResponse<Dashboard> dashboard() {
        return ApiResponse.ok(site.dashboard());
    }

    @GetMapping("/releases")
    ApiResponse<List<Release>> releases(@RequestParam(defaultValue = "100") @Min(1) @Max(100) int limit) {
        return ApiResponse.ok(site.releases(limit));
    }

    @GetMapping("/audit-logs")
    ApiResponse<List<AuditLog>> auditLogs(@RequestParam(defaultValue = "100") @Min(1) @Max(100) int limit) {
        return ApiResponse.ok(audit.recent(limit));
    }

    @GetMapping("/monitor")
    ApiResponse<MonitorSnapshot> monitor(@RequestParam(defaultValue = "false") boolean refresh) {
        // refresh 只影响 TLS 证书探测，其他维度始终即取即返。
        return ApiResponse.ok(monitor.snapshot(refresh));
    }

    @GetMapping("/access-logs")
    ApiResponse<List<AccessEntry>> accessLogs(@RequestParam(defaultValue = "all") String kind,
                                              @RequestParam(defaultValue = "") String q,
                                              @RequestParam(defaultValue = "100") int limit) {
        return ApiResponse.ok(accessLogs.query(kind, q, limit));
    }

    @PostMapping("/uploads")
    ApiResponse<Upload> upload(@RequestParam MultipartFile file) throws IOException {
        return ApiResponse.ok(uploads.store(file));
    }
}
