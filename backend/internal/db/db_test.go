package db

import (
	"context"
	"errors"
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestSQLiteFileURIs(t *testing.T) {
	for path, prefix := range map[string]string{
		"C:/data/blog #1%.db": "file:///C:/data/blog%20%231%25.db?",
		"/data/blog #1%.db":   "file:///data/blog%20%231%25.db?",
	} {
		uri := dsn(path, "ro", "query_only(ON)")
		if !strings.HasPrefix(uri, prefix) || !strings.Contains(uri, "mode=ro") {
			t.Errorf("unexpected SQLite URI %q", uri)
		}
	}
}

func TestWALAndPools(t *testing.T) {
	path := filepath.Join(t.TempDir(), "中文 db #100%", "blog's data.db")
	ctx := t.Context()
	h, err := Open(ctx, path)
	if err != nil {
		t.Fatal(err)
	}
	defer h.Close()
	if _, err := os.Stat(path); err != nil {
		t.Fatal(err)
	}
	if h.Write.Stats().MaxOpenConnections != 1 || h.Read.Stats().MaxOpenConnections != 4 {
		t.Fatal("unexpected connection limits")
	}
	health, err := h.Ping(ctx)
	// Windows 时钟的两个刻度之间可能已完成查询，保留实际读数 0。
	if err != nil || health.JournalMode != "wal" || health.SchemaVersion != 1 || health.LatencyMs < 0 {
		t.Fatalf("Ping = %+v, %v", health, err)
	}
	for pragma, expected := range map[string]int{"foreign_keys": 1, "busy_timeout": 5000, "synchronous": 1} {
		var value int
		err := h.Write.QueryRowContext(ctx, "PRAGMA "+pragma).Scan(&value)
		if err != nil || value != expected {
			t.Fatalf("%s = %d, %v", pragma, value, err)
		}
	}
	for range 4 {
		conn, err := h.Read.Conn(ctx)
		if err != nil {
			t.Fatal(err)
		}
		defer conn.Close()
		var value int
		if err := conn.QueryRowContext(ctx, "PRAGMA query_only").Scan(&value); err != nil || value != 1 {
			t.Fatalf("query_only = %d, %v", value, err)
		}
		if _, err := conn.ExecContext(ctx, "PRAGMA query_only=OFF"); err != nil {
			t.Fatal(err)
		}
		if _, err := conn.ExecContext(ctx, "DELETE FROM releases"); err == nil {
			t.Fatal("mode=ro allowed writing")
		}
	}
	canceled, cancel := context.WithCancel(ctx)
	cancel()
	if _, err := h.Ping(canceled); !errors.Is(err, context.Canceled) {
		t.Fatalf("canceled ping: %v", err)
	}
}

func TestMigrationAndConstraints(t *testing.T) {
	ctx := t.Context()
	path := filepath.Join(t.TempDir(), "showcase.db")
	h, err := Open(ctx, path)
	if err != nil {
		t.Fatal(err)
	}
	if err := h.Close(); err != nil {
		t.Fatal(err)
	}
	h, err = Open(ctx, path)
	if err != nil {
		t.Fatal(err)
	}
	defer h.Close()
	var tables, versions int
	err = h.Read.QueryRowContext(ctx, `SELECT count(*), (SELECT count(*) FROM schema_migrations)
        FROM sqlite_schema WHERE type='table' AND name NOT LIKE 'sqlite_%'`).Scan(&tables, &versions)
	if err != nil || tables != 5 || versions != 1 {
		t.Fatalf("tables = %d, versions = %d, %v", tables, versions, err)
	}
	const insert = `INSERT INTO repos(name, display_weight, language, pill_class, visibility, public_url,
        role, description, architecture) VALUES ('test', ?, '', '', ?, ?, '', '', '')`
	for _, args := range [][]any{
		{0, "public", ""}, {101, "public", ""}, {50, "secret", ""}, {50, "private", "https://example.com"},
	} {
		if _, err := h.Write.ExecContext(ctx, insert, args...); err == nil {
			t.Errorf("invalid row accepted: %v", args)
		}
	}
	if _, err := h.Write.ExecContext(ctx, insert, 100, "public", "https://example.com"); err != nil {
		t.Fatal(err)
	}
	if _, err := h.Write.ExecContext(ctx, "INSERT INTO releases(version,status) VALUES ('v1','unknown')"); err == nil {
		t.Fatal("invalid release accepted")
	}
}
