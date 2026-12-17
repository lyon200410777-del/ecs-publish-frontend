# 最终全栈架构蓝图（Vue 3 + Spring Boot 3 + MySQL 8）

> **定位**：面向 2C2G 阿里云 ECS 的「全而轻」全容器化个人技术展示与运维博客。
> - 旧版 Go + SQLite 已归档于 Tag `archive-go-sqlite-v1.0.0`（commit `b751b49`），本架构起版本定为 **`2.0.0`**。
> - **实现分工**：Antigravity 负责架构契约、派单与验收；**全部代码由 Astra (`gpt-6.3-astra`) 实现**。
> - **演进边界**：Redis、MySQL 慢查询、HikariCP 连接池调优**现阶段不做**，仅在代码层保留干净接口与配置口子。

---

## 一、容器化拓扑（2C2G ECS）

```mermaid
flowchart LR
  subgraph CI["海外 CI / 构建"]
    GH["GitHub Monorepo\necs-publish-frontend"] --> ACT["Actions CI 门禁\n单测 · 真实 MySQL 冒烟"]
    GH --> ACRB["ACR 构建机（海外加速）\n单 Dockerfile 三阶段"]
  end

  subgraph CN["阿里云国内 · 零跨境 CD"]
    ACRB --> ACR["阿里云 ACR\nhejingyuecs/ecs0001:$version"]
    ACR --> CD["国内 CD\ndeploy.sh · VPC 内网拉取"]
    subgraph ECS["ECS 2C2G（建议 +2G Swap）"]
      NGX["宿主机 Nginx + Certbot\n80/443 TLS 终结"] --> APP["app 容器（576m）\nSpring Boot 3 + Vue 3 dist\n127.0.0.1:8080 · UID 10001"]
      CD --> APP
      APP --> UP["宿主机卷\n./data/uploads"]
      APP --> DB["mysql 容器（512m）\nMySQL 8.0 · 仅内网\n./data/mysql"]
      DB --> BAK["backup-mysql.sh\nmysqldump 7天轮转"]
    end
    APP -. "探针失败仅回退 app 镜像\n绝不回滚 MySQL" .-> CD
  end
```

### 容器与资源配置

| 容器 / 层 | 镜像 | 网络 | 内存硬限额 | 说明 |
| :--- | :--- | :--- | :--- | :--- |
| `app` | `hejingyuecs/ecs0001:<tag>`（`temurin:21-jre-alpine`） | `127.0.0.1:8080:8080` | `576m` | 单 JAR 内嵌 Vue 3 `dist/`；JVM `-Xms128m -Xmx256m -XX:MaxMetaspaceSize=128m -XX:+UseSerialGC`；非 root `10001` |
| `mysql` | `mysql:8.0` | 仅 Docker 内网（不暴露公网端口） | `512m` | 挂载 `./data/mysql` 与 `deploy/mysql/my.cnf`（仅设 `utf8mb4` 与防 OOM 底线：`innodb_buffer_pool_size=256M`、`performance_schema=OFF`） |
| 宿主机 Nginx | 既有环境 | `80 / 443` | 宿主机 | 沿用现有 Certbot TLS，反代 `http://127.0.0.1:8080`，放开 `client_max_body_size 10m` |

> [!TIP]
> 继续保持 **1 个根 `/Dockerfile`、1 个 ACR 仓库（`hejingyuecs/ecs0001`）**，现有 GitHub Webhook 与 `release-v$version -> $version` 规则无需改动。发版时**只更新 `app` 容器，绝不碰 `mysql` 容器与数据卷**。

---

## 二、后端设计（`backend/`）

### 1. 技术栈（精简无臃肿）
- **Java 21 LTS + Spring Boot 3.4 + Maven Wrapper（`mvnw` / `mvnw.cmd`）**
- 仅引入刚需依赖：
  - `spring-boot-starter-web`、`spring-boot-starter-validation`
  - `mybatis-spring-boot-starter`（SQL 收敛在独立 XML，透明可控）
  - `flyway-core`、`flyway-mysql`、`mysql-connector-j`
  - `spring-security-crypto`（**仅复用 `BCryptPasswordEncoder`**，不引入整套重型 Spring Security 过滤器链）

