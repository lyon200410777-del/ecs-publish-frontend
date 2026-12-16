package server

import (
	"context"
	"database/sql"
	"encoding/json"
	"errors"
	"io"
	"net/http"
	"regexp"
	"runtime"
	"strconv"
	"time"

	"ecs-showcase/internal/db"
	"ecs-showcase/internal/store"
)

type Config struct {
	StaticDir  string
	MemLimitMB int
	Version    string
	Repository string
	Commit     string
	BuildTime  string
}

type buildInfo struct {
	Version    string `json:"version"`
	Repository string `json:"repository"`
	Commit     string `json:"commit"`
	BuildTime  string `json:"buildTime"`
	Runtime    string `json:"runtime"`
}

type server struct {
	store      store.Store
	build      buildInfo
	staticDir  string
	memLimitMB int
	started    time.Time
}

func New(handles *db.Handles, cfg Config) http.Handler {
	s := &server{
		store:      store.Store{DB: handles},
		build:      publicBuild(cfg),
		staticDir:  cfg.StaticDir,
		memLimitMB: cfg.MemLimitMB,
		started:    time.Now(),
	}
	mux := http.NewServeMux()
	mux.HandleFunc("GET /healthz", health)
	mux.HandleFunc("GET /build-info.json", func(w http.ResponseWriter, r *http.Request) {
		writeJSON(w, http.StatusOK, s.build)
	})
	mux.HandleFunc("GET /api/v1/readyz", endpoint(s.runtime))
	mux.HandleFunc("GET /api/v1/overview", endpoint(s.overview))
	mux.HandleFunc("GET /api/v1/posts", endpoint(s.store.ListPosts))
	mux.HandleFunc("GET /api/v1/posts/{slug}", func(w http.ResponseWriter, r *http.Request) {
		p, err := s.store.GetPost(r.Context(), r.PathValue("slug"))
		respond(w, p, err)
	})
	mux.HandleFunc("GET /api/v1/scripts", endpoint(s.store.ListScripts))
	mux.HandleFunc("GET /api/v1/repos", endpoint(s.store.ListRepos))
	mux.HandleFunc("GET /api/v1/releases", s.releases)
	// API 拼错路径时也必须返回 JSON，避免前端把 SPA 首页当成接口数据。
	mux.HandleFunc("/api", apiNotFound)
	mux.HandleFunc("/api/", apiNotFound)
	mux.HandleFunc("/", s.static)
	return securityHeaders(mux)
}

func publicBuild(cfg Config) buildInfo {
	// 只公开 ACR 镜像名和提交哈希，静态构建清单可能含私库链接和提交消息。
	repository := regexp.MustCompile(`^[a-zA-Z0-9._-]+(:[0-9]+)?(/[a-zA-Z0-9._-]+)+$`)
	if !repository.MatchString(cfg.Repository) {
		cfg.Repository = ""
	}
	if !regexp.MustCompile(`^[a-fA-F0-9]{7,64}$`).MatchString(cfg.Commit) {
		cfg.Commit = "unknown"
	}
	return buildInfo{Version: cfg.Version, Repository: cfg.Repository, Commit: cfg.Commit,
		BuildTime: cfg.BuildTime, Runtime: runtime.Version()}
}

func health(w http.ResponseWriter, _ *http.Request) {
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("Content-Type", "text/plain; charset=utf-8")
	io.WriteString(w, "ok\n")
}

func apiNotFound(w http.ResponseWriter, _ *http.Request) {
	writeJSON(w, http.StatusNotFound, map[string]string{"error": "not found"})
}

func endpoint[T any](get func(context.Context) (T, error)) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		data, err := get(r.Context())
		respond(w, data, err)
	}
}

func respond(w http.ResponseWriter, data any, err error) {
	if errors.Is(err, sql.ErrNoRows) {
		writeJSON(w, http.StatusNotFound, map[string]string{"error": "not found"})
		return
	}
	if err != nil {
		writeJSON(w, http.StatusServiceUnavailable, map[string]string{"error": "database unavailable"})
		return
	}
	writeJSON(w, http.StatusOK, data)
}

func writeJSON(w http.ResponseWriter, status int, data any) {
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	json.NewEncoder(w).Encode(data)
}

const releaseLimit = 10

func (s *server) releases(w http.ResponseWriter, r *http.Request) {
	limit := releaseLimit
	if raw := r.URL.Query().Get("limit"); raw != "" {
		n, err := strconv.Atoi(raw)
		if err != nil || n < 1 || n > 100 {
			writeJSON(w, http.StatusBadRequest, map[string]string{"error": "limit must be 1..100"})
			return
		}
		limit = n
	}
	releases, err := s.store.ListReleases(r.Context(), limit)
	respond(w, releases, err)
}

type runtimeInfo struct {
	db.Health
	OK         bool    `json:"ok"`
	MemUsedMB  float64 `json:"memUsedMb"`
	MemLimitMB int     `json:"memLimitMb"`
	UptimeSec  int64   `json:"uptimeSec"`
}

func (s *server) runtime(ctx context.Context) (runtimeInfo, error) {
	health, err := s.store.DB.Ping(ctx)
	if err != nil {
		return runtimeInfo{}, err
	}
	var mem runtime.MemStats
	runtime.ReadMemStats(&mem)
	return runtimeInfo{
		Health: health, OK: true,
		MemUsedMB:  float64(mem.Alloc) / (1 << 20),
		MemLimitMB: s.memLimitMB,
		UptimeSec:  int64(time.Since(s.started) / time.Second),
	}, nil
}

type overview struct {
	Build    buildInfo       `json:"build"`
	Runtime  runtimeInfo     `json:"runtime"`
	Posts    []store.Post    `json:"posts"`
	Scripts  []store.Script  `json:"scripts"`
	Repos    []store.Repo    `json:"repos"`
	Releases []store.Release `json:"releases"`
}

func (s *server) overview(ctx context.Context) (overview, error) {
	out := overview{Build: s.build}
	var err error
	out.Runtime, err = s.runtime(ctx)
	if err != nil {
		return out, err
	}
	out.Posts, err = s.store.ListPosts(ctx)
	if err != nil {
		return out, err
	}
	out.Scripts, err = s.store.ListScripts(ctx)
	if err != nil {
		return out, err
	}
	out.Repos, err = s.store.ListRepos(ctx)
	if err != nil {
		return out, err
	}
	out.Releases, err = s.store.ListReleases(ctx, releaseLimit)
	return out, err
}
