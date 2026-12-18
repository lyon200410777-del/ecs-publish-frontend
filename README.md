# ECS Showcase

Vue 3 和 Java 21 / Spring Boot 3.4 打包为一个应用镜像，连接 ECS 宿主机上的 MySQL 8.0。2 核 2 GiB ECS 建议增加 2 GiB Swap。Compose 只运行 app，内存上限为 576 MiB，默认绑定宿主机 127.0.0.1:8080。

## 构建和发版

本地在仓库根目录执行 `docker build -f Dockerfile .`。ACR 使用相同的构建上下文及 `/Dockerfile`，无需构建参数。将 Git 标签 `release-v2.0.0` 映射到 ACR 镜像标签 2.0.0。GitHub Actions 校验标签、构建镜像，并用真实 MySQL 8.0 运行全栈冒烟测试。镜像构建完成后在 ECS 上执行部署。

## 首次部署

在 ECS 上准备 Docker、Compose v2、MySQL 8.0 服务和客户端（`mysql`、`mysqldump`），以及 Bash、curl、Python 3、flock 和 gzip。启动 Docker，确认 `docker0` 的地址为 `172.17.0.1`，然后在宿主机 `/etc/mysql/mysql.conf.d/mysqld.cnf` 的 `[mysqld]` 中设置监听地址。

```ini
[mysqld]
bind-address = 127.0.0.1,172.17.0.1
```

执行 `sudo systemctl restart mysql`。MySQL 启动时需要 `docker0` 已就绪，两项服务开机自启时可通过 `sudo systemctl edit mysql` 在 `[Unit]` 中添加 `Wants=docker.service` 和 `After=docker.service`。启用 UFW 且默认阻止入站时，可为默认网桥添加以下规则。

```bash
sudo ufw allow in on docker0 proto tcp from 172.17.0.0/16 to 172.17.0.1 port 3306
```

用 MySQL 管理账号执行以下 SQL，将两处占位值替换为同一个强密码。桥接账号供应用和 Flyway 使用，回环账号供宿主机备份和恢复使用。

```sql
CREATE DATABASE IF NOT EXISTS showcase CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER 'showcase'@'172.17.%' IDENTIFIED BY '替换为强密码';
GRANT SELECT, INSERT, UPDATE, DELETE, CREATE, ALTER, INDEX, REFERENCES
  ON showcase.* TO 'showcase'@'172.17.%';

CREATE USER 'showcase'@'127.0.0.1' IDENTIFIED BY '替换为强密码';
GRANT SELECT, INSERT, CREATE, DROP, ALTER, INDEX, REFERENCES, LOCK TABLES,
  SHOW VIEW, CREATE VIEW, TRIGGER, CREATE ROUTINE, ALTER ROUTINE
  ON showcase.* TO 'showcase'@'127.0.0.1';
```

将 `deploy/` 的内容（含隐藏文件）复制到部署目录，使用同一个有 Docker 权限的账户执行以下命令。

新版 ACR 个人版要求使用专属 VPC 域名，请从 ACR 控制台 → 基本信息 → 专有网络复制实际域名，替换示例域名。

```bash
umask 077
cp -n .env.example .env
sudo install -d -o 10001 -g 10001 -m 0750 ./data/uploads
docker login crpi-example-vpc.cn-beijing.personal.cr.aliyuncs.com
```

在 `.env` 中设置 `ACR_IMAGE_REPO`、`MYSQL_PASSWORD` 和 `APP_ORIGIN`。数据库连接默认使用 `MYSQL_HOST=host.docker.internal`、`MYSQL_PORT=3306` 和 `showcase` 库及用户。含 `$` 等特殊字符的密码可用单引号包住。`APP_ORIGIN` 填写浏览器实际访问后台的 HTTPS 源，含非默认端口，不带路径和末尾斜杠。用配置好的镜像生成管理员密码的 BCrypt 哈希。

```bash
IMAGE=crpi-example-vpc.cn-beijing.personal.cr.aliyuncs.com/hejingyuecs/ecs0001:2.0.0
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

公网 80/443 隐藏导航中的“管理”，独立端口保留入口。宿主机 Nginx 负责隔离后台，更新镜像不会自动修改已启用的站点配置。

按 `nginx-host.conf.example` 分段合入。已有的限流区不要重复定义。公网 80 和 443 的 `server` 都要加入第二段，放在 HTTP 重定向之前，使 `/admin`、`/api/v1/admin` 及其子路径直接返回 404。HTTPS 反代使用第三段，保留已有证书。独立管理端口使用单独的 `server`，保留隧道及来源限制，不加第二段。先检查 `sudo nginx -t`，通过后再重载。

## 更新、回滚和备份

每次发布运行 `bash deploy.sh <镜像标签>`。脚本从 `.env` 生成权限为 0600 的 `.runtime.env`，切换 app，并校验健康、宿主机 MySQL 连通性和版本。失败时尝试恢复上一个健康镜像，原发布返回非零退出码。可用 `bash rollback.sh` 回到已记录的版本，或用 `bash rollback.sh <镜像标签>` 指定版本。发布记录可查 `/api/v1/releases`，写入失败时查看 `./data/release-fallback.jsonl`。

若从旧版 MySQL 容器迁移，在执行新版发布前先停止旧 app，使用旧版备份脚本导出，再用新版恢复脚本导入宿主机。新版发布会清理旧 MySQL 容器。

```bash
bash backup-mysql.sh
docker compose --env-file .runtime.env stop app
bash restore-mysql.sh --confirm ./data/backups/备份文件名.sql.gz
docker compose --env-file .runtime.env start app
```

两个脚本读取 `.env`，从宿主机通过 TCP 连接 `127.0.0.1`，可用 `MYSQL_BACKUP_HOST` 覆盖。在线备份保存到 `./data/backups/`，默认保留 7 天。若库中有存储过程或函数，可为本机账号额外授予 `SHOW_ROUTINE` 以导出定义。恢复会覆盖备份中的表，确认成功后再启动 app。上传图片位于 `./data/uploads/`，需单独备份。

## 本地验证

```bash
node scripts/check-ops.mjs
(cd frontend && npm ci && npm run typecheck && npm test && npm run build)
(cd backend && sh mvnw test -B && sh mvnw -DskipTests package)
```

Windows 使用 `backend/mvnw.cmd`。后端环境变量与 API 字段参见 [backend/README.md](backend/README.md)。
