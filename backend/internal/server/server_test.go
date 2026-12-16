package server

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"runtime"
	"strings"
	"testing"

	"ecs-showcase/internal/db"
	"ecs-showcase/internal/syncer"
)

func testServer(t *testing.T) (http.Handler, *db.Handles) {
	t.Helper()
	dir := t.TempDir()
	dist := filepath.Join(dir, "dist")
	if err := os.MkdirAll(filepath.Join(dist, "assets"), 0700); err != nil {
		t.Fatal(err)
	}
	for name, body := range map[string]string{
		"index.html":           "<h1>showcase</h1>",
		"assets/app.hash.js":   "console.log(1)",
		"assets/main.hash.css": "body{}",
		"favicon.svg":          "<svg/>",
		"build-info.json":      `{"repoUrl":"https://private.example.com","commitMessage":"private message"}`,
	} {
		if err := os.WriteFile(filepath.Join(dist, name), []byte(body), 0600); err != nil {
			t.Fatal(err)
		}
	}
	ctx := t.Context()
	h, err := db.Open(ctx, filepath.Join(dir, "app.db"))
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { h.Close() })
	if err := syncer.Sync(ctx, h, filepath.Join("..", "..", "..", "content"), "1.0.0"); err != nil {
		t.Fatal(err)
	}
	cfg := Config{
		StaticDir: dist, Version: "1.0.0", Repository: "hejingyuecs/ecs001", Commit: "f00cafe",
		BuildTime: "2026-12-16T00:00:00Z", MemLimitMB: 128,
	}
	return New(h, cfg), h
}

func get(t *testing.T, handler http.Handler, path string, status int) *httptest.ResponseRecorder {
	t.Helper()
	w := httptest.NewRecorder()
	handler.ServeHTTP(w, httptest.NewRequest(http.MethodGet, path, nil))
	if w.Code != status {
		t.Fatalf("GET %s: %d, want %d: %.200s", path, w.Code, status, w.Body.String())
	}
	for header, value := range map[string]string{
		"X-Content-Type-Options": "nosniff", "X-Frame-Options": "DENY",
		"Referrer-Policy": "strict-origin-when-cross-origin",
	} {
		if w.Header().Get(header) != value {
			t.Errorf("%s: incorrect %s", path, header)
		}
	}
	csp := w.Header().Get("Content-Security-Policy")
	if !strings.Contains(csp, "default-src 'self'") || strings.Contains(csp, "unsafe-") || strings.Contains(csp, "://") {
		t.Errorf("%s: CSP = %s", path, csp)
	}
	if w.Header().Get("Permissions-Policy") == "" {
		t.Errorf("%s: no permissions policy", path)
	}
	return w
}

func getJSON(t *testing.T, handler http.Handler, path string, status int, dst any) {
	t.Helper()
	w := get(t, handler, path, status)
	if !strings.HasPrefix(w.Header().Get("Content-Type"), "application/json") || w.Header().Get("Cache-Control") != "no-store" {
		t.Fatalf("%s: headers = %v", path, w.Header())
	}
	if err := json.Unmarshal(w.Body.Bytes(), dst); err != nil {
		t.Fatalf("%s: %v", path, err)
	}
}

func TestHealthBuildAndReadiness(t *testing.T) {
	handler, h := testServer(t)
	w := get(t, handler, "/healthz", 200)
	if !strings.HasPrefix(w.Header().Get("Content-Type"), "text/plain") || w.Body.String() != "ok\n" || w.Header().Get("Cache-Control") != "no-store" {
		t.Fatalf("healthz: %s %v", w.Body, w.Header())
	}
	var build map[string]string
	getJSON(t, handler, "/build-info.json", 200, &build)
	if len(build) != 5 || build["version"] != "1.0.0" || build["commit"] != "f00cafe" || build["repository"] != "hejingyuecs/ecs001" {
		t.Fatalf("unexpected build info: %+v", build)
	}
	if build["runtime"] != runtime.Version() || build["buildTime"] != "2026-12-16T00:00:00Z" {
		t.Errorf("build metadata: %+v", build)
	}
	invalid := publicBuild(Config{Repository: "https://github.com/x/private", Commit: "private message"})
	if invalid.Repository != "" || invalid.Commit != "unknown" {
		t.Error("private metadata in build info")
	}
	var ready map[string]any
	getJSON(t, handler, "/api/v1/readyz", 200, &ready)
	if ready["journalMode"] != "wal" || ready["schemaVersion"] != 1.0 || ready["ok"] != true {
		t.Fatalf("database health = %v", ready)
	}
	if ready["memLimitMb"] != 128.0 || ready["latencyMs"] == nil || ready["uptimeSec"] == nil || ready["memUsedMb"].(float64) <= 0 {
		t.Fatalf("runtime stats = %v", ready)
	}
	if err := h.Read.Close(); err != nil {
		t.Fatal(err)
	}
	for _, path := range []string{"/api/v1/readyz", "/api/v1/overview", "/api/v1/posts"} {
		var failure map[string]string
		getJSON(t, handler, path, 503, &failure)
		if failure["error"] != "database unavailable" {
			t.Errorf("%s: database error leaked: %v", path, failure)
		}
	}
	get(t, handler, "/healthz", 200)
}

