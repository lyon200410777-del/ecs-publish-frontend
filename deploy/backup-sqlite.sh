#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname -- "${BASH_SOURCE[0]}")"

RETAIN_DAYS=${RETAIN_DAYS:-7}
if [[ ! $RETAIN_DAYS =~ ^[1-9][0-9]*$ ]]; then
  echo 'RETAIN_DAYS 必须是正整数' >&2
  exit 1
fi

TS=$(date -u +%Y%m%dT%H%M%SZ)
snapshot="/data/backups/showcase-${TS}.db"
# 在线库使用 WAL，由应用生成一致快照。备份目录只允许容器用户访问。
docker exec ecs-publish-frontend /usr/local/bin/ecs-showcase backup -out "$snapshot"
docker exec ecs-publish-frontend sh -c 'test -s "$1"' sh "$snapshot" || {
  echo "[错误] 快照不存在或为空：$snapshot" >&2
  exit 1
}
docker exec ecs-publish-frontend find /data/backups -maxdepth 1 -type f \
  -name 'showcase-*.db' -mmin "+$((RETAIN_DAYS * 1440))" -delete
echo "[备份] .$snapshot"