### 2. 代码分层与代码级优化
- **分层**：`controller` → `service` → `mapper`（XML） / `entity` / `dto` / `vo` / `security` / `config`。
  - `entity` 绝不直接序列化出接口，由 `vo` 显式隔离敏感字段（密码哈希、私库 URL）。
  - 统一 `ApiResponse<T>`（`code / message / data / timestamp`）与 `@RestControllerAdvice` 全局异常处理（对外不泄露 SQL 或堆栈）。
- **SQL 与事务规范**：
  - 禁止 `SELECT *`；文章/脚本列表只查卡片字段，不拉取 `content_md` / 脚本正文。
  - 无 N+1 查询；`overview` 在 Service 层分别查询后组装。
  - 浏览量采用原子更新：`UPDATE posts SET view_count = view_count + 1 WHERE slug = ? AND status = 'PUBLISHED'`。
  - 多步写操作（如发布状态 `live → ok` 切换、文章保存 + 写审计日志）统一包裹在 `@Transactional` 中。
- **数据所有权**：`ContentSeedRunner` 仅在各表**为空时**导入一次 `content/` 演示数据，之后 MySQL 是唯一真相源，重启/发版绝不覆盖后台改动。

### 3. MySQL 表结构（Flyway `V1__init.sql`，`InnoDB` + `utf8mb4_0900_ai_ci`）

| 表名 | 核心字段与索引 |
| :--- | :--- |
| `posts` | `id`, `slug (UNIQUE)`, `title`, `excerpt`, `content_md (MEDIUMTEXT)`, `cover_key`, `pill_class`, `status (DRAFT/PUBLISHED)`, `display_weight (1..100)`, `include_topology`, `script_slug`, `view_count`, `published_at`, `created_at`, `updated_at`；联合索引 `(status, display_weight DESC, published_at DESC)` |
| `scripts` | `id`, `slug (UNIQUE)`, `display_weight`, `tagline`, `flow`, `source_path`, `content (MEDIUMTEXT)`, `line_count`, `sha256`, `enabled`, `created_at`, `updated_at` |
| `repos` | `id`, `name (UNIQUE)`, `display_weight`, `language`, `pill_class`, `visibility (public/private)`, `public_url`（`CHECK (visibility = 'public' OR public_url = '')`）, `role`, `description`, `architecture`, `enabled`, `created_at`, `updated_at` |
| `releases` | `id`, `version`, `image_digest`, `status (live/ok/rolled_back/failed)`, `duration_sec`, `note`, `deployed_at` |
| `admin_users` | `id`, `username (UNIQUE)`, `password_hash`, `created_at`, `updated_at`（首次空表时由 `APP_ADMIN_USERNAME` + `APP_ADMIN_PASSWORD_HASH` 初始化） |
| `admin_sessions` | `token_hash (PK, SHA-256)`, `user_id (FK)`, `ip`, `user_agent`, `expires_at`, `created_at`（库里绝不存明文 Session Token） |
| `audit_logs` | `id`, `user_id`, `action`, `target_type`, `target_key`, `summary`, `ip`, `created_at` |

### 4. 核心 API 契约

- **公开展示接口（无需登录，全部只读）**
  - `GET /healthz`（`ok\n`）、`GET /build-info.json`（仅 `version / repository / commit / buildTime / runtime`）、`GET /api/v1/readyz`（真实 MySQL ping + JVM 内存 + 运行时长）
  - `GET /api/v1/overview`（首屏聚合：build + runtime + 已发布文章摘要 + 启用脚本 + 启用仓库 + 最近 10 条发版）
  - `GET /api/v1/posts`（已发布文章摘要列表）、`GET /api/v1/posts/{slug}`（详情 + 原子累加 `view_count`）
  - `GET /api/v1/scripts`、`GET /api/v1/repos`、`GET /api/v1/releases?limit=1..100`
  - `GET /uploads/**`（静态图片，`nosniff` + `immutable` 缓存）
- **管理员后台接口（`/api/v1/admin/**`，需 Cookie 登录 + 同源 `Origin` 校验 + 写操作记审计日志）**
  - `POST /api/v1/admin/login`（限流）、`POST /api/v1/admin/logout`、`GET /api/v1/admin/me`、`PUT /api/v1/admin/password`
  - `GET /api/v1/admin/dashboard`（统计 + 实时状态 + 最近审计日志）
  - `GET / POST /api/v1/admin/posts`、`GET / PUT / DELETE /api/v1/admin/posts/{id}`
  - `GET / POST / PUT / DELETE /api/v1/admin/scripts[/{id}]`
  - `GET / POST / PUT / DELETE /api/v1/admin/repos[/{id}]`
  - `POST /api/v1/admin/uploads`（图片白名单 `png/jpg/webp/gif` + 魔数校验 + ≤5MB + UUID 重命名）
  - `GET /api/v1/admin/releases`、`GET /api/v1/admin/audit-logs`
  - `GET /api/v1/admin/sessions`、`DELETE /api/v1/admin/sessions/{id}`
