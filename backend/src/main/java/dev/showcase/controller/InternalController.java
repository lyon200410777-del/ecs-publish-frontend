package dev.showcase.controller;

import dev.showcase.dto.ReleaseInput;
import dev.showcase.service.SiteService;
import dev.showcase.vo.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class InternalController {
    private final SiteService site;

    public InternalController(SiteService site) {
        this.site = site;
    }

    @PostMapping("/api/v1/internal/releases")
    ApiResponse<Void> release(@Valid @RequestBody ReleaseInput input) {
        site.recordRelease(input);
        return ApiResponse.ok(null);
    }
}
