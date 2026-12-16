package syncer

import (
	"context"
	"database/sql"
	"encoding/json"
	"fmt"

	"ecs-showcase/internal/db"
)

func Sync(ctx context.Context, handles *db.Handles, contentDir, appVersion string) error {
	// 先加载并校验全部文件，避免读盘时占用唯一的写连接。
	c, err := load(contentDir)
	if err != nil {
		return err
	}
	tx, err := handles.Write.BeginTx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()

	for _, p := range c.posts {
		if err := p.upsert(ctx, tx); err != nil {
			return fmt.Errorf("post %s: %w", p.Slug, err)
		}
	}
	for _, s := range c.scripts {
		if err := s.upsert(ctx, tx); err != nil {
			return fmt.Errorf("script %s: %w", s.Slug, err)
		}
	}
	for _, r := range c.repos {
		if err := r.upsert(ctx, tx); err != nil {
			return fmt.Errorf("repo %s: %w", r.Name, err)
		}
	}

	// 发布历史独立于声明式内容，重启或回滚镜像都不能覆盖已有记录。
	const seed = `INSERT INTO releases(version, status)
        SELECT ?, 'live' WHERE NOT EXISTS (SELECT 1 FROM releases)`
	if _, err := tx.ExecContext(ctx, seed, appVersion); err != nil {
		return fmt.Errorf("initial release: %w", err)
	}
	return tx.Commit()
}

func (p post) upsert(ctx context.Context, tx *sql.Tx) error {
	const query = `INSERT INTO posts(slug, display_weight, cover_key, pill_class, published_at,
        read_time, title, excerpt, include_topology, script_slug, sections_json)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT(slug) DO UPDATE SET
        display_weight=excluded.display_weight, cover_key=excluded.cover_key, pill_class=excluded.pill_class,
        published_at=excluded.published_at, read_time=excluded.read_time, title=excluded.title,
        excerpt=excluded.excerpt, include_topology=excluded.include_topology,
        script_slug=excluded.script_slug, sections_json=excluded.sections_json, updated_at=excluded.updated_at`
	sections, err := json.Marshal(p.Sections)
	if err != nil {
		return err
	}
	_, err = tx.ExecContext(ctx, query, p.Slug, p.DisplayWeight, p.CoverKey, p.PillClass, p.PublishedAt,
		p.ReadTime, p.Title, p.Excerpt, p.IncludeTopology, p.ScriptSlug, string(sections))
	return err
}

func (s script) upsert(ctx context.Context, tx *sql.Tx) error {
	const query = `INSERT INTO scripts(slug, display_weight, tagline, flow, source_path, content, line_count, sha256)
        VALUES (?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT(slug) DO UPDATE SET
        display_weight=excluded.display_weight, tagline=excluded.tagline, flow=excluded.flow,
        source_path=excluded.source_path, content=excluded.content, line_count=excluded.line_count,
        sha256=excluded.sha256, updated_at=excluded.updated_at`
	_, err := tx.ExecContext(ctx, query, s.Slug, s.DisplayWeight, s.Tagline, s.Flow,
		s.SourcePath, s.content, s.lineCount, s.sha256)
	return err
}

func (r repo) upsert(ctx context.Context, tx *sql.Tx) error {
	const query = `INSERT INTO repos(name, display_weight, language, pill_class, visibility, public_url,
        role, description, architecture) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
        ON CONFLICT(name) DO UPDATE SET
        display_weight=excluded.display_weight, language=excluded.language, pill_class=excluded.pill_class,
        visibility=excluded.visibility, public_url=excluded.public_url, role=excluded.role,
        description=excluded.description, architecture=excluded.architecture, updated_at=excluded.updated_at`
	_, err := tx.ExecContext(ctx, query, r.Name, r.DisplayWeight, r.Language, r.PillClass, r.Visibility,
		r.PublicURL, r.Role, r.Description, r.Architecture)
	return err
}
