-- 将仍保持默认标题的 V3/V4 文章同步为当前线上在跑的 3 篇平实笔记，并移除已下线的 SSH 邮件告警篇。
-- 去掉 created_at = updated_at 条件（线上 V3 迁移已更新过 updated_at），改用旧版默认标题匹配，保留用户手动改写后的文章与浏览量。

DELETE FROM posts
WHERE slug = 'ssh-pam-async-notify'
  AND title IN (
    'SSH 已经登录，通知邮件还没到，先查哪一步？',
    '用 22 行 Bash 做 SSH 异步登录告警，绝不把自己锁在门外'
  );

UPDATE posts
SET title = '用 2C2G 小服务器搭一套自动部署',
    excerpt = '这台 ECS 只有 2 核 2G，改完代码不想每次都在本机打包再传文件，就接了 GitHub Actions、ACR 和云效，记一下大概流程和遇到的两个坑。',
    content_md = '平时写文章在后台就能改，但动到页面或后端代码后，以前要本地打包、上传、连上去重启，稍微改两行也挺麻烦。这台服务器只有 2 核 2G，我把编译放到云端，ECS 上只负责拉镜像和重启容器。

## 推送标签触发构建

仓库根目录放了一个 `VERSION` 文件记版本号。改完代码后，打一个 `release-v<版本号>` 标签推到 GitHub：

```bash
git tag -a release-v<版本号> -m "Release v<版本号>"
git push origin main release-v<版本号>
```

推上去之后两边各自开始跑：

- `GitHub Actions`：核对标签和 `VERSION` 是否一致，跑前后端测试和构建，再用临时 MySQL 8.0 起一遍容器做冒烟。
- `阿里云 ACR`：去掉 `release-v` 前缀当镜像标签，直接构建 Docker 镜像。

> ACR 和 GitHub Actions 是分开触发的，镜像先打出来说明不了测试通过，发版时两边都要看一眼。

镜像推完后，云效流水线通知 ECS 去拉取。ECS 走阿里云 VPC 内网下载，一般十来秒就能拉完。

## 前后端打在一个镜像里

机器内存不大，我就把 Vue 3 打包后的静态文件直接放进 Spring Boot，做成一个容器镜像。Nginx 和 MySQL 8.0 留在宿主机上，升级博客程序时数据库不用跟着重启。容器用普通用户跑，加了 576 MB 内存上限和只读文件系统。

后来我把不含密码的几个部署脚本也打进了镜像。每次部署前从新镜像取出来覆盖旧脚本，服务器上的 `.env` 和上传目录原样留着，改 Compose 或 `deploy.sh` 也不用再手动传文件。

## 启动后查三项

首页能打开有时说明不了服务正常，因为静态文件就在镜像里，数据库连不上也能返回 `200`。`deploy.sh` 启动新容器后会轮询最多 30 次（每次间隔 2 秒），依次查三个地址：

```bash
curl -fsS http://127.0.0.1:$APP_PORT/healthz
curl -fsS http://127.0.0.1:$APP_PORT/api/v1/readyz
curl -fsS http://127.0.0.1:$APP_PORT/build-info.json
```

分别对应进程存活、数据库连通和版本号是否对得上。超时没过就自动切回上一版镜像，只换程序，不动数据库，所以改表结构时只加不删，等旧版本不再回滚再清理。

## 遇到的两个坑

- 登录 ACR 个人版报 `403`：一开始填了旧教程里的通用内网域名，换成控制台里分配的专属内网地址后才通。
- 云效传过来的 `push_data` 不是标准 JSON：看着像 JSON，拿 Python 解析会报错。后来改成优先读现成的标签变量，再用 `sed` 截版本号。',
    display_weight = 98,
    pill_class = 'pill-c1',
    include_topology = TRUE,
    script_slug = '',
    updated_at = CURRENT_TIMESTAMP(3)
WHERE slug = 'ecs-2c2g-cicd-architecture'
  AND title IN (
    '这篇博客是怎么上线的？从 Git 标签到 ECS 自动回滚',
    '在 2C2G ECS 上搭一套零 scp 的 CI/CD'
  );

