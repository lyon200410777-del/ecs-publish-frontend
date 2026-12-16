#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname -- "${BASH_SOURCE[0]}")"

if (( $# > 1 )); then
  echo '用法：bash rollback.sh [标签]' >&2
  exit 1
fi
target=${1:-}
if [[ -z $target ]]; then
  if [[ ! -f .last_good_release.json ]]; then
    echo '没有上一版记录，请指定目标：bash rollback.sh <标签>' >&2
    exit 1
  fi
  target=$(python3 -c 'import json, sys; print(json.load(sys.stdin)["tag"])' < .last_good_release.json)
fi

# 复用发布校验和记录流程，只切换镜像，保留当前 SQLite 数据。
SKIP_PULL_IF_LOCAL=true DEPLOY_MODE=rollback exec bash ./deploy.sh "$target"
