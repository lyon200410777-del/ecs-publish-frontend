# ecs-publish-frontend

面向 **2C2G 阿里云公网 ECS** 的自动化 CI/CD 持续交付展示项目：基于 **GitHub Tag 发版 + GitHub Actions 质量门禁 + 阿里云 ACR 自动构建 (`hejingyuecs/ecs001`) + ECS Docker Compose 部署与自动回滚**。

上线后访问公网 ECS 页面，即可实时查看当前运行版本号、ACR 镜像标签、构建时间、`/healthz` 实时延迟探针、完整 5 阶段交付链路以及 `/build-info.json` 真实构建清单。

## 架构链路

```text
GitHub (lyon200410777-del/ecs-publish-frontend)
  ├── Push / PR ──────────► GitHub Actions CI (Lint + 单元测试 + /Dockerfile 真实容器冒烟校验)
  └── Tag release-v1.0.0 ─► 阿里云 ACR 自动构建 (hejingyuecs/ecs001)
                              │  读取根目录 /Dockerfile（开启海外机器构建 + 缓存）
                              │  产出不可变镜像: hejingyuecs/ecs001:1.0.0 (~20MB 压缩体积)
                              ▼
                     阿里云公网 ECS (2C2G)
                       Docker Compose (mem_limit: 64m, cpus: 0.25, 非 Root Nginx)
                       deploy.sh: 拉取镜像 → 启动容器 → 校验 /healthz 与版本号 → 失败自动回滚 → 清理旧镜像
```

## 2C2G ECS 运维加固亮点

- **构建与运行彻底解耦**：ECS 零编译负担，只拉取阿里云 ACR 成品镜像。
- **非 Root 极简容器**：`nginxinc/nginx-unprivileged:1.27-alpine`（UID 101，监听 `8080`，实际内存占用约 `10-15MB`）。
- **硬性资源与磁盘防爆**：`mem_limit: 64m`、`cpus: 0.25`、`json-file` 日志轮转（`10m x 3`）、发版后自动清理过期旧镜像。
- **健康校验与自动回滚**：`deploy.sh` 启动容器后自动校验 `/healthz` 和 `/build-info.json` 的 `version`，任一失败自动切回 `.last_good_tag`；同时保留当前与上一稳定镜像，支持 `bash rollback.sh` 本地离线秒级回滚。
- **精准缓存策略**：CSS/JS 带 SHA-256 指纹并启用 `immutable` 缓存；`index.html` 与 `build-info.json` 强制 `no-store`，发版后浏览器刷新即见新版本。

## 阿里云 ACR 控制台确认清单

在阿里云 ACR 控制台进入仓库 `hejingyuecs/ecs001` → **构建**：

| 配置项 | 推荐配置 |
| :--- | :--- |
| GitHub 源码仓库 | `lyon200410777-del/ecs-publish-frontend` |
| 代码变更自动构建 | 开启 |
| 海外机器构建 | **开启**（拉取 GitHub 源码与官方 Nginx/Node 基础镜像更稳定） |
| 不使用缓存 | 关闭（开启分层缓存加速构建） |
| 触发规则 | `release-v$version` |
| Dockerfile 路径 | `/Dockerfile` |
| 镜像 Tag | `$version` |

## 首次触发 ACR 自动构建

在阿里云 ACR 完成上述代码源绑定后，执行：

```bash
git tag -a release-v1.0.0 -m "Release v1.0.0"
git push origin release-v1.0.0
```

推送后约 1–2 分钟，可在 ACR 控制台构建日志看到 `hejingyuecs/ecs001:1.0.0` 构建并推送成功。

> 后续发布新版本（例如 `1.0.1`）时，先将根目录 `VERSION` 文件改为 `1.0.1` 并提交，再打标签 `release-v1.0.1` 并推送。CI 也会自动核对 Tag 与 `VERSION` 是否一致。

## ECS 2C2G 端部署指南

### 1. 首次初始化目录与环境

在 ECS 服务器上执行：

```bash
mkdir -p /opt/ecs-publish-frontend
cd /opt/ecs-publish-frontend
```

将本仓库 `deploy/` 目录下的 `docker-compose.yml`、`deploy.sh`、`rollback.sh`、`.env.example` 上传到 `/opt/ecs-publish-frontend/`，并配置 `.env`：

```bash
cp .env.example .env
# 编辑 .env，将 ACR_IMAGE_REPO 改成你实际地域的 ACR 完整地址
# 同地域 ECS 推荐用内网地址：registry-vpc.<region>.aliyuncs.com/hejingyuecs/ecs001
vim .env

chmod +x deploy.sh rollback.sh

# 登录阿里云 ACR（替换为你的 ACR 地域域名与固定密码）
docker login --username=<你的ACR账号> registry.<region>.aliyuncs.com
```

### 2. 部署指定版本（含自动健康检查与失败回滚）

```bash
cd /opt/ecs-publish-frontend
bash deploy.sh 1.0.0
```

### 3. 一键回滚

```bash
# 回滚至上一稳定版本（读取 .last_good_tag）
bash rollback.sh

# 或回滚至任意指定历史版本
bash rollback.sh 1.0.0
```

### 4. 可选：在 GitHub Actions 界面一键触发 ECS 部署

如需直接在 GitHub Actions 界面输入版本号部署或回滚 ECS（`.github/workflows/cd-ecs.yml`），在仓库 **Settings → Secrets and variables → Actions** 中添加以下 Secrets：

| Secret 名称 | 说明 |
| :--- | :--- |
| `ECS_HOST` | 公网 ECS IP 或域名 |
| `ECS_PORT` | SSH 端口（可选，默认 `22`） |
| `ECS_USER` | SSH 登录用户（需有 Docker 权限） |
| `ECS_SSH_KEY` | SSH 私钥内容 |
| `ACR_IMAGE_REPO` | 完整镜像路径（如 `registry-vpc.cn-hangzhou.aliyuncs.com/hejingyuecs/ecs001`） |
| `ACR_REGISTRY` | ACR 登录域名（可选，若 ECS 已登录可留空） |
| `ACR_USERNAME` | ACR 用户名（可选） |
| `ACR_PASSWORD` | ACR 密码（可选） |

## 本地开发与校验

```bash
npm run lint      # 静态语法、Dockerfile/Nginx/Compose 及 Linux LF 行尾校验
npm test          # 运行 Node 原生单元测试
npm run build     # 构建 dist/ 与 build-info.json
npm run preview   # 启动本地预览 http://127.0.0.1:8080（支持 /healthz）
```
