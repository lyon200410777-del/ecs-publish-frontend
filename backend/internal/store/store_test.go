package store

import (
	"path/filepath"
	"testing"

	"ecs-showcase/internal/db"
)

func newStore(t *testing.T) Store {
	t.Helper()
	h, err := db.Open(t.Context(), filepath.Join(t.TempDir(), "store.db"))
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { h.Close() })
	return Store{DB: h}
}

func TestRecordRelease(t *testing.T) {
	s := newStore(t)
	ctx := t.Context()
	for _, release := range []Release{
		{Version: "1", Status: "live"},
		{Version: "2", Status: "live", ImageDigest: "sha256:abc", DurationSec: 4, Note: "deployed"},
		{Version: "3", Status: "failed"},
		{Version: "4", Status: "rolled_back"},
	} {
		if err := s.RecordRelease(ctx, release); err != nil {
			t.Fatal(err)
		}
	}
	if err := s.RecordRelease(ctx, Release{Version: "5", Status: "live", DurationSec: -1}); err == nil {
		t.Fatal("invalid release accepted")
	}
	if err := s.RecordRelease(ctx, Release{Version: "5", Status: "live", Note: "key=ghp_example"}); err == nil {
		t.Fatal("accepted sensitive release note")
	}
	list, err := s.ListReleases(ctx, 10)
	if err != nil || len(list) != 4 {
		t.Fatalf("releases = %+v, %v", list, err)
	}
	for i, status := range []string{"rolled_back", "failed", "live", "ok"} {
		if list[i].Status != status || list[i].ID != int64(4-i) {
			t.Errorf("release[%d] = %+v", i, list[i])
		}
	}
	live := list[2]
	if live.DurationSec != 4 || live.ImageDigest != "sha256:abc" || live.Note != "deployed" || live.DeployedAt == "" {
		t.Errorf("release fields = %+v", live)
	}
	short, err := s.ListReleases(ctx, 1)
	if err != nil || len(short) != 1 || short[0].Version != "4" {
		t.Fatalf("latest release = %+v, %v", short, err)
	}
}

func TestOrderingAndPrivateRedaction(t *testing.T) {
	s := newStore(t)
	ctx := t.Context()
	const seed = `INSERT INTO posts VALUES
        ('a', 10, '', '', '2026-12-01', '', '', '', 0, '', '[]', ''),
        ('b', 10, '', '', '2026-12-02', '', '', '', 0, '', '[]', ''),
        ('c', 11, '', '', '2026-11-01', '', '', '', 0, '', '[]', '');
        PRAGMA ignore_check_constraints=ON;
        INSERT INTO repos VALUES
        ('hidden', 20, '', '', 'private', 'https://private.example.com', '', '', '', ''),
        ('visible', 30, '', '', 'public', 'https://example.com', '', '', '', '');
        PRAGMA ignore_check_constraints=OFF;`
	if _, err := s.DB.Write.ExecContext(ctx, seed); err != nil {
		t.Fatal(err)
	}
	posts, err := s.ListPosts(ctx)
	if err != nil || len(posts) != 3 || posts[0].Slug != "c" || posts[1].Slug != "b" {
		t.Fatalf("posts = %+v, %v", posts, err)
	}
	repos, err := s.ListRepos(ctx)
	if err != nil || len(repos) != 2 || repos[0].PublicURL != "https://example.com" || repos[1].PublicURL != "" {
		t.Fatalf("repos = %+v, %v", repos, err)
	}
}
