package main

import (
	"context"
	"encoding/json"
	"net"
	"net/http"
	"os"
	"path/filepath"
	"runtime/debug"
	"testing"
	"time"

	"ecs-showcase/internal/db"
	"ecs-showcase/internal/store"
)

func TestConfigAndReadOnlyCommands(t *testing.T) {
	for _, key := range []string{"APP_ADDR", "APP_DB_PATH", "APP_CONTENT_DIR", "APP_STATIC_DIR",
		"APP_MEM_LIMIT_MB", "APP_VERSION", "ACR_REPOSITORY"} {
		t.Setenv(key, "")
	}
	cfg, err := loadConfig()
	if err != nil || cfg.addr != ":8080" || cfg.dbPath != "/data/showcase.db" || cfg.MemLimitMB != 128 {
		t.Fatalf("defaults: %+v, %v", cfg, err)
	}
	if cfg.contentDir != "/app/content" || cfg.StaticDir != "/app/dist" || cfg.Version != Version || cfg.Repository != ACRRepository {
		t.Fatalf("defaults: %+v", cfg)
	}
	path := filepath.Join(t.TempDir(), "unused.db")
	t.Setenv("APP_DB_PATH", path)
	t.Setenv("APP_VERSION", "2.0.0")
	t.Setenv("ACR_REPOSITORY", "example/blog")
	cfg, err = loadConfig()
	if err != nil || cfg.Version != "2.0.0" || cfg.Repository != "example/blog" {
		t.Fatalf("overrides: %+v, %v", cfg, err)
	}
	if err := run(t.Context(), []string{"version"}); err != nil {
		t.Fatal(err)
	}
	if err := run(t.Context(), []string{"check-content", "-dir", "../../../content"}); err != nil {
		t.Fatal(err)
	}
	if _, err := os.Stat(path); !os.IsNotExist(err) {
		t.Fatalf("read-only commands touched the DB: %v", err)
	}
	t.Setenv("APP_MEM_LIMIT_MB", "invalid")
	if _, err := loadConfig(); err == nil {
		t.Fatal("accepted invalid memory limit")
	}
}

func TestServeReleaseBackupAndShutdown(t *testing.T) {
	dir := t.TempDir()
	addr := localAddress(t)
	t.Setenv("APP_ADDR", addr)
	t.Setenv("APP_DB_PATH", filepath.Join(dir, "live.db"))
	t.Setenv("APP_CONTENT_DIR", "../../../content")
	t.Setenv("APP_STATIC_DIR", dir)
	t.Setenv("APP_VERSION", "1.0.0")
	t.Setenv("APP_MEM_LIMIT_MB", "128")
	previous := debug.SetMemoryLimit(-1)
	defer debug.SetMemoryLimit(previous)

	ctx, stop := context.WithCancel(t.Context())
	done := make(chan error, 1)
	go func() { done <- run(ctx, nil) }()
	defer func() {
		stop()
		select {
		case err := <-done:
			if err != nil {
				t.Errorf("serve: %v", err)
			}
		case <-time.After(12 * time.Second):
			t.Error("graceful shutdown timed out")
		}
	}()

	endpoint := "http://" + addr + "/api/v1/releases"
	initial := waitForReleases(t, endpoint)
	if len(initial) != 1 || initial[0].Version != "1.0.0" {
		t.Fatalf("initial releases: %+v", initial)
	}
	args := []string{"record-release", "-version", "1.0.1", "-status", "live", "-image-digest", "sha256:abc",
		"-duration-sec", "9", "-note", "release test"}
	if err := run(ctx, args); err != nil {
		t.Fatal(err)
	}
	updated := waitForReleases(t, endpoint)
	if len(updated) != 2 || updated[0].Status != "live" || updated[1].Status != "ok" {
		t.Fatalf("release history: %+v", updated)
	}
	checkBackup(t, filepath.Join(dir, "backups", "copy.db"))
}

func localAddress(t *testing.T) string {
	t.Helper()
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	addr := listener.Addr().String()
	if err := listener.Close(); err != nil {
		t.Fatal(err)
	}
	return addr
}

func waitForReleases(t *testing.T, endpoint string) []store.Release {
	t.Helper()
	client := &http.Client{Timeout: time.Second}
	deadline := time.Now().Add(5 * time.Second)
	for time.Now().Before(deadline) {
		response, err := client.Get(endpoint)
		if err != nil {
			time.Sleep(20 * time.Millisecond)
			continue
		}
		defer response.Body.Close()
		var list []store.Release
		if err := json.NewDecoder(response.Body).Decode(&list); err != nil {
			t.Fatal(err)
		}
		return list
	}
	t.Fatal("server did not start")
	return nil
}

func checkBackup(t *testing.T, path string) {
	t.Helper()
	ctx := t.Context()
	if err := run(ctx, []string{"backup", "-out", path}); err != nil {
		t.Fatal(err)
	}
	h, err := db.Open(ctx, path)
	if err != nil {
		t.Fatal(err)
	}
	defer h.Close()
	s := store.Store{DB: h}
	list, err := s.ListReleases(ctx, 1)
	if err != nil || len(list) != 1 || list[0].Version != "1.0.1" || list[0].DurationSec != 9 {
		t.Fatalf("backup history: %+v, %v", list, err)
	}
}
