#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname -- "${BASH_SOURCE[0]}")"
umask 077

RETAIN_DAYS=${RETAIN_DAYS:-7}
[[ $RETAIN_DAYS =~ ^[1-9][0-9]{0,5}$ ]] || { echo 'RETAIN_DAYS 必须是正整数' >&2; exit 1; }
[[ -f .runtime.env ]] || { echo '请先部署并生成 .runtime.env' >&2; exit 1; }

mkdir -p ./data/backups
tmp=$(mktemp "./data/backups/.showcase-$(date -u +%Y%m%dT%H%M%SZ)-XXXXXX")
trap 'rm -f -- "$tmp"' EXIT
docker compose --env-file .runtime.env exec -T mysql sh -c '
  export MYSQL_PWD="$MYSQL_ROOT_PASSWORD"
  exec mysqldump -u root --single-transaction --routines --triggers \
    --no-tablespaces --set-gtid-purged=OFF "$MYSQL_DATABASE"
' | gzip -c > "$tmp"
bytes=$(gzip -dc -- "$tmp" | wc -c)
(( bytes > 0 )) || { echo '[错误] MySQL 备份为空' >&2; exit 1; }

name=${tmp##*/}
backup="./data/backups/${name#.}.sql.gz"
mv -- "$tmp" "$backup"
find ./data/backups -maxdepth 1 -type f -name 'showcase-*.sql.gz' \
  -mmin "+$((RETAIN_DAYS * 1440))" -delete
echo "[备份] $backup"