UPDATE posts
SET title = '用两个 Bash 脚本做 ECS 巡检和飞书告警',
    excerpt = '2 核 2G 的小机器装 Prometheus 和 Grafana 太占内存，干脆写了两个 Bash 脚本放到 /opt/ecs-monitor，定时查机器资源，超阈值再发飞书提醒。',
    content_md = '一开始想过给这台 2 核 2G 的 ECS 装 Prometheus 加 Grafana，看了一下内存占用比博客还高，就改用原生 Bash 写了两个小脚本，平时靠定时任务跑，跑完就退出。

## 目录和分工

脚本放在宿主机的 `/opt/ecs-monitor` 下，拆成三块：

- `checks/01_host_resource.sh`：采集 5 分钟负载、内存和 Swap、根目录磁盘、磁盘 IO 等待、网络 `ping` 和 `TIME_WAIT` 连接数。
- `lib/common.sh`：公共函数，管日志写入、飞书推送、冷却锁和恢复通知。
- `config/env.conf`：放阈值、冷却时间、锁和日志目录以及飞书 Webhook 地址，不提交进仓库。

## 采集时的几个细节

- 看磁盘 IO 等待用 `vmstat 1 2` 取最后一行，第一行是开机以来的平均值，看不出当前是否卡顿。
- 内存使用率按 `free -m` 的总量减去 `available` 来算，免得把 Linux 用来做缓存的内存误当成快满。
- 负载、内存或 IO 超标时，顺手带上前几条 `ps` 进程信息（IO 卡顿抓 `D` 状态进程），收到告警能先看一眼是谁占的。

## 防抖和冷却锁

如果在阈值附近来回波动，每次巡检都发消息很快就会刷屏。脚本里加了两层处理：

一是迟滞区间。负载、内存、磁盘的恢复阈值设为告警阈值减 10；IO 等待是 25% 告警、15% 恢复；`TIME_WAIT` 是 1000 告警、500 恢复。落在中间区间时只记一条 `status=BUFFER`。

二是冷却锁。每项指标对应一个 `.lock` 文件，记录上次发告警的时间戳，冷却期内（默认 900 秒）跳过推送。

## 飞书推送确认后再改锁

发飞书走 `curl -4`（方便配机器 IPv4 白名单），用 `jq` 拼 JSON，避免消息里出现引号或换行把请求体拼坏。发完会检查返回体里的 `code` 是不是 `0`。

写锁和删锁都放在确认 `code == 0` 之后。某次网络抖动发失败时，告警锁不会写，恢复锁也不会删，下一轮巡检接着重试。日志同步写到对应域日志和 `alert.log`。',
    display_weight = 72,
    pill_class = 'pill-c2',
    include_topology = FALSE,
    script_slug = '01_host_resource',
    updated_at = CURRENT_TIMESTAMP(3)
WHERE slug = 'ubuntu-minimal-ecs-check'
  AND title IN (
    '一份 ECS 巡检报告，怎样看出博客哪里出了问题？',
    '不装监控全家桶：一个极简脚本搞定 Ubuntu 日常巡检'
  );

UPDATE posts
SET slug = 'mysql-backup-and-uploads',
    title = '记一下博客的数据分布和备份',
    excerpt = '一开始只想着定时备 MySQL，后来试着恢复才发现只导 SQL 会把配图丢掉。记一下博客的代码、文章和图片分别存在哪，方便后面排查和恢复。',
    content_md = '博客跑起来以后，最初我只配了 `mysqldump` 备数据库。后来顺手试了一次重装恢复，SQL 导回去文章都在，但带图的文章图片全裂了。整套站点的东西拆成了三份：

- 页面和后端代码：打在 Docker 镜像里，跟着标签发布和回滚，随时可以重新拉。
- 文章正文和记录：存在宿主机的 MySQL 8.0 里。
- 上传的配图：存在宿主机的 `data/uploads` 目录，挂载到容器里的 `/data/uploads`。

## 配图和文章不会被发版覆盖

后台上传图片后，后端会检查类型、重新命名，把文件写进上传目录，再把 `/uploads/` 开头的路径插进 Markdown。数据库里只存路径，不存图片本身。

文章表只在空库启动时导入一次默认内容。库里有了数据后，后面发新版本不会把后台写好的文章覆盖掉。

## 活跃度和浏览量的记法

