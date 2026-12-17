#!/usr/bin/env bash
set -Eeuo pipefail
umask 077

if (( $# != 2 )) || [[ $1 != --confirm ]]; then
  echo '用法：bash restore-mysql.sh --confirm <备份.sql.gz>。恢复会覆盖备份中的表，须先停止 app。' >&2
  exit 1
fi
backup=$(realpath -- "$2")
[[ -f $backup && -s $backup ]] || { echo '[错误] 备份不存在或为空' >&2; exit 1; }
bytes=$(gzip -dc -- "$backup" | wc -c)
(( bytes > 0 )) || { echo '[错误] 备份没有 SQL 内容' >&2; exit 1; }

cd "$(dirname -- "${BASH_SOURCE[0]}")"
[[ -f .runtime.env ]] || { echo '请先部署并生成 .runtime.env' >&2; exit 1; }
exec 9>.runtime.env.lock
flock -n 9 || { echo '本目录已有发布或恢复在运行' >&2; exit 1; }

compose() { docker compose --env-file .runtime.env "$@"; }
app_id=$(compose ps -q app)
[[ -z $app_id ]] || { echo '请先停止 app 再恢复数据库' >&2; exit 1; }

gzip -dc -- "$backup" | compose exec -T mysql sh -c '
  export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"
  exec mysql -u root "$MYSQL_DATABASE"
'
echo "[恢复] 已导入 $backup"
