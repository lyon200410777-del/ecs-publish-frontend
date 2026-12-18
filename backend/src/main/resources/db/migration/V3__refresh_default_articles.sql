-- 只更新仍保持原样的四篇默认文章。保留原链接、发布时间、浏览量和所有后台编辑。
UPDATE posts
SET title = '这篇博客是怎么上线的？从 Git 标签到 ECS 自动回滚',
    excerpt = '给博客换一个版本，最容易漏掉的检查是确认「现在回答请求的到底是哪一版」。我把 Vue 3 和 Spring Boot 放进同一个镜像，发布时分别检查进程、MySQL 和应用版本。三个结果都对得上，才算切换完成。',
    content_md = '## 一个版本号，三个核对点

我在仓库根目录的 `VERSION` 里写版本号。Git 标签按 `release-v<版本号>` 命名，阿里云 ACR 去掉 `release-v` 前缀作为镜像标签。最后，ECS 上的 `deploy.sh` 会读取正在运行的应用返回的 `/build-info.json`，拿里面的版本号和目标镜像标签核对。

## 一条标签触发两件事

GitHub Actions 检查标签和 `VERSION` 是否一致，跑前端类型检查、前后端测试，再构建镜像，用 MySQL 8.0 验证登录、发文和上传。ACR 也有自己的标签构建规则。看到 ACR 里已经有镜像时，还要单独看同一条提交的 CI 结果。

## 为什么只需要一个应用容器

构建时，Node 先把 Vue 3 编译成静态文件，Maven 再把它们打进 Spring Boot 的 JAR。最终镜像通过 Java 21 运行这个 JAR。这样，2 核 2 GB 的 ECS 不用在发版时临时腾出内存跑两套构建工具。

- 宿主机 Nginx 处理 HTTPS，把页面和接口转给监听在回环地址的应用端口。MySQL 8.0 也在宿主机上，应用经 Docker 网桥连接它。
- 镜像的 `/opt/deploy/` 带着七个文件，包括 Compose 配置、四个运维脚本和两份配置示例。取出这些文件时，服务器自己的 `.env`、上传目录和回滚记录继续保留。
- Nginx 配置示例跟着镜像更新，宿主机正在使用的站点配置需要单独核对。新版配置将后台页面和管理接口留给独立入口，公网只提供前台访问。`APP_ORIGIN` 要和浏览器访问后台时的 HTTPS 来源一致，包括非默认端口。

## 首页能打开，发布为什么还会失败？

例如，新版本能返回首页，但数据库暂时不可用。这时静态资源看起来一切正常，读文章却会失败。切换应用后，脚本会依次检查以下三项。

- `/healthz` 应当返回 `ok`，确认进程可以响应。
- `/api/v1/readyz` 应当报告就绪，确认应用近期成功执行过数据库查询。
- `/build-info.json` 应当给出目标版本。即使前两项都通过，仍有可能是旧容器在应答。

## 换回旧镜像，保留刚写的文章

发布前，脚本记下旧容器实际使用的镜像 ID。新版本最多检查 30 轮，失败后间隔 2 秒再试。如果始终不通过，脚本会尝试用旧镜像恢复服务，再做一遍相同的检查。恢复成功后，这次发布仍以失败结束，方便我追查原因。

## 回滚和恢复数据是两件事

`.last_good_release.json` 记录可供回退的版本。换回应用镜像时，MySQL 和挂载的上传目录都留在原处，发布期间写进去的文章也会保留。这个做法有个前提，改过的表结构仍然得让旧程序读写。涉及删列的改动，我会等旧版本退出回滚范围后再处理。',
    updated_at = CURRENT_TIMESTAMP(3)
WHERE slug = 'ecs-2c2g-cicd-architecture' AND status = 'PUBLISHED'
  AND created_at = updated_at
  AND title = '在 2C2G 阿里云 ECS 上搭建全而轻的单容器 CI/CD 与自动回滚体系'
  AND excerpt = '把源码门禁与镜像构建留在海外，推送阿里云 ACR 后全链路切回国内 VPC 内网拉取；单容器承载 Vue 3 + Go + SQLite WAL，探针失败自动回退镜像且不动数据。'
  AND content_md = '## 一、按网络边界切开 CI 和 CD

直接让 GitHub Actions 跨境 SSH 连接国内 ECS 极易丢包超时。把 CI 质量门禁留在 GitHub Actions，镜像构建交给开启海外加速的阿里云 ACR（触发规则 release-v$version -> $version）；镜像入库后，CD 段完全走国内机房与 VPC 内网拉取，彻底消除跨境抖动。

## 二、全而轻的单容器边界

