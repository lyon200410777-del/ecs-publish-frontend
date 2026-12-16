CREATE TABLE posts (
    slug TEXT PRIMARY KEY NOT NULL,
    display_weight INTEGER NOT NULL CHECK (display_weight BETWEEN 1 AND 100),
    cover_key TEXT NOT NULL,
    pill_class TEXT NOT NULL,
    published_at TEXT NOT NULL,
    read_time TEXT NOT NULL,
    title TEXT NOT NULL,
    excerpt TEXT NOT NULL,
    include_topology INTEGER NOT NULL CHECK (include_topology IN (0, 1)),
    script_slug TEXT NOT NULL DEFAULT '',
    sections_json TEXT NOT NULL CHECK (json_valid(sections_json)),
    updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now'))
) STRICT;

CREATE TABLE scripts (
    slug TEXT PRIMARY KEY NOT NULL,
    display_weight INTEGER NOT NULL CHECK (display_weight BETWEEN 1 AND 100),
    tagline TEXT NOT NULL,
    flow TEXT NOT NULL,
    source_path TEXT NOT NULL,
    content TEXT NOT NULL,
    line_count INTEGER NOT NULL,
    sha256 TEXT NOT NULL,
    updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now'))
) STRICT;

CREATE TABLE repos (
    name TEXT PRIMARY KEY NOT NULL,
    display_weight INTEGER NOT NULL CHECK (display_weight BETWEEN 1 AND 100),
    language TEXT NOT NULL,
    pill_class TEXT NOT NULL,
    visibility TEXT NOT NULL CHECK (visibility IN ('public', 'private')),
    -- 即使绕过同步程序直接写库，也不能保存私有仓库的链接。
    public_url TEXT NOT NULL DEFAULT '' CHECK (visibility = 'public' OR public_url = ''),
    role TEXT NOT NULL,
    description TEXT NOT NULL,
    architecture TEXT NOT NULL,
    updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now'))
) STRICT;

CREATE TABLE releases (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    version TEXT NOT NULL CHECK (length(trim(version)) > 0),
    image_digest TEXT NOT NULL DEFAULT '',
    status TEXT NOT NULL CHECK (status IN ('live', 'ok', 'rolled_back', 'failed')),
    duration_sec INTEGER NOT NULL DEFAULT 0 CHECK (duration_sec >= 0),
    note TEXT NOT NULL DEFAULT '',
    deployed_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%SZ', 'now'))
) STRICT;
