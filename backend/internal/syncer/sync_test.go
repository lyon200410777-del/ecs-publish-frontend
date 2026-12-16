package syncer

import (
	"crypto/sha256"
	"encoding/json"
	"fmt"
	"os"
	"path/filepath"
	"strings"
	"testing"

	"ecs-showcase/internal/db"
	"ecs-showcase/internal/store"
)

var contentDir = filepath.Join("..", "..", "..", "content")

func testStore(t *testing.T) store.Store {
	t.Helper()
	h, err := db.Open(t.Context(), filepath.Join(t.TempDir(), "content.db"))
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { h.Close() })
	return store.Store{DB: h}
}

func TestRealContentSync(t *testing.T) {
	ctx := t.Context()
	s := testStore(t)
	raw, err := os.ReadFile(filepath.Join(contentDir, "..", "VERSION"))
	if err != nil {
		t.Fatal(err)
	}
	version := strings.TrimSpace(string(raw))
	if err := ValidateDir(contentDir); err != nil {
		t.Fatal(err)
	}
	if err := Sync(ctx, s.DB, contentDir, version); err != nil {
		t.Fatal(err)
	}
	posts, err := s.ListPosts(ctx)
	if err != nil || len(posts) != 4 {
		t.Fatalf("posts = %d, %v", len(posts), err)
	}
	first := posts[0]
	if first.Slug != "ecs-2c2g-cicd-architecture" || !first.IncludeTopology || first.DisplayWeight != 98 {
		t.Fatalf("first post = %+v", first)
	}
	p, err := s.GetPost(ctx, "ssh-pam-async-notify")
	if err != nil || p.ScriptSlug != "ops-ssh-session-hook" || len(p.Sections) != 2 {
		t.Fatalf("post = %+v, %v", p, err)
	}
	if p.Sections[0].Paragraph == "" || len(p.Sections[1].Bullets) != 3 || p.Sections[0].Heading == "" {
		t.Errorf("sections = %+v", p.Sections)
	}
	checkScripts(t, s)
	repos, err := s.ListRepos(ctx)
	if err != nil || len(repos) != 4 || repos[0].Name != "ecs-publish-frontend" || repos[3].Name != "WinKit" {
		t.Fatalf("repos = %+v, %v", repos, err)
	}
	checkResync(t, s, version)
}

func checkScripts(t *testing.T, s store.Store) {
	t.Helper()
	scripts, err := s.ListScripts(t.Context())
	if err != nil || len(scripts) != 4 || scripts[0].Slug != "ops-ecs-check" {
		t.Fatalf("scripts = %d, %v", len(scripts), err)
	}
	for _, script := range scripts {
		raw, err := os.ReadFile(filepath.Join(contentDir, "scripts", script.Slug))
		if err != nil {
			t.Fatal(err)
		}
		if script.Content != string(raw) || script.SHA256 != fmt.Sprintf("%x", sha256.Sum256(raw)) {
			t.Errorf("content/hash mismatch: %s", script.Slug)
		}
		lines := strings.Split(strings.TrimSuffix(string(raw), "\n"), "\n")
		if script.LineCount != len(lines) || script.SourcePath != "ops-scripts/bin/"+script.Slug {
			t.Errorf("incorrect metadata for %s: %d %s", script.Slug, script.LineCount, script.SourcePath)
		}
	}
}

func checkResync(t *testing.T, s store.Store, version string) {
	t.Helper()
	ctx := t.Context()
	if err := s.RecordRelease(ctx, store.Release{Version: "next", Status: "live"}); err != nil {
		t.Fatal(err)
	}
	if _, err := s.DB.Write.ExecContext(ctx, "UPDATE posts SET title='old'"); err != nil {
		t.Fatal(err)
	}
	if err := Sync(ctx, s.DB, contentDir, "ignored"); err != nil {
		t.Fatal(err)
	}
	posts, err := s.ListPosts(ctx)
	if err != nil || len(posts) != 4 || posts[0].Title == "old" {
		t.Fatalf("upsert failed: %v", err)
	}
	history, err := s.ListReleases(ctx, 10)
	if err != nil || len(history) != 2 {
		t.Fatalf("history = %+v, %v", history, err)
	}
	if history[1].Version != version || history[1].Status != "ok" || history[0].Version != "next" || history[0].Status != "live" {
		t.Fatalf("changed release history: %+v", history)
	}
}

func TestSyncRollsBackAllContent(t *testing.T) {
	s := testStore(t)
	ctx := t.Context()
	const fail = `CREATE TEMP TRIGGER reject_repo BEFORE INSERT ON repos
        BEGIN SELECT RAISE(ABORT, 'test rollback'); END`
	if _, err := s.DB.Write.ExecContext(ctx, fail); err != nil {
		t.Fatal(err)
	}
	err := Sync(ctx, s.DB, contentDir, "1.0.0")
	if err == nil || !strings.Contains(err.Error(), "test rollback") {
		t.Fatalf("expected repo failure, got %v", err)
	}
	for _, table := range []string{"posts", "scripts", "repos", "releases"} {
		var count int
		if err := s.DB.Read.QueryRowContext(ctx, "SELECT count(*) FROM "+table).Scan(&count); err != nil || count != 0 {
			t.Errorf("%s = %d, %v", table, count, err)
		}
	}
}

func TestValidateDir(t *testing.T) {
	dir := t.TempDir()
	if err := os.Mkdir(filepath.Join(dir, "scripts"), 0700); err != nil {
		t.Fatal(err)
	}
	write := func(name, value string) {
		t.Helper()
		if err := os.WriteFile(filepath.Join(dir, name), []byte(value), 0600); err != nil {
			t.Fatal(err)
		}
	}
	write("posts.json", "[]")
	write("repos.json", "[]")
	for _, file := range []string{"../posts.json", "..\\posts.json", "C:\\secret", "/tmp/s", ".", "..", "", "sub/file"} {
		data, err := json.Marshal([]script{{Slug: "script", DisplayWeight: 1, File: file}})
		if err != nil {
			t.Fatal(err)
		}
		write("scripts.json", string(data))
		if err := ValidateDir(dir); err == nil || !strings.Contains(err.Error(), "basename") {
			t.Errorf("file %q: %v", file, err)
		}
	}
	write("scripts.json", `[{"slug":"script","display_weight":100,"file":"test"}]`)
	write("scripts/test", "echo ghp_example")
	if err := ValidateDir(dir); err == nil || strings.Contains(err.Error(), "ghp_example") {
		t.Errorf("script sanitizer: %v", err)
	}
	write("scripts/test", "first\nsecond")
	c, err := load(dir)
	if err != nil || c.scripts[0].lineCount != 2 {
		t.Fatalf("no trailing newline: %v", err)
	}
	write("repos.json", `[{"name":"x","display_weight":1,"visibility":"private","public_url":"https://example.org"}]`)
	if err := ValidateDir(dir); err == nil {
		t.Error("accepted private URL")
	}
	write("repos.json", "[]")
	write("posts.json", `[{"sections":[{"paragraph":"alice\u0040company.test"}]}]`)
	if err := ValidateDir(dir); err == nil || !strings.Contains(err.Error(), "email") {
		t.Errorf("escaped email: %v", err)
	}
}
