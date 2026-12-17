package dev.showcase.controller;

import dev.showcase.service.*;
import dev.showcase.vo.ApiResponse;
import dev.showcase.vo.ContentViews.*;
import dev.showcase.vo.SiteViews.*;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;

@RestController
public class PublicController {
    private final BuildInfo build;
    private final SiteService site;
    private final PostService posts;
    private final ScriptService scripts;
    private final RepoService repos;

    public PublicController(BuildInfo build, SiteService site, PostService posts, ScriptService scripts,
                            RepoService repos) {
        this.build = build;
        this.site = site;
        this.posts = posts;
        this.scripts = scripts;
        this.repos = repos;
    }

    @GetMapping(value = "/healthz", produces = MediaType.TEXT_PLAIN_VALUE)
    String health() {
        return "ok\n";
    }

    @GetMapping("/build-info.json")
    BuildInfo build() {
        return build;
    }

    @GetMapping("/api/v1/readyz")
    ApiResponse<RuntimeInfo> ready() {
        return ApiResponse.ok(site.runtime());
    }

    @GetMapping("/api/v1/overview")
    ApiResponse<Overview> overview() {
        return ApiResponse.ok(site.overview());
    }

    @GetMapping("/api/v1/posts")
    ApiResponse<List<PostCard>> posts() {
        return ApiResponse.ok(posts.list("PUBLISHED"));
    }

    @GetMapping("/api/v1/posts/{slug}")
    ApiResponse<Post> post(@PathVariable String slug, HttpServletRequest request) {
        return ApiResponse.ok(posts.visit(slug, "GET".equals(request.getMethod())));
    }

    @GetMapping("/api/v1/scripts")
    ApiResponse<List<ScriptCard>> scripts() {
        return ApiResponse.ok(scripts.list(true));
    }

    @GetMapping("/api/v1/scripts/{slug}")
    ApiResponse<Script> script(@PathVariable String slug) {
        return ApiResponse.ok(scripts.getEnabled(slug));
    }

    @GetMapping("/api/v1/repos")
    ApiResponse<List<Repo>> repos() {
        return ApiResponse.ok(repos.list(true));
    }

    @GetMapping("/api/v1/releases")
    ApiResponse<List<Release>> releases(@RequestParam(defaultValue = "10") @Min(1) @Max(100) int limit) {
        return ApiResponse.ok(site.releases(limit));
    }
}
