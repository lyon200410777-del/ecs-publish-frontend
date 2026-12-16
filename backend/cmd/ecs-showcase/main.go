package main

import (
	"context"
	"errors"
	"flag"
	"fmt"
	"log"
	"net/http"
	"os"
	"os/signal"
	"runtime/debug"
	"strconv"
	"syscall"
	"time"

	"ecs-showcase/internal/backup"
	"ecs-showcase/internal/db"
	"ecs-showcase/internal/server"
	"ecs-showcase/internal/store"
	"ecs-showcase/internal/syncer"
)

var (
	Version       = "1.0.0"
	Commit        = "unknown"
	BuildTime     = "unknown"
	ACRRepository = "hejingyuecs/ecs001"
)

type config struct {
	addr       string
	dbPath     string
	contentDir string
	server.Config
}

func env(key, fallback string) string {
	if value := os.Getenv(key); value != "" {
		return value
	}
	return fallback
}

func loadConfig() (config, error) {
	limit, err := strconv.Atoi(env("APP_MEM_LIMIT_MB", "128"))
	if err != nil || limit <= 0 || int64(limit) > (1<<63-1)>>20 {
		return config{}, errors.New("APP_MEM_LIMIT_MB must be a positive integer in MiB")
	}
	return config{
		addr:       env("APP_ADDR", ":8080"),
		dbPath:     env("APP_DB_PATH", "/data/showcase.db"),
		contentDir: env("APP_CONTENT_DIR", "/app/content"),
		Config: server.Config{
			StaticDir:  env("APP_STATIC_DIR", "/app/dist"),
			MemLimitMB: limit,
			Version:    env("APP_VERSION", Version),
			Repository: env("ACR_REPOSITORY", ACRRepository),
			Commit:     Commit,
			BuildTime:  BuildTime,
		},
	}, nil
}

func main() {
	ctx, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	if err := run(ctx, os.Args[1:]); err != nil {
		log.Fatal(err)
	}
}

func run(ctx context.Context, args []string) error {
	cfg, err := loadConfig()
	if err != nil {
		return err
	}
	cmd := "serve"
	if len(args) > 0 {
		cmd, args = args[0], args[1:]
	}
	switch cmd {
	case "serve":
		return serve(ctx, cfg)
	case "check-content":
		flags := flag.NewFlagSet(cmd, flag.ContinueOnError)
		dir := flags.String("dir", cfg.contentDir, "content directory")
		if err := flags.Parse(args); err != nil {
			return err
		}
		if err := syncer.ValidateDir(*dir); err != nil {
			return err
		}
		fmt.Println("content ok")
		return nil
	case "record-release":
		return recordRelease(ctx, cfg, args)
	case "backup":
		return snapshot(ctx, cfg, args)
	case "version":
		fmt.Println(cfg.Version)
		return nil
	default:
		return fmt.Errorf("unknown command %q (serve, check-content, record-release, backup, version)", cmd)
	}
}

func serve(ctx context.Context, cfg config) error {
	debug.SetMemoryLimit(int64(cfg.MemLimitMB) << 20)
	handles, err := db.Open(ctx, cfg.dbPath)
	if err != nil {
		return err
	}
	defer handles.Close()
	if err := syncer.Sync(ctx, handles, cfg.contentDir, cfg.Version); err != nil {
		return fmt.Errorf("sync content: %w", err)
	}
	srv := &http.Server{
		Addr:              cfg.addr,
		Handler:           server.New(handles, cfg.Config),
		ReadHeaderTimeout: 5 * time.Second,
		IdleTimeout:       60 * time.Second,
	}
	result := make(chan error, 1)
	go func() {
		log.Printf("ecs-showcase %s listening on %s", cfg.Version, cfg.addr)
		result <- srv.ListenAndServe()
	}()
	select {
	case err := <-result:
		return err
	case <-ctx.Done():
		shutdown, cancel := context.WithTimeout(context.Background(), 10*time.Second)
		defer cancel()
		if err := srv.Shutdown(shutdown); err != nil {
			srv.Close()
			return err
		}
		return nil
	}
}

func recordRelease(ctx context.Context, cfg config, args []string) error {
	flags := flag.NewFlagSet("record-release", flag.ContinueOnError)
	var r store.Release
	flags.StringVar(&r.Version, "version", cfg.Version, "release version")
	flags.StringVar(&r.Status, "status", "live", "live, ok, rolled_back or failed")
	flags.StringVar(&r.ImageDigest, "image-digest", "", "image digest")
	flags.IntVar(&r.DurationSec, "duration-sec", 0, "deployment duration in seconds")
	flags.StringVar(&r.Note, "note", "", "public release note")
	if err := flags.Parse(args); err != nil {
		return err
	}
	if flags.NArg() != 0 {
		return errors.New("record-release expects named flags")
	}
	handles, err := db.Open(ctx, cfg.dbPath)
	if err != nil {
		return err
	}
	defer handles.Close()
	return store.Store{DB: handles}.RecordRelease(ctx, r)
}

func snapshot(ctx context.Context, cfg config, args []string) error {
	flags := flag.NewFlagSet("backup", flag.ContinueOnError)
	out := flags.String("out", "", "new snapshot file")
	if err := flags.Parse(args); err != nil {
		return err
	}
	if *out == "" || flags.NArg() != 0 {
		return errors.New("usage: ecs-showcase backup -out <path>")
	}
	if _, err := os.Stat(cfg.dbPath); err != nil {
		return err
	}
	handles, err := db.Open(ctx, cfg.dbPath)
	if err != nil {
		return err
	}
	defer handles.Close()
	return backup.Snapshot(ctx, handles, *out)
}