- 宿主机已有 Nginx + Certbot 负责 80/443 TLS 终结，避免容器内重复套娃 Nginx
- 单镜像多阶段构建：Node 20 编译 Vue 3，Go 静态编译托管 dist/ + /api/v1/*，常驻内存 ~20MB（128m 硬限额）
- SQLite WAL 挂载在宿主机持久卷 /data，探针失败仅自动回退应用镜像，遵循 Expand-Contract 绝不自动回退数据库';

UPDATE posts
SET title = 'SSH 已经登录，通知邮件还没到，先查哪一步？',
    excerpt = '我把 SSH 登录通知拆成三个动作。PAM 记录会话开启的时间，systemd 接手发送任务，最后由 msmtp 提交邮件。三处都可能失败，查错时要分开看。',
    content_md = '## 先确定这封邮件代表什么

`ops-ssh-session-hook` 只处理 `sshd` 的 `open_session` 事件。认证失败、会话关闭和其他 PAM 服务都不会走到发信步骤。邮件里的时间取自钩子触发时刻，和收件箱显示的到达时间可能差几分钟。

## 登录要等多久

我不想让一次 SMTP 超时拖住登录，所以钩子只负责把任务交给 systemd。`systemd-run --no-block` 提交后就返回，发送工作由独立的临时服务执行。脚本里有三组时间，分别管不同的环节。

- `timeout --kill-after=1s 3s` 包住提交任务的命令。3 秒后先要求它退出，再给 1 秒宽限时间。这个限制只管任务提交。
- `RuntimeMaxSec=45s` 限制临时服务的运行时间。钩子退出后，临时服务仍可继续处理通知。
- `ops-send-mail` 先收齐正文再启动 `msmtp`。整次提交有 30 秒的超时限制，msmtp 自身还设置了 10 秒的网络超时。

## 任务提交成功，不代表已经送达

遇到漏信，我会按事件时间对照三处记录。先看 `ops-ssh-session-hook` 有没有报用户名缺失或派发失败，再看对应的 `ops-ssh-notify-` 临时服务是否执行成功，最后看邮件程序的退出状态。SMTP 服务接受了邮件之后，还要区分投递延迟和收件端过滤。

## 为什么只传三个参数

通知只需要用户名、来源地址和会话时间。钩子通过 `env -i` 清理继承环境，用 `--expand-environment=no` 保留参数原文。通知脚本会过滤控制字符。收件人和发信账户由服务器上的邮件配置决定，和登录会话分开维护。',
    updated_at = CURRENT_TIMESTAMP(3)
WHERE slug = 'ssh-pam-async-notify' AND status = 'PUBLISHED'
  AND created_at = updated_at
  AND title = 'Ubuntu 24.04 SSH 登录异步告警：PAM + systemd-run 安全实践'
  AND excerpt = '不引入 Python 或消息队列，用 20 行 Bash -p 与 systemd-run 临时任务实现不阻塞登录、隔离环境的 SSH open_session 通知。'
  AND content_md = '## 一、为什么不能同步发信

在 /etc/pam.d/sshd 的 session 阶段直接调用 SMTP，一旦邮件服务器波动就会卡住 SSH 登录。拆成 PAM 钩子快速派发 systemd-run 临时单元后，钩子 3 秒内收尾并恒返回 0，绝不阻断正常运维登录。

## 二、关键安全隔离

- #!/bin/bash -p 忽略登录环境中的 BASH_ENV 与导出函数
- env -i 清空继承环境变量，systemd-run 设置 --expand-environment=no 与 RuntimeMaxSec=45s
- 通知脚本先过滤 ASCII 控制字符再交给统一发信器 ops-send-mail';

UPDATE posts
SET title = '一份 ECS 巡检报告，怎样看出博客哪里出了问题？',
    excerpt = 'Nginx 在运行，页面也能打开，文章接口却可能读不到数据。我用巡检报告检查主机、入口和证书，再用应用的就绪检查确认数据库能否响应。',
    content_md = '## 先看报告有没有缺项

我会先用 `ops-ecs-check --no-mail` 在本机预览报告。脚本默认把 `DOMAIN` 留空，这时网页和证书部分会明确写出「未检查」。只有填好域名，报告才会同时检查站点访问和源站证书。预览模式跳过发信，巡检仍会正常执行。

## 磁盘还有空间，为什么保存图片会失败？

这台机器同时跑着 MySQL、Nginx 和应用容器。上传目录里有很多小文件时，单看剩余容量容易漏掉 inode 耗尽。报告会把系统盘的两种用量分别列出来。

- `df -h /` 看可用容量，`df -i /` 看剩余 inode。上传目录如果挂载在另一块盘，还要单独检查那块盘。
- `free -h` 展示内存和 swap。`vmstat 1 2` 取第二次采样，区分 CPU 忙、等待 I/O 和宿主机抢占。一次采样只能说明当时的情况。

## 网页访问和源站证书要分开看

脚本先通过 HTTPS 访问配置的域名，再带着同一个域名连接本机 Nginx，读取它实际送出的证书。这样即使域名前面多了一层代理，也能分别检查访客入口和源站。证书剩余有效期不超过 21 天时，报告会提醒我。

## 定时器正常，证书就续好了吗？

`certbot.timer` 的活动状态说明任务有机会按计划触发。还要看下一次触发时间、`certbot.service` 上一次执行结果，以及源站证书的到期日。一次成功执行也可能只是确认还没到续期时间。

## 主机巡检在哪里结束

脚本检查 Nginx 配置、80 和 443 的监听情况，还会列出最近 20 行错误日志。旧日志要对照时间读。至于 Spring Boot 是否已经连上 MySQL、目前应答的是哪个版本，交给发布脚本的就绪和版本检查。读者打开文章时无需额外发起延迟探测。',
    updated_at = CURRENT_TIMESTAMP(3)
WHERE slug = 'ubuntu-minimal-ecs-check' AND status = 'PUBLISHED'
  AND created_at = updated_at
  AND title = '极简单机巡检设计：用原生工具覆盖 CPU、inode、Nginx 与 TLS 到期'
  AND excerpt = '所有外部采集命令统一包裹 10 秒超时保护；除了磁盘容量还核对 df -i、ss 端口监听、TLS 剩余 21 天阈值与 Certbot 定时器。'
  AND content_md = '## 一、最小依赖覆盖高频单机故障

2C2G 单机常见故障集中在磁盘 inode 耗尽、Nginx 配置误改、证书临期未续期以及宿主机 CPU 抢占。脚本复用 vmstat、free、df、ss、openssl 与 systemctl，全程零第三方 Agent 常驻开销。

## 二、超时与缓冲隔离

- run() 封装 timeout --kill-after=2s 10s，单项采集卡死不影响整份报告输出
- ops-send-mail 先收齐 Base64 正文再计时 30 秒提交 msmtp，避免慢采集耗尽 SMTP 超时窗口
- 支持 --no-mail 本地预览模式，方便排障与 CI 离线冒烟测试';

UPDATE posts
SET title = '一篇文章、两张配图，MySQL 备份能找回多少？',
    excerpt = '文章正文和浏览量保存在 MySQL，配图在宿主机目录，页面代码随镜像发布。换版本、做备份、恢复误删文章，分别要用到哪一份？',
    content_md = '## 先跟着一张图片走

在后台上传图片后，应用会给它生成文件名，返回 `/uploads/` 下的站内路径。Markdown 正文只保存这个路径。容器里的 `/data/uploads` 绑定到宿主机部署目录下的 `data/uploads`。新容器接上同一个目录，原来的图片就还能显示。

## 标题和正文为什么不会随镜像一起变

Spring Boot 从宿主机的 MySQL 8.0 读取文章。仓库里的 `content/posts.json` 只负责给空表写入初始内容。一旦数据库里有了文章，重新构建镜像就不会把整份文件再导入一遍。这样，我在后台改过的段落不会在下次发版时丢失。

## 提交次数和浏览量分别怎么算

同一篇文章，早上发布，下午修正两处内容并分两次保存，热力图当天就有 3 次提交。读者再打开十次，提交次数也不会改变。

- 发布和有效编辑会在写文章的同一个事务里更新 `post_activity`，按北京时间汇总。保存草稿、重复提交相同内容都不会增加计数。
- 浏览量先在应用内按文章累计，默认每 30 秒合并写回。阅读页会加上尚未落库的次数。进程异常退出时，最后一小段浏览增量可能丢失。

## 恢复时，我会拿一篇带图文章做验收

`backup-mysql.sh` 用 `mysqldump --single-transaction` 导出数据库，压缩后保存在 `data/backups`。脚本会检查压缩文件能否解开、SQL 是否非空，默认保留 7 天。这个备份里没有上传目录，所以图片要另存一份。

## 只恢复数据库，可能只找回半篇文章

在隔离环境恢复时，我会选取同一备份时段的数据库和上传目录，先核对文章标题、正文与原链接，再打开两张配图。文字正常、图片返回 404 时，先对照正文里的文件路径和实际挂载目录。换回旧镜像解决不了文件缺失。',
    updated_at = CURRENT_TIMESTAMP(3)
WHERE slug = 'go-sqlite-wal-2c2g' AND status = 'PUBLISHED'
  AND created_at = updated_at
  AND title = '2C2G 小内存服务器选型：为什么用 Go + SQLite WAL 替代常驻数据库'
  AND excerpt = '单二进制静态编译、无 CGO 依赖、读写连接分离与单写队列，把整套全栈常驻内存压到 20MB 级别，同时用 VACUUM INTO 保障热备一致性。'
  AND content_md = '## 一、省下 400MB 空载内存

个人展示与技术博客天然属于读多写少场景。省掉常驻 MySQL/PostgreSQL 后，整机几乎零后台内存抖动，Go 标准库 + pure-Go SQLite 在 WAL 模式下就能以亚毫秒延迟稳定响应并发读请求。

## 二、生产级 SQLite 落地细节

- WriteDB 限制 MaxOpenConns(1) 配合 busy_timeout=5000，杜绝 SQLITE_BUSY 锁冲突
- ReadDB 使用只读连接池并发响应 /api/v1/* 请求，配合 /api/v1/readyz 真实探测数据库往返耗时
- 定时备份统一走在线 VACUUM INTO 生成一致性快照，严禁热拷贝正在写入的 .db 与 .db-wal 文件';
