#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname -- "${BASH_SOURCE[0]}")"
umask 077

RETAIN_DAYS=${RETAIN_DAYS:-7}
[[ $RETAIN_DAYS =~ ^[1-9][0-9]{0,5}$ ]] || { echo 'RETAIN_DAYS 必须是正整数' >&2; exit 1; }
[[ -f .env ]] || { echo '请先配置 .env' >&2; exit 1; }

# 沿用 Compose 的 dotenv 解析，保留密码中的引号与特殊字符语义。
unset MYSQL_DATABASE MYSQL_USER MYSQL_PASSWORD MYSQL_PORT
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

mkdir -p ./data/backups
tmp=$(mktemp "./data/backups/.showcase-$(date -u +%Y%m%dT%H%M%SZ)-XXXXXX")
trap 'rm -f -- "$tmp"' EXIT
MYSQL_PWD="$MYSQL_PASSWORD" mysqldump --protocol=TCP --host="${MYSQL_BACKUP_HOST:-127.0.0.1}" \
  --port="${MYSQL_PORT:-3306}" --user="${MYSQL_USER:-showcase}" \
  --single-transaction --routines --triggers --no-tablespaces --set-gtid-purged=OFF \
  -- "${MYSQL_DATABASE:-showcase}" | gzip -c > "$tmp"
bytes=$(gzip -dc -- "$tmp" | wc -c)
(( bytes > 0 )) || { echo '[错误] MySQL 备份为空' >&2; exit 1; }

name=${tmp##*/}
backup="./data/backups/${name#.}.sql.gz"
mv -- "$tmp" "$backup"
find ./data/backups -maxdepth 1 -type f -name 'showcase-*.sql.gz' \
  -mmin "+$((RETAIN_DAYS * 1440))" -delete
echo "[备份] $backup"