func TestContentEndpointsAndOverview(t *testing.T) {
	handler, _ := testServer(t)
	var data overview
	getJSON(t, handler, "/api/v1/overview", 200, &data)
	if !data.Runtime.OK || data.Build.Version != "1.0.0" || data.Runtime.JournalMode != "wal" {
		t.Fatalf("overview: %+v, %+v", data.Build, data.Runtime)
	}
	if len(data.Posts) != 4 || len(data.Scripts) != 4 || len(data.Repos) != 4 || len(data.Releases) != 1 {
		t.Fatal("overview has incomplete collections")
	}
	var posts []map[string]any
	getJSON(t, handler, "/api/v1/posts", 200, &posts)
	if len(posts) != 4 || posts[0]["includeTopology"] != true || posts[0]["publishedAt"] != "2026-12-16" {
		t.Fatal("incorrect posts response")
	}
	var post map[string]any
	getJSON(t, handler, "/api/v1/posts/ssh-pam-async-notify", 200, &post)
	if post["scriptSlug"] != "ops-ssh-session-hook" || len(post["sections"].([]any)) != 2 {
		t.Errorf("post = %v", post)
	}
	var scripts []map[string]any
	getJSON(t, handler, "/api/v1/scripts", 200, &scripts)
	if len(scripts) != 4 || scripts[0]["sourcePath"] != "ops-scripts/bin/ops-ecs-check" || scripts[0]["content"] != data.Scripts[0].Content {
		t.Error("incorrect scripts response")
	}
	var repos []map[string]any
	getJSON(t, handler, "/api/v1/repos", 200, &repos)
	if len(repos) != 4 || repos[0]["visibility"] != "private" || repos[0]["publicUrl"] != "" {
		t.Errorf("incorrect repos: %v", repos)
	}
	var releases []map[string]any
	getJSON(t, handler, "/api/v1/releases", 200, &releases)
	if len(releases) != 1 || releases[0]["version"] != "1.0.0" || releases[0]["status"] != "live" {
		t.Errorf("releases: %v", releases)
	}
	getJSON(t, handler, "/api/v1/releases?limit=1", 200, &releases)
	getJSON(t, handler, "/api/v1/releases?limit=-1", 400, &post)
}

func TestAPINotFoundAndSPABoundaries(t *testing.T) {
	handler, _ := testServer(t)
	for _, path := range []string{"/api", "/api/", "/api/bad", "/api/v1/unknown.js", "/api/v1/posts/missing", "/api/v1/posts/foo/bar"} {
		var problem map[string]string
		getJSON(t, handler, path, 404, &problem)
		if problem["error"] == "" {
			t.Errorf("missing error for %s", path)
		}
	}
	for _, path := range []string{"/", "/index.html", "/blog/article", "/posts/abc/", "/page.html"} {
		w := get(t, handler, path, 200)
		if w.Body.String() != "<h1>showcase</h1>" || w.Header().Get("Cache-Control") != "no-cache" {
			t.Errorf("SPA %s: %s %v", path, w.Body, w.Header())
		}
	}
	for _, path := range []string{"/assets/app.hash.js", "/assets/main.hash.css"} {
		w := get(t, handler, path, 200)
		if w.Header().Get("Cache-Control") != "public, max-age=31536000, immutable" || w.Body.Len() == 0 {
			t.Errorf("asset %s: %v", path, w.Header())
		}
	}
	if get(t, handler, "/favicon.svg", 200).Body.String() != "<svg/>" {
		t.Fatal("favicon not served")
	}
	for _, path := range []string{"/missing.js", "/assets/gone.css", "/assets/no-extension", "/assets/",
		"/missing.png", "/gone.json", "/BUILD-INFO.JSON", "/build-info.json/", "/%2e%2e/app.db"} {
		w := get(t, handler, path, 404)
		if strings.Contains(w.Body.String(), "showcase") || strings.Contains(w.Body.String(), "private") {
			t.Errorf("unexpected fallback: %s", path)
		}
	}
}
