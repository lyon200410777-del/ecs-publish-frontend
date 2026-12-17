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
[[ -f .env ]] || { echo '请先配置 .env' >&2; exit 1; }
exec 9>.runtime.env.lock
flock -n 9 || { echo '本目录已有发布或恢复在运行' >&2; exit 1; }

unset MYSQL_DATABASE MYSQL_USER MYSQL_PASSWORD MYSQL_PORT
app_env=.env
if [[ -f .runtime.env ]]; then app_env=.runtime.env; fi
app_id=$(docker compose --env-file "$app_env" ps -q app)
[[ -z $app_id ]] || { echo '请先停止 app 再恢复数据库' >&2; exit 1; }

# 恢复使用 .env 的数据库配置，即使 app 仍保留着上次发布配置。
config=$(docker compose --env-file .env config --environment)
while IFS= read -r setting; do
  case $setting in
    MYSQL_DATABASE=*) MYSQL_DATABASE=${setting#*=} ;;
    MYSQL_USER=*) MYSQL_USER=${setting#*=} ;;
    MYSQL_PASSWORD=*) MYSQL_PASSWORD=${setting#*=} ;;
    MYSQL_PORT=*) MYSQL_PORT=${setting#*=} ;;
    MYSQL_BACKUP_HOST=*) MYSQL_BACKUP_HOST=${setting#*=} ;;
  esac
done <<< "$config"
unset config
: "${MYSQL_PASSWORD:?请在 .env 设置 MYSQL_PASSWORD}"

gzip -dc -- "$backup" | MYSQL_PWD="$MYSQL_PASSWORD" mysql --protocol=TCP \
  --host="${MYSQL_BACKUP_HOST:-127.0.0.1}" --port="${MYSQL_PORT:-3306}" \
  --user="${MYSQL_USER:-showcase}" --database="${MYSQL_DATABASE:-showcase}"
echo "[恢复] 已导入 $backup"
