package store

import (
	"context"
	"encoding/json"

	"ecs-showcase/internal/db"
)

type Store struct {
	DB *db.Handles
}

type Section struct {
	Heading   string   `json:"heading"`
	Paragraph string   `json:"paragraph,omitempty"`
	Bullets   []string `json:"bullets,omitempty"`
}

type Post struct {
	Slug            string    `json:"slug"`
	DisplayWeight   int       `json:"displayWeight"`
	CoverKey        string    `json:"coverKey"`
	PillClass       string    `json:"pillClass"`
	PublishedAt     string    `json:"publishedAt"`
	ReadTime        string    `json:"readTime"`
	Title           string    `json:"title"`
	Excerpt         string    `json:"excerpt"`
	IncludeTopology bool      `json:"includeTopology"`
	ScriptSlug      string    `json:"scriptSlug"`
	Sections        []Section `json:"sections"`
	UpdatedAt       string    `json:"updatedAt"`
}

type Script struct {
	Slug          string `json:"slug"`
	DisplayWeight int    `json:"displayWeight"`
	Tagline       string `json:"tagline"`
	Flow          string `json:"flow"`
	SourcePath    string `json:"sourcePath"`
	Content       string `json:"content"`
	LineCount     int    `json:"lineCount"`
	SHA256        string `json:"sha256"`
	UpdatedAt     string `json:"updatedAt"`
}

type Repo struct {
	Name          string `json:"name"`
	DisplayWeight int    `json:"displayWeight"`
	Language      string `json:"language"`
	PillClass     string `json:"pillClass"`
	Visibility    string `json:"visibility"`
	PublicURL     string `json:"publicUrl"`
	Role          string `json:"role"`
	Description   string `json:"description"`
	Architecture  string `json:"architecture"`
	UpdatedAt     string `json:"updatedAt"`
}

const selectPosts = `SELECT slug, display_weight, cover_key, pill_class, published_at, read_time,
    title, excerpt, include_topology, script_slug, sections_json, updated_at FROM posts`

func scanPost(row interface{ Scan(...any) error }) (Post, error) {
	var p Post
	var sections []byte
	err := row.Scan(&p.Slug, &p.DisplayWeight, &p.CoverKey, &p.PillClass, &p.PublishedAt,
		&p.ReadTime, &p.Title, &p.Excerpt, &p.IncludeTopology, &p.ScriptSlug, &sections, &p.UpdatedAt)
	if err != nil {
		return Post{}, err
	}
	if err := json.Unmarshal(sections, &p.Sections); err != nil {
		return Post{}, err
	}
	return p, nil
}

func (s Store) ListPosts(ctx context.Context) ([]Post, error) {
	rows, err := s.DB.Read.QueryContext(ctx, selectPosts+" ORDER BY display_weight DESC, published_at DESC, slug")
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	posts := []Post{}
	for rows.Next() {
		p, err := scanPost(rows)
		if err != nil {
			return nil, err
		}
		posts = append(posts, p)
	}
	return posts, rows.Err()
}

func (s Store) GetPost(ctx context.Context, slug string) (Post, error) {
	return scanPost(s.DB.Read.QueryRowContext(ctx, selectPosts+" WHERE slug = ?", slug))
}

func (s Store) ListScripts(ctx context.Context) ([]Script, error) {
	const query = `SELECT slug, display_weight, tagline, flow, source_path, content, line_count, sha256,
        updated_at FROM scripts ORDER BY display_weight DESC, slug`
	rows, err := s.DB.Read.QueryContext(ctx, query)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	scripts := []Script{}
	for rows.Next() {
		var v Script
		err := rows.Scan(&v.Slug, &v.DisplayWeight, &v.Tagline, &v.Flow, &v.SourcePath,
			&v.Content, &v.LineCount, &v.SHA256, &v.UpdatedAt)
		if err != nil {
			return nil, err
		}
		scripts = append(scripts, v)
	}
	return scripts, rows.Err()
}

func (s Store) ListRepos(ctx context.Context) ([]Repo, error) {
	// 即使旧库里有不符合 CHECK 的数据，也只向前端返回公开仓库的链接。
	const query = `SELECT name, display_weight, language, pill_class, visibility,
        CASE WHEN visibility = 'public' THEN public_url ELSE '' END, role, description, architecture,
        updated_at FROM repos ORDER BY display_weight DESC, name`
	rows, err := s.DB.Read.QueryContext(ctx, query)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	repos := []Repo{}
	for rows.Next() {
		var r Repo
		err := rows.Scan(&r.Name, &r.DisplayWeight, &r.Language, &r.PillClass, &r.Visibility,
			&r.PublicURL, &r.Role, &r.Description, &r.Architecture, &r.UpdatedAt)
		if err != nil {
			return nil, err
		}
		repos = append(repos, r)
	}
	return repos, rows.Err()
}