- 发文活跃度：按北京时间汇总在 `post_activity` 表里，只有正式发布或改了内容保存时，才和文章更新在同一个事务里加一；存草稿、重复保存同样内容和刷阅读都不会算。
- 浏览量：读文章时先在内存里累加，默认每 30 秒批量写回数据库一次，前台读取时会把还没落库的那部分加上，减少每次刷新都写库。

## 数据库拆了两个账号

给应用容器配的账号只开了日常读写和建表迁移权限，去掉了 `DROP`、`LOCK TABLES` 这些权限。第一次部署时忘了给建表权限，应用启动卡在了 Flyway 初始化那一步，补上后才起来。备份和恢复用单独的账号，只允许本机连入。

## 备份脚本

数据库备份用 `backup-mysql.sh`，核心是 `mysqldump` 导出压缩文件，默认保留 7 天：

```bash
mysqldump --single-transaction --routines --triggers --no-tablespaces "$DB_NAME" | gzip -c > backup.sql.gz
```

这份压缩包里没有配图目录，做备份时要把 `data/uploads` 一起打包；恢复验证时打开一篇带图文章，确认文字和图片都能显示。',
    display_weight = 48,
    pill_class = 'pill-c4',
    include_topology = FALSE,
    script_slug = '',
    updated_at = CURRENT_TIMESTAMP(3)
WHERE slug = 'go-sqlite-wal-2c2g'
  AND (SELECT c FROM (SELECT COUNT(*) AS c FROM posts WHERE slug = 'mysql-backup-and-uploads') AS existing) = 0
  AND title IN (
    '一篇文章、两张配图，MySQL 备份能找回多少？',
    '一篇文章、两张配图，博客数据到底拆成了几份？'
  );

UPDATE posts
SET title = '记一下博客的数据分布和备份',
    excerpt = '一开始只想着定时备 MySQL，后来试着恢复才发现只导 SQL 会把配图丢掉。记一下博客的代码、文章和图片分别存在哪，方便后面排查和恢复。',
    content_md = '博客跑起来以后，最初我只配了 `mysqldump` 备数据库。后来顺手试了一次重装恢复，SQL 导回去文章都在，但带图的文章图片全裂了。整套站点的东西拆成了三份：

- 页面和后端代码：打在 Docker 镜像里，跟着标签发布和回滚，随时可以重新拉。
- 文章正文和记录：存在宿主机的 MySQL 8.0 里。
- 上传的配图：存在宿主机的 `data/uploads` 目录，挂载到容器里的 `/data/uploads`。

## 配图和文章不会被发版覆盖

后台上传图片后，后端会检查类型、重新命名，把文件写进上传目录，再把 `/uploads/` 开头的路径插进 Markdown。数据库里只存路径，不存图片本身。

文章表只在空库启动时导入一次默认内容。库里有了数据后，后面发新版本不会把后台写好的文章覆盖掉。

## 活跃度和浏览量的记法

- 发文活跃度：按北京时间汇总在 `post_activity` 表里，只有正式发布或改了内容保存时，才和文章更新在同一个事务里加一；存草稿、重复保存同样内容和刷阅读都不会算。
- 浏览量：读文章时先在内存里累加，默认每 30 秒批量写回数据库一次，前台读取时会把还没落库的那部分加上，减少每次刷新都写库。

## 数据库拆了两个账号

给应用容器配的账号只开了日常读写和建表迁移权限，去掉了 `DROP`、`LOCK TABLES` 这些权限。第一次部署时忘了给建表权限，应用启动卡在了 Flyway 初始化那一步，补上后才起来。备份和恢复用单独的账号，只允许本机连入。

## 备份脚本

数据库备份用 `backup-mysql.sh`，核心是 `mysqldump` 导出压缩文件，默认保留 7 天：

```bash
mysqldump --single-transaction --routines --triggers --no-tablespaces "$DB_NAME" | gzip -c > backup.sql.gz
```

这份压缩包里没有配图目录，做备份时要把 `data/uploads` 一起打包；恢复验证时打开一篇带图文章，确认文字和图片都能显示。',
    display_weight = 48,
    pill_class = 'pill-c4',
    include_topology = FALSE,
    script_slug = '',
    updated_at = CURRENT_TIMESTAMP(3)
WHERE slug = 'mysql-backup-and-uploads'
  AND title IN (
    '一篇文章、两张配图，MySQL 备份能找回多少？',
    '一篇文章、两张配图，博客数据到底拆成了几份？'
  );
