# ECS Showcase 后端

需要 JDK 21。以下命令在 `backend/` 执行。Windows 使用 `.\mvnw.cmd`，Linux 可用 `sh mvnw`。

```powershell
.\mvnw.cmd test
.\mvnw.cmd -DskipTests package
java -jar target/app.jar --hash-password
java -jar target/app.jar
```

Maven 从仓库根目录读取 `VERSION`、`content/`，把已有的 `frontend/dist/` 放入 JAR 的 `static/`。打包完整站点前需先构建前端。测试使用独立的静态页面和内存 H2，直接执行生产用的 Flyway 迁移。

## 运行配置

| 环境变量 | 用途和默认行为 |
| --- | --- |
| `APP_DB_URL`、`APP_DB_USERNAME`、`APP_DB_PASSWORD` | 连接已创建的 MySQL 8 数据库，默认使用本机 3306、库名和用户名 `showcase`。也可使用标准 `SPRING_DATASOURCE_*` 配置 |
| `APP_ADMIN_USERNAME`、`APP_ADMIN_PASSWORD_HASH` | 仅在用户表为空时初始化管理员。两项均未配置时跳过初始化。哈希命令从标准输入或 `APP_PASSWORD_INPUT` 读取密码，仅输出 BCrypt 哈希 |
| `APP_ORIGIN` | 外部站点的完整源，如 `https://example.org`，末尾不加斜杠。未设置时按请求推导。Nginx 终止 TLS 时可显式设置为 HTTPS 源以启用 Secure Cookie |
| `APP_DEPLOY_TOKEN` | 内部发版请求通过 `X-Deploy-Token` 携带。未配置时该接口返回 404 |
| `APP_UPLOAD_DIR` | 图片目录，默认 `./uploads`。容器中应指向持久卷 |
| `APP_VERSION`、`ACR_REPOSITORY`、`APP_COMMIT`、`APP_BUILD_TIME` | 默认使用根版本文件、`hejingyuecs/ecs0001`、`unknown` 和 Maven 构建时间 |

每个内容表只在空表时导入对应样例。首条发版以当前版本初始化为 `live`。清空某张内容表后重启会重新导入该表的样例。

## 前端对接

`/healthz` 返回纯文本 `ok\n`。`/build-info.json` 只返回 `version, repository, commit, buildTime, runtime`。所有 `/api/v1` 业务接口返回 `{code, message, data, timestamp}`，成功码为 0，错误码与 HTTP 状态一致。时间字段使用 ISO 8601 UTC。

| 响应或输入 | 字段约定 |
| --- | --- |
| `readyz` 和概览的 `runtime` | `ok, latencyMs, memUsedMb, memLimitMb, uptimeSec`，延迟来自 SQL 探测，内存为 JVM 堆使用量和上限 |
| `overview` | `build, runtime, posts, scripts, repos, releases`，发版最多 10 条 |
| 文章 | `id, slug, title, excerpt, coverKey, pillClass, status, displayWeight, includeTopology, scriptSlug, viewCount, publishedAt, createdAt, updatedAt`。详情和写入使用 `contentMd`。状态为 `DRAFT` 或 `PUBLISHED`。后台列表支持 `?status=` 筛选 |
| 脚本 | `id, slug, displayWeight, tagline, flow, sourcePath, lineCount, sha256, enabled, createdAt, updatedAt`。后台详情和写入使用 `content`，后端计算行数和摘要 |
| 公开脚本详情 | `GET /api/v1/scripts/{slug}` 返回已启用脚本的详情，含 `content`。脚本未启用或不存在时返回 404。`GET /api/v1/scripts` 列表不含正文 |
| 仓库 | `id, name, displayWeight, language, pillClass, visibility, publicUrl, role, description, architecture, enabled, createdAt, updatedAt`。私库的 `publicUrl` 必须为空 |
| 发版 | 内部写入 `version, imageDigest, status, durationSec, note`，列表另含 `id, deployedAt`。状态为 `live, ok, rolled_back, failed` |
| 后台 | 登录提交 `username, password`，登录与 `me` 返回 `id, username`。改密提交 `currentPassword, newPassword`，成功后全部会话失效。会话列表只返回 `id, ip, userAgent, createdAt, expiresAt, current` |
| 仪表盘 | `stats, runtime, auditLogs`，其中 `stats` 为 `posts, publishedPosts, views, scripts, repos, releases` |
| 图片 | 以 multipart 字段 `file` 上传，返回 `{url}`，限制为 5 MiB |

后台写请求包括登录均需同源 `Origin`。同源读取允许浏览器省略该头。会话 Cookie 为 `admin_session`，有效期 12 小时。单个来源 IP 在每个 5 分钟窗口允许尝试登录 5 次，成功后清零。
