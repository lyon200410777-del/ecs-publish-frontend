# ECS Showcase

Vue 3 和 Java 21 / Spring Boot 3.4 打包为一个应用镜像，配合 MySQL 8.0 运行。2 核 2 GiB ECS 建议增加 2 GiB Swap。Compose 限制 app 为 576 MiB、MySQL 为 512 MiB，应用默认只绑定宿主机 127.0.0.1:8080。

## 构建和发版

本地在仓库根目录执行 `docker build -f Dockerfile .`。ACR 使用相同的构建上下文及 `/Dockerfile`，无需构建参数。将 Git 标签 `release-v2.0.0` 映射到 ACR 镜像标签 2.0.0。GitHub Actions 校验标签、构建镜像，并用真实 MySQL 8.0 运行全栈冒烟测试。镜像构建完成后在 ECS 上执行部署。

## 首次部署

在 ECS 安装 Docker 和 Compose v2，备齐 Bash、curl、Python 3、flock 和 gzip。将 `deploy/` 的内容（含隐藏文件和 `mysql/`）复制到部署目录，使用同一个有 Docker 权限的账户执行以下命令。

```bash
umask 077
cp -n .env.example .env
sudo install -d -o 10001 -g 10001 -m 0750 ./data/uploads
docker login registry.cn-hangzhou.aliyuncs.com
```

配置 `.env` 中的 `ACR_IMAGE_REPO`、两个 MySQL 密码和 `APP_ORIGIN`。`APP_ORIGIN` 填写公开站点的 HTTPS 源，末尾省略斜杠。复制已配置的 `ACR_IMAGE_REPO` 到以下命令，输入管理员密码并生成 BCrypt 哈希。

```bash
IMAGE=registry.cn-hangzhou.aliyuncs.com/hejingyuecs/ecs001:2.0.0
docker pull "$IMAGE"
read -rsp '管理员密码：' password
printf '\n'
printf '%s\n' "$password" | docker run --rm -i "$IMAGE" --hash-password
unset password
```

将哈希用单引号包住填入 `APP_ADMIN_PASSWORD_HASH`，并设置 `APP_ADMIN_USERNAME`。应用只在管理员表为空时用这两项初始化账户。按需设置 `APP_DEPLOY_TOKEN` 来启用发布记录。

```bash
bash deploy.sh 2.0.0
```

把 `nginx-host.conf.example` 的 `location /` 合入现有 HTTPS 站点，保留 Certbot 配置，再执行 `sudo nginx -t && sudo systemctl reload nginx`。默认反代到 http://127.0.0.1:8080，请求体上限为 10 MiB。

## 更新、回滚和备份

每次发布运行 `bash deploy.sh <镜像标签>`。脚本从 `.env` 生成权限为 0600 的 `.runtime.env`，等待 MySQL 就绪，只切换 app，并校验健康、数据库连通性和版本。切换失败时尝试恢复上一个健康镜像，原发布返回非零退出码。可用 `bash rollback.sh` 回到已记录的版本，或用 `bash rollback.sh <镜像标签>` 指定版本。发布记录可查 `/api/v1/releases`，写入失败时查看 `./data/release-fallback.jsonl`。

```bash
bash backup-mysql.sh
docker compose --env-file .runtime.env stop app
bash restore-mysql.sh --confirm ./data/backups/备份文件名.sql.gz
docker compose --env-file .runtime.env start app
```

MySQL 在线备份保存到 `./data/backups/`，默认轮转 7 天。恢复会覆盖备份中的数据库表，请在确认恢复成功后再启动 app。上传图片位于 `./data/uploads/`，需单独备份。

## 本地验证

```bash
node scripts/check-ops.mjs
(cd frontend && npm ci && npm run typecheck && npm test && npm run build)
(cd backend && sh mvnw test -B && sh mvnw -DskipTests package)
```

Windows 使用 `backend/mvnw.cmd`。后端环境变量与 API 字段参见 [backend/README.md](backend/README.md)。
