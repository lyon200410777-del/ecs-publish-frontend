package dev.showcase.controller;

import dev.showcase.dto.PostInput;
import dev.showcase.dto.ScriptInput;
import dev.showcase.dto.RepoInput;
import dev.showcase.service.PostService;
import dev.showcase.service.ScriptService;
import dev.showcase.service.RepoService;
import dev.showcase.vo.ContentViews.*;
import dev.showcase.vo.ApiResponse;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/admin")
public class AdminContentController {
    private final PostService posts;
    private final ScriptService scripts;
    private final RepoService repos;

    public AdminContentController(PostService posts, ScriptService scripts, RepoService repos) {
        this.posts = posts;
        this.scripts = scripts;
        this.repos = repos;
    }

    @GetMapping("/posts")
    ApiResponse<List<PostCard>> posts(@RequestParam(required = false) String status) {
        return ApiResponse.ok(posts.list(status));
    }

    @GetMapping("/posts/{id}")
    ApiResponse<Post> post(@PathVariable long id) {
        return ApiResponse.ok(posts.get(id));
    }

    @PostMapping("/posts")
    ApiResponse<Post> createPost(@Valid @RequestBody PostInput post) {
        return ApiResponse.ok(posts.create(post));
    }

    @PutMapping("/posts/{id}")
    ApiResponse<Post> updatePost(@PathVariable long id, @Valid @RequestBody PostInput post) {
        return ApiResponse.ok(posts.update(id, post));
    }

    @DeleteMapping("/posts/{id}")
    ApiResponse<Void> deletePost(@PathVariable long id) {
        posts.delete(id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/scripts")
    ApiResponse<List<ScriptCard>> scripts() {
        return ApiResponse.ok(scripts.list(false));
    }

    @GetMapping("/scripts/{id}")
    ApiResponse<Script> script(@PathVariable long id) {
        return ApiResponse.ok(scripts.get(id));
    }

    @PostMapping("/scripts")
    ApiResponse<Script> createScript(@Valid @RequestBody ScriptInput script) {
        return ApiResponse.ok(scripts.create(script));
    }

    @PutMapping("/scripts/{id}")
    ApiResponse<Script> updateScript(@PathVariable long id, @Valid @RequestBody ScriptInput script) {
        return ApiResponse.ok(scripts.update(id, script));
    }

    @DeleteMapping("/scripts/{id}")
    ApiResponse<Void> deleteScript(@PathVariable long id) {
        scripts.delete(id);
        return ApiResponse.ok(null);
    }

    @GetMapping("/repos")
    ApiResponse<List<Repo>> repos() {
        return ApiResponse.ok(repos.list(false));
    }

    @GetMapping("/repos/{id}")
    ApiResponse<Repo> repo(@PathVariable long id) {
        return ApiResponse.ok(repos.get(id));
    }

    @PostMapping("/repos")
    ApiResponse<Repo> createRepo(@Valid @RequestBody RepoInput repo) {
        return ApiResponse.ok(repos.create(repo));
    }

    @PutMapping("/repos/{id}")
    ApiResponse<Repo> updateRepo(@PathVariable long id, @Valid @RequestBody RepoInput repo) {
        return ApiResponse.ok(repos.update(id, repo));
    }

    @DeleteMapping("/repos/{id}")
    ApiResponse<Void> deleteRepo(@PathVariable long id) {
        repos.delete(id);
        return ApiResponse.ok(null);
    }
}
