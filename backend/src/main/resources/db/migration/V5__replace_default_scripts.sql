-- 仅清理仍保持初始内容的旧版 msmtp 邮件告警脚本；表清空后启动时 ContentSeedRunner 会自动导入新版飞书巡检脚本。
DELETE FROM scripts
WHERE (slug = 'ops-ecs-check' AND sha256 = '16b1b5261f4e5d110f52ec66b2b0ab0502e8c26870a4e06952efd372d56b0ccd')
   OR (slug = 'ops-send-mail' AND sha256 = 'ac6eb7051d855f0cf47106f2bc684cad6f00803a0871f70314f2bb18cad54995')
   OR (slug = 'ops-ssh-notify' AND sha256 = '78259b6a4cb87ad3dc8a3fb776803161ea7946fa4749030e1cc768fa0de69516')
   OR (slug = 'ops-ssh-session-hook' AND sha256 = '24cd51d053bf7f311af5f8d8e840d5980db7373e21ea096b76ec8666cd02e61e');

-- 同步更新仍指向已移除旧脚本的文章关联。
UPDATE posts
SET script_slug = ''
WHERE script_slug = 'ops-ssh-session-hook'
  AND NOT EXISTS (SELECT 1 FROM scripts WHERE slug = 'ops-ssh-session-hook');

UPDATE posts
SET script_slug = '01_host_resource'
WHERE script_slug = 'ops-ecs-check'
  AND NOT EXISTS (SELECT 1 FROM scripts);

-- 若 ops-scripts 仓库简介仍为旧版默认文案，一并同步为飞书监控说明。
UPDATE repos
SET role = 'ECS 监控与飞书告警脚本',
    description = '面向 Ubuntu 24.04 的轻量 Bash 监控脚本：01_host_resource 巡检负载、内存、磁盘、IO 等待与网络连通性；common 提供迟滞防抖、冷却锁、双写日志与飞书 IPv4 推送。',
    architecture = '定时触发 → 01_host_resource → common（冷却锁 · 双写日志）→ 飞书机器人 & alert.log'
WHERE name = 'ops-scripts'
  AND description = '面向 Ubuntu 24.04 的最小依赖 Bash 脚本：SSH PAM 异步通知、单机资源与 TLS 证书巡检、msmtp 公共发信接口。';

-- 同步已公开仓库的可见性与链接（仅更新尚未填写链接的私有记录）。
UPDATE repos
SET visibility = 'public',
    public_url = 'https://github.com/lyon200410777-del/ecs-publish-frontend'
WHERE name = 'ecs-publish-frontend'
  AND visibility = 'private'
  AND public_url = '';

UPDATE repos
SET visibility = 'public',
    public_url = 'https://github.com/lyon200410777-del/ops-scripts'
WHERE name = 'ops-scripts'
  AND visibility = 'private'
  AND public_url = '';

-- 移除未修改过的默认 WinKit 仓库记录。
DELETE FROM repos
WHERE name = 'WinKit'
  AND description = '个人 Windows 轻量效率工具集，服务跨平台开发与远端运维工作流。';
