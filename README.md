# ecs-publish-frontend

Vue 3 前端、Go 1.24 API 和 `content/` 一起打包成单个镜像。Go 在 `8080` 提供页面与接口，启动时同步内容到 SQLite WAL。容器以 `10001:10001` 运行，根文件系统只读，限制为 128 MiB 内存和 0.5 CPU。宿主机 Nginx 负责 HTTPS，Certbot 继续管理证书。

## 发版到 ACR

1. 在阿里云 ACR 仓库 `hejingyuecs/ecs001` 绑定源码，构建上下文选仓库根目录，Dockerfile 路径填 `/Dockerfile`。将 Git 标签 `release-v$version` 映射为镜像标签 `$version`。
2. 更新并提交根目录 `VERSION`，为每次发布使用新版本号。在仓库根目录执行以下命令。

```bash
version=$(cat VERSION)
git tag -a "release-v$version" -m "Release $version"
git push origin "release-v$version"
```

GitHub Actions 校验标签、前后端、内容及运维脚本，构建镜像并在 128 MiB 限制下测试 HTTP、发布记录和在线备份。ACR 独立构建，确认 CI 通过且 ACR 镜像就绪后，在 ECS 上执行部署。GitHub Actions 无需登录 ECS。

本地可用 `docker build -f Dockerfile .` 复现构建。默认从 `VERSION` 取版本，可通过构建参数 `APP_VERSION`、`GIT_SHA`、`BUILD_TIME`、`ACR_REPOSITORY` 覆盖构建信息。

## 首次部署到 Ubuntu 24.04

准备 Docker、Compose v2 或支持 `--env-file` 的 v1、Bash、curl、Python 3 和 flock。将 `deploy/` 的内容（含隐藏的 `.env.example`）复制到 ECS 的 `/opt/ecs-publish-frontend/`。以下命令在该目录内执行，使用同一个有 Docker 权限的账号登录和部署。

```bash
cd /opt/ecs-publish-frontend
cp -n .env.example .env
vim .env
docker login registry.cn-hangzhou.aliyuncs.com
sudo install -d -o 10001 -g 10001 -m 0750 ./data
bash deploy.sh 1.0.0
```

`.env` 只写静态配置，每行 `KEY=value`，无需引号。按实例修改 `ACR_IMAGE_REPO` 和登录域名，同地域可用 VPC 地址。`ACR_REPOSITORY` 是公开展示的仓库名。保留默认 `127.0.0.1:8080`，将 `nginx-host.conf.example` 中的 `location /` 合入现有 HTTPS 站点，再执行 `sudo nginx -t && sudo systemctl reload nginx`。

## 发布、回滚与备份

```bash
bash backup-sqlite.sh            # 升级前生成在线快照，默认保留 7 天
bash deploy.sh 1.0.1             # 替换为实际已构建的镜像标签
```

手动回到上一版用 `bash rollback.sh`，指定版本用 `bash rollback.sh 1.0.0`。单独备份并保留 14 天可运行 `RETAIN_DAYS=14 bash backup-sqlite.sh`。

- 发布脚本保持 `.env` 不变，以 `0600` 写入 `.runtime.env`。它验证 `/healthz`、`/api/v1/readyz`，默认还核对 `/build-info.json` 的版本。成功后仅保留本仓库当前与上一版的本地镜像标签。
- 如果 Compose 启动或验证失败，脚本按 `.last_good_release.json` 自动回滚并再次验证。即使恢复成功，原发布仍返回非零退出码。首次部署失败且无基线时，用 `docker logs ecs-publish-frontend` 排查。
- 回滚只切换应用镜像，始终沿用 `./data/showcase.db`。升级前确认旧镜像兼容新库结构。备份保存在 `./data/backups/`，建议定期复制到独立存储。不要直接复制运行中的数据库文件。
- 发布记录可查 `/api/v1/releases`。写入失败时检查 `./data/release-fallback.jsonl`，按需补录。手动执行 Compose 命令时带上 `--env-file .runtime.env`，避免使用默认标签。

## 本地校验

在仓库根目录使用 Node 20、Go 1.24 和 Bash 执行。

```bash
node scripts/check-ops.mjs
(cd frontend && npm ci && npm run typecheck && npm test && npm run build)
(cd backend && go vet ./... && go test ./... && go run ./cmd/ecs-showcase check-content -dir ../content)
```
