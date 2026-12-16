package syncer

import (
	"bytes"
	"crypto/sha256"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"io/fs"
	"os"
	"path/filepath"
	"strings"
	"time"

	"ecs-showcase/internal/sanitize"
	"ecs-showcase/internal/store"
)

type post struct {
	Slug            string          `json:"slug"`
	DisplayWeight   int             `json:"display_weight"`
	CoverKey        string          `json:"cover_key"`
	PillClass       string          `json:"pill_class"`
	PublishedAt     string          `json:"published_at"`
	ReadTime        string          `json:"read_time"`
	Title           string          `json:"title"`
	Excerpt         string          `json:"excerpt"`
	IncludeTopology bool            `json:"include_topology"`
	ScriptSlug      string          `json:"script_slug"`
	Sections        []store.Section `json:"sections"`
}

type script struct {
	Slug          string `json:"slug"`
	DisplayWeight int    `json:"display_weight"`
	Tagline       string `json:"tagline"`
	Flow          string `json:"flow"`
	SourcePath    string `json:"source_path"`
	File          string `json:"file"`
	content       string
	lineCount     int
	sha256        string
}

type repo struct {
	Name          string `json:"name"`
	DisplayWeight int    `json:"display_weight"`
	Language      string `json:"language"`
	PillClass     string `json:"pill_class"`
	Visibility    string `json:"visibility"`
	PublicURL     string `json:"public_url"`
	Role          string `json:"role"`
	Description   string `json:"description"`
	Architecture  string `json:"architecture"`
}

type content struct {
	posts   []post
	scripts []script
	repos   []repo
}

func ValidateDir(contentDir string) error {
	_, err := load(contentDir)
	return err
}

func load(dir string) (content, error) {
	root, err := os.OpenRoot(dir)
	if err != nil {
		return content{}, err
	}
	defer root.Close()
	var c content
	if err := readJSON(root.FS(), "posts.json", &c.posts); err != nil {
		return c, err
	}
	if err := readJSON(root.FS(), "scripts.json", &c.scripts); err != nil {
		return c, err
	}
	if err := readJSON(root.FS(), "repos.json", &c.repos); err != nil {
		return c, err
	}
	if err := c.validate(); err != nil {
		return c, err
	}
	for i := range c.scripts {
		if err := c.scripts[i].loadFile(root.FS()); err != nil {
			return c, fmt.Errorf("scripts.json[%d]: %w", i, err)
		}
	}
	return c, nil
}

func readJSON[T any](dir fs.FS, name string, rows *[]T) error {
	data, err := fs.ReadFile(dir, name)
	if err != nil {
		return err
	}
	if err := json.Unmarshal(data, rows); err != nil {
		return fmt.Errorf("%s: %w", name, err)
	}
	if *rows == nil {
		return fmt.Errorf("%s: expected an array", name)
	}
	// 逐个检查解码后的字符串，避免用 JSON 的 Unicode 转义绕过脱敏。
	decoder := json.NewDecoder(bytes.NewReader(data))
	for {
		token, err := decoder.Token()
		if err == io.EOF {
			return nil
		}
		if err != nil {
			return fmt.Errorf("%s: %w", name, err)
		}
		text, ok := token.(string)
		if !ok {
			continue
		}
		if err := sanitize.Check(text); err != nil {
			return fmt.Errorf("%s at byte %d: %w", name, decoder.InputOffset(), err)
		}
	}
}

func checkEntry(seen map[string]bool, key string, weight int) error {
	if strings.TrimSpace(key) == "" || seen[key] {
		return errors.New("empty or duplicate key")
	}
	if weight < 1 || weight > 100 {
		return errors.New("display_weight must be 1..100")
	}
	seen[key] = true
	return nil
}

func (c content) validate() error {
	scripts := make(map[string]bool)
	for i, s := range c.scripts {
		if err := checkEntry(scripts, s.Slug, s.DisplayWeight); err != nil {
			return fmt.Errorf("scripts.json[%d]: %w", i, err)
		}
	}
	posts := make(map[string]bool)
	for i, p := range c.posts {
		if err := checkEntry(posts, p.Slug, p.DisplayWeight); err != nil {
			return fmt.Errorf("posts.json[%d]: %w", i, err)
		}
		if _, err := time.Parse(time.DateOnly, p.PublishedAt); err != nil {
			return fmt.Errorf("posts.json[%d]: invalid published_at", i)
		}
		if p.Title == "" || p.Sections == nil {
			return fmt.Errorf("posts.json[%d]: missing title or sections", i)
		}
		if p.ScriptSlug != "" && !scripts[p.ScriptSlug] {
			return fmt.Errorf("posts.json[%d]: unknown script_slug", i)
		}
	}
	repos := make(map[string]bool)
	for i, r := range c.repos {
		if err := checkEntry(repos, r.Name, r.DisplayWeight); err != nil {
			return fmt.Errorf("repos.json[%d]: %w", i, err)
		}
		if r.Visibility != "public" && r.Visibility != "private" {
			return fmt.Errorf("repos.json[%d]: invalid visibility", i)
		}
		if r.Visibility == "private" && r.PublicURL != "" {
			return fmt.Errorf("repos.json[%d]: private repo has public_url", i)
		}
	}
	return nil
}

func (s *script) loadFile(dir fs.FS) error {
	// 同时拦截两种路径分隔符，确保 CI 和生产机对文件名的判断一致。
	invalidName := s.File == "." || !filepath.IsLocal(s.File) || strings.ContainsAny(s.File, "/\\:")
	if invalidName {
		return errors.New("file must be a basename")
	}
	data, err := fs.ReadFile(dir, "scripts/"+s.File)
	if err != nil {
		return err
	}
	s.content = string(data)
	if err := sanitize.Check(s.content); err != nil {
		return fmt.Errorf("%s: %w", s.File, err)
	}
	s.sha256 = fmt.Sprintf("%x", sha256.Sum256(data))
	s.lineCount = bytes.Count(data, []byte("\n"))
	if len(data) > 0 && data[len(data)-1] != '\n' {
		s.lineCount++
	}
	return nil
}
