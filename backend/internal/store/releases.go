package store

import (
	"context"
	"fmt"

	"ecs-showcase/internal/sanitize"
)

type Release struct {
	ID          int64  `json:"id"`
	Version     string `json:"version"`
	ImageDigest string `json:"imageDigest"`
	Status      string `json:"status"`
	DurationSec int    `json:"durationSec"`
	Note        string `json:"note"`
	DeployedAt  string `json:"deployedAt"`
}

func (s Store) ListReleases(ctx context.Context, limit int) ([]Release, error) {
	const query = `SELECT id, version, image_digest, status, duration_sec, note, deployed_at
        FROM releases ORDER BY id DESC LIMIT ?`
	rows, err := s.DB.Read.QueryContext(ctx, query, limit)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	releases := []Release{}
	for rows.Next() {
		var r Release
		err := rows.Scan(&r.ID, &r.Version, &r.ImageDigest, &r.Status, &r.DurationSec, &r.Note, &r.DeployedAt)
		if err != nil {
			return nil, err
		}
		releases = append(releases, r)
	}
	return releases, rows.Err()
}

func (s Store) RecordRelease(ctx context.Context, r Release) error {
	// 发布备注会直接出现在公开接口中，也必须通过内容脱敏检查。
	if err := sanitize.Check(r.Note); err != nil {
		return fmt.Errorf("release note: %w", err)
	}
	tx, err := s.DB.Write.BeginTx(ctx, nil)
	if err != nil {
		return err
	}
	defer tx.Rollback()

	// 旧版本降为 ok 和新版本上线必须同时提交，插入失败时仍保留原 live。
	if r.Status == "live" {
		if _, err := tx.ExecContext(ctx, "UPDATE releases SET status='ok' WHERE status='live'"); err != nil {
			return err
		}
	}
	const insert = `INSERT INTO releases(version, image_digest, status, duration_sec, note)
        VALUES (?, ?, ?, ?, ?)`
	if _, err := tx.ExecContext(ctx, insert, r.Version, r.ImageDigest, r.Status, r.DurationSec, r.Note); err != nil {
		return err
	}
	return tx.Commit()
}