- **内部运维接口（供 `deploy.sh` 调用，避免容器内重复拉起第二个 JVM）**
  - `POST /api/v1/internal/releases`（常量时间校验 `X-Deploy-Token` 与 `APP_DEPLOY_TOKEN`，未配置时默认关闭）
- **安全与脱敏**
  - `ContentSanitizer` 沿用拦截规则（私钥头、Token 前缀、非占位邮箱、公网 IPv4），覆盖文章/脚本/仓库/发布备注，日志绝不打印原文。
  - 统一响应头：`nosniff`、`X-Frame-Options: DENY`、`Referrer-Policy`、严格同源 `CSP`（`img-src 'self' data:`）。

### 5. 预留扩展口子（现阶段不做优化）

| 方向 | 现阶段实现 | 后续演进方式 |
| :--- | :--- | :--- |
| Redis | `SessionStore`（MySQL）、`RateLimiter`（内存）、`spring.cache.type=none` | 引入 `spring-boot-starter-data-redis` 并替换对应实现/配置，不改业务层 |
| 慢查询 | SQL 集中于命名规范的 MyBatis XML，保留 `deploy/mysql/my.cnf` 挂载 | 在 `my.cnf` 打开慢查询日志即可对照 XML 做 `EXPLAIN` |
| 连接池 | Spring Boot 默认 HikariCP，不在代码硬编码参数 | 仅通过环境变量/配置覆盖 `spring.datasource.hikari.*` |

---

## 三、前端设计（`frontend/`）

1. **客户端展示页**（100% 沿用已定稿的深浅色主题、左侧栏、4 个互斥模块、权重 Bento、通栏宽模式与无 `少/多` 图例）：
   - 文章详情改为按需拉取 `/api/v1/posts/{slug}`，使用**零 `v-html` 纯数据 Markdown 渲染器**并展示真实 `viewCount`。
   - 左侧监控展示真实 JVM 内存与 MySQL 探测延迟。
   - `TopologyDiagram.vue` 同步更新为 `宿主机 Nginx → Spring Boot + Vue 3 → MySQL 8.0` 架构。
2. **管理员后台 `/admin`（路由懒加载，访客首屏不下载）**：
   - 登录页（未登录/401 自动跳转，复用站点视觉变量）。
   - **概览**：数据统计 + JVM/MySQL 状态 + 最近操作审计。
   - **文章管理**：草稿/已发布筛选、权重调整、上下线、删除 + **Markdown 分栏实时编辑器**（支持粘贴/拖拽传图、封面/拓扑/脚本关联、一键导出 Markdown）。
   - **脚本管理**：在线 CRUD（后端脱敏拦截即时提示）。
   - **仓库管理**：在线 CRUD（选 `private` 自动清空外链）。
   - **运维与安全**：发布流水、审计日志、在线会话踢下线、修改管理员密码。

---

## 四、分阶段派单计划（全部交由 Astra 实现）

1. **Task 1 — Java 后端 + MySQL/Flyway**：替换 `backend/` 为 Java 21 + Spring Boot 3.4 + MyBatis + Flyway，完成 7 表迁移、种子器、脱敏器、公开/后台/内部接口、图片上传、密码哈希 CLI 与单元测试/集成测试。
2. **Task 2 — Vue 3 前台适配 + `/admin` 后台**：更新 `frontend/` 对接新 API（含 Markdown 零 `v-html` 渲染与更新拓扑图），新增懒加载 `/admin` 完整后台，通过 `typecheck` / `test` / `build`。
3. **Task 3 — Dockerfile + Compose + 运维脚本 + CI**：升级根 `/Dockerfile`（3 阶段）、`deploy/`（`docker-compose.yml`、`mysql/my.cnf`、`deploy.sh`、`rollback.sh`、`backup-mysql.sh`、`restore-mysql.sh`、`nginx-host.conf.example`）、`VERSION` → `2.0.0`、`scripts/check-ops.mjs`、`.github/workflows/ci.yml`（含真实 MySQL 8.0 容器全栈冒烟）。
