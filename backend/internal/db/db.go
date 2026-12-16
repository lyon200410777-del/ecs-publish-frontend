package db

import (
	"context"
	"database/sql"
	"embed"
	"errors"
	"fmt"
	"net/url"
	"os"
	"path/filepath"
	"strconv"
	"strings"
	"time"

	_ "modernc.org/sqlite"
)

//go:embed migrations/*.sql
var migrations embed.FS

type Handles struct {
	Write *sql.DB
	Read  *sql.DB
	Path  string
}

type Health struct {
	LatencyMs     float64 `json:"latencyMs"`
	JournalMode   string  `json:"journalMode"`
	SchemaVersion int     `json:"schemaVersion"`
}

func Open(ctx context.Context, path string) (*Handles, error) {
	abs, err := filepath.Abs(path)
	if err != nil {
		return nil, err
	}
	if err := os.MkdirAll(filepath.Dir(abs), 0755); err != nil {
		return nil, err
	}

	// SQLite 同时只能有一个写者。让写入在连接池排队，避免进程内争抢写锁。
	write, err := sql.Open("sqlite", dsn(abs, "rwc", "journal_mode(WAL)", "synchronous(NORMAL)", "foreign_keys(ON)"))
	if err != nil {
		return nil, err
	}
	write.SetMaxOpenConns(1)
	if err := migrate(ctx, write); err != nil {
		write.Close()
		return nil, fmt.Errorf("migrate: %w", err)
	}

	read, err := sql.Open("sqlite", dsn(abs, "ro", "query_only(ON)"))
	if err != nil {
		write.Close()
		return nil, err
	}
	read.SetMaxOpenConns(4)
	h := &Handles{Write: write, Read: read, Path: abs}
	health, err := h.Ping(ctx)
	if err != nil {
		h.Close()
		return nil, fmt.Errorf("open reader: %w", err)
	}
	if health.JournalMode != "wal" {
		h.Close()
		return nil, fmt.Errorf("SQLite could not enable WAL, journal mode is %q", health.JournalMode)
	}
	return h, nil
}

func dsn(abs, mode string, pragmas ...string) string {
	// file:///C:/... 与 file:///data/... 都要保留路径中的空格、# 和 %。
	path := filepath.ToSlash(abs)
	if !strings.HasPrefix(path, "/") {
		path = "/" + path
	}
	opts := url.Values{"mode": {mode}, "_pragma": {"busy_timeout(5000)"}}
	if mode == "rwc" {
		opts.Set("_txlock", "immediate")
	}
	for _, pragma := range pragmas {
		opts.Add("_pragma", pragma)
	}
	u := url.URL{Scheme: "file", Path: path, RawQuery: opts.Encode()}
	return u.String()
}

func (h *Handles) Close() error {
	return errors.Join(h.Read.Close(), h.Write.Close())
}

func (h *Handles) Ping(ctx context.Context) (Health, error) {
	const query = `SELECT journal_mode, (SELECT MAX(version) FROM schema_migrations)
                   FROM pragma_journal_mode`
	var health Health
	start := time.Now()
	err := h.Read.QueryRowContext(ctx, query).Scan(&health.JournalMode, &health.SchemaVersion)
	health.LatencyMs = float64(time.Since(start)) / float64(time.Millisecond)
	return health, err
}

func migrate(ctx context.Context, write *sql.DB) error {
	tx, err := write.BeginTx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()

	const initSQL = `CREATE TABLE IF NOT EXISTS schema_migrations (
        version INTEGER PRIMARY KEY, applied_at TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP
    )`
	if _, err := tx.ExecContext(ctx, initSQL); err != nil {
		return err
	}
	var current int
	if err := tx.QueryRowContext(ctx, "SELECT COALESCE(MAX(version), 0) FROM schema_migrations").Scan(&current); err != nil {
		return err
	}

	files, err := migrations.ReadDir("migrations")
	if err != nil {
		return err
	}
	for _, file := range files {
		prefix, _, _ := strings.Cut(file.Name(), "_")
		version, err := strconv.Atoi(prefix)
		if err != nil {
			return err
		}
		if version <= current {
			continue
		}
		sqlBytes, err := migrations.ReadFile("migrations/" + file.Name())
		if err != nil {
			return err
		}
		if _, err := tx.ExecContext(ctx, string(sqlBytes)); err != nil {
			return fmt.Errorf("%s: %w", file.Name(), err)
		}
		if _, err := tx.ExecContext(ctx, "INSERT INTO schema_migrations(version) VALUES (?)", version); err != nil {
			return err
		}
	}
	return tx.Commit()
}
