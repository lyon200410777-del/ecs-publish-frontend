package dev.showcase.controller;

import dev.showcase.service.AuditService;
import dev.showcase.service.SiteService;
import dev.showcase.service.UploadService;
import dev.showcase.vo.AdminViews.AuditLog;
import dev.showcase.vo.AdminViews.Upload;
import dev.showcase.vo.ApiResponse;
import dev.showcase.vo.ContentViews.Release;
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

    public AdminController(SiteService site, AuditService audit, UploadService uploads) {
        this.site = site;
        this.audit = audit;
        this.uploads = uploads;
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

    @PostMapping("/uploads")
    ApiResponse<Upload> upload(@RequestParam MultipartFile file) throws IOException {
        return ApiResponse.ok(uploads.store(file));
    }
}
