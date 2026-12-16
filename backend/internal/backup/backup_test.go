package backup

import (
	"context"
	"os"
	"path/filepath"
	"runtime"
	"testing"

	"ecs-showcase/internal/db"
)

func TestOnlineSnapshot(t *testing.T) {
	dir := t.TempDir()
	ctx := t.Context()
	live, err := db.Open(ctx, filepath.Join(dir, "live.db"))
	if err != nil {
		t.Fatal(err)
	}
	defer live.Close()
	if _, err := live.Write.ExecContext(ctx, "INSERT INTO releases(version, status) VALUES ('1', 'live')"); err != nil {
		t.Fatal(err)
	}
	if err := Snapshot(ctx, live, live.Path); err == nil {
		t.Fatal("allowed the live database as a destination")
	}
	out := filepath.Join(dir, "backup", "today's 快照 #1.db")
	if err := Snapshot(ctx, live, out); err != nil {
		t.Fatal(err)
	}
	info, err := os.Stat(out)
	if err != nil {
		t.Fatal(err)
	}
	if runtime.GOOS != "windows" && info.Mode().Perm() != 0600 {
		t.Fatalf("mode = %v", info.Mode())
	}
	if _, err := live.Write.ExecContext(ctx, "UPDATE releases SET version='2'"); err != nil {
		t.Fatal(err)
	}
	if err := Snapshot(ctx, live, out); err == nil {
		t.Fatal("overwrote an existing snapshot")
	}
	snapshot, err := db.Open(ctx, out)
	if err != nil {
		t.Fatal(err)
	}
	defer snapshot.Close()
	var result, version string
	if err := snapshot.Read.QueryRowContext(ctx, "PRAGMA integrity_check").Scan(&result); err != nil || result != "ok" {
		t.Fatalf("integrity_check = %q, %v", result, err)
	}
	if err := snapshot.Read.QueryRowContext(ctx, "SELECT version FROM releases").Scan(&version); err != nil || version != "1" {
		t.Fatalf("version = %q, %v", version, err)
	}
	canceled, cancel := context.WithCancel(ctx)
	cancel()
	partial := filepath.Join(dir, "incomplete.db")
	if err := Snapshot(canceled, live, partial); err == nil {
		t.Fatal("canceled backup succeeded")
	}
	if _, err := os.Stat(partial); !os.IsNotExist(err) {
		t.Fatalf("partial backup was not cleaned up: %v", err)
	}
}
