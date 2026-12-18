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

| 配置项 | 用途和默认行为 |
| --- | --- |
| `APP_DB_URL`、`APP_DB_USERNAME`、`APP_DB_PASSWORD` | 连接已创建的 MySQL 8 数据库，默认使用本机 3306、库名和用户名 `showcase`。也可使用标准 `SPRING_DATASOURCE_*` 配置 |
| `APP_ADMIN_USERNAME`、`APP_ADMIN_PASSWORD_HASH` | 仅在用户表为空时初始化管理员，两项均未配置时跳过。BCrypt 成本须为 10 至 15。哈希命令从标准输入或 `APP_PASSWORD_INPUT` 读取密码，仅输出哈希 |
| `APP_ORIGIN`、`APP_REQUIRE_HTTPS_ORIGIN` | Compose 默认强制 HTTPS，须配置形如 `https://example.org` 的源，不带路径或尾斜杠。直接启动默认不强制，源留空时按请求推导 |
| `APP_TRUSTED_PROXIES` | Tomcat 可信直连代理的正则表达式，默认仅匹配 `127.0.0.1`、`::1`（含完整写法）和 `172.17.0.1`。单层 Nginx 须覆盖转发头。Compose 未传入该变量，网关不同时再显式传入实际地址的匹配规则 |
| `app.view-flush-ms`、`app.runtime-cache-ms` | Spring 配置项。浏览量默认每 30000 毫秒落库，成功的运行状态快照默认缓存 5000 毫秒，缓存时间设为 0 可关闭缓存 |
| `APP_DEPLOY_TOKEN` | 内部发版请求通过 `X-Deploy-Token` 携带。未配置时该接口返回 404 |
| `APP_UPLOAD_DIR` | 图片目录，默认 `./uploads`。容器中应指向持久卷 |
| `APP_VERSION`、`ACR_REPOSITORY`、`APP_COMMIT`、`APP_BUILD_TIME` | 默认使用根版本文件、`hejingyuecs/ecs0001`、`unknown` 和 Maven 构建时间 |

每个内容表只在空表时导入对应样例。首条发版以当前版本初始化为 `live`。清空某张内容表后重启会重新导入该表的样例。

V2 迁移按原始发布日期回填已发布文章。旧审计日志没有区分草稿与正式修改，历史编辑次数无法准确还原。V3 仅更新仍与旧版原文一致、未编辑过的四篇默认文章，保留链接、发布日期与浏览量。内容迁移不计入手动提交。

文章活跃度按北京时间统计本周及之前 11 周，从周一开始。正式发布、重新发布和有改动的已发布文章各计一次。保存草稿、重复保存相同内容、浏览和删除不增加次数。下线或删除不抹去历史记录。文章写入和当日计数在同一事务中提交。

部署时按 [Nginx 示例](../deploy/nginx-host.conf.example) 分三段配置。

1. 将五条限流和连接区指令放入 `http {}`。
2. 在公网 80 和 443 的 `server {}` 中拦截后台页面和管理接口。80 端口的拦截规则放在 `return 301` 前。
3. 公网 HTTPS 和独立管理端口共用 HTTPS 反代配置。独立管理端口保留原有的来源限制。若管理端口不是 443，切换 Nginx 前须将该端口写入 `APP_ORIGIN`。

先运行 `nginx -t` 再重载。内部发版接口由宿主机直连 `127.0.0.1:8080`。

## 前端对接

`/healthz` 返回纯文本 `ok\n`。`/build-info.json` 只返回 `version, repository, commit, buildTime, runtime`。所有 `/api/v1` 业务接口返回 `{code, message, data, timestamp}`，成功码为 0，错误码与 HTTP 状态一致。时间字段使用 ISO 8601 UTC。

| 响应或输入 | 字段约定 |
| --- | --- |
| `readyz` 和后台仪表盘的 `runtime` | `ok, latencyMs, memUsedMb, memLimitMb, uptimeSec`，延迟来自 SQL 探测，内存为 JVM 堆使用量和上限 |
| `overview` | `build, posts, scripts, repos, releases, postActivity`，发版最多 10 条。文章提交数据包含起始日 `start`、截止日 `through` 和有提交的日期列表 `days[{ activityDate, submissions }]` |
| 文章 | `id, slug, title, excerpt, coverKey, pillClass, status, displayWeight, includeTopology, scriptSlug, viewCount, publishedAt, createdAt, updatedAt`。详情和写入使用 `contentMd`。状态为 `DRAFT` 或 `PUBLISHED`。后台列表支持 `?status=` 筛选 |
| 脚本 | `id, slug, displayWeight, tagline, flow, sourcePath, lineCount, sha256, enabled, createdAt, updatedAt`。后台详情和写入使用 `content`，后端计算行数和摘要 |
| 公开脚本详情 | `GET /api/v1/scripts/{slug}` 返回已启用脚本的详情，含 `content`。脚本未启用或不存在时返回 404。`GET /api/v1/scripts` 列表不含正文 |
| 仓库 | `id, name, displayWeight, language, pillClass, visibility, publicUrl, role, description, architecture, enabled, createdAt, updatedAt`。私库的 `publicUrl` 必须为空 |
| 发版 | 内部写入 `version, imageDigest, status, durationSec, note`，列表另含 `id, deployedAt`。状态为 `live, ok, rolled_back, failed` |
| 后台 | 登录提交 `username, password`，登录与 `me` 返回 `id, username`。改密提交 `currentPassword, newPassword`，成功后全部会话失效。会话列表只返回 `id, ip, userAgent, createdAt, expiresAt, current` |
| 仪表盘 | `stats, runtime, auditLogs`，其中 `stats` 为 `posts, publishedPosts, views, scripts, repos, releases` |
| 图片 | 以 multipart 字段 `file` 上传，返回 `{url}`，限制为 5 MiB |

后台写请求包括登录均需同源 `Origin`。同源读取允许浏览器省略该头。所有 multipart 请求在解析前验证来源和会话。会话 Cookie 为 `admin_session`，有效期 12 小时。单个来源 IP 在每个 5 分钟窗口允许尝试登录 5 次，成功后清零。新密码至少 12 个字符，最多 72 个 UTF-8 字节。

公开文章详情仅 GET 计数，HEAD 不计数。文章列表和详情会叠加未落库的增量，仪表盘汇总以数据库为准。内存最多同时记录 10,000 篇文章的增量，达到上限后暂不计入其他文章的访问。正常停机会尝试写回，进程异常退出可能丢失尚未落库的增量。
