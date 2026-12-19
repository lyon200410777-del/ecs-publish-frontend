#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname -- "${BASH_SOURCE[0]}")"
umask 077

LAST_GOOD=.last_good_release.json
NEW_TAG=${1:-}
MODE=${DEPLOY_MODE:-deploy}
SECONDS=0

die() { echo "[错误] $*" >&2; exit 1; }
valid_tag() { [[ $1 =~ ^[A-Za-z0-9_][A-Za-z0-9_.-]{0,99}$ ]]; }
compose() { docker compose --env-file "$ENV_FILE" "$@"; }
reject_symlink() {
  [[ ! -L $1 ]] || die "拒绝使用符号链接：$1"
}

if (( $# != 1 )) || ! valid_tag "$NEW_TAG"; then
  die '用法：bash deploy.sh <标签>，标签最多 100 字符，首字符为字母、数字或下划线'
fi
[[ $MODE == deploy || $MODE == rollback ]] || die 'DEPLOY_MODE 必须是 deploy 或 rollback'
for tool in docker curl python3 flock; do
  command -v "$tool" >/dev/null || die "缺少命令：$tool"
done
reject_symlink .runtime.env.lock
exec 9>>.runtime.env.lock
flock -n 9 || die '本目录已有发布或恢复在运行'
reject_symlink .runtime.env
reject_symlink "$LAST_GOOD"
reject_symlink ./data
reject_symlink ./data/release-fallback.jsonl
[[ -f .env ]] || die '请先复制 .env.example 为 .env 并填写配置'
[[ -d ./data/uploads ]] || die '请先按 README 创建 ./data/uploads'
mkdir -p ./data

# 使用 Compose 的 dotenv 解析规则，保留单引号内的 BCrypt 哈希。
unset IMAGE_TAG ACR_IMAGE_REPO ACR_REPOSITORY BIND_ADDR HOST_PORT MYSQL_HOST MYSQL_PORT \
  MYSQL_DATABASE MYSQL_USER MYSQL_PASSWORD APP_ORIGIN APP_REQUIRE_HTTPS_ORIGIN \
  APP_ADMIN_USERNAME APP_ADMIN_PASSWORD_HASH APP_DEPLOY_TOKEN \
  APP_TLS_PROBE_ENABLED APP_TLS_PROBE_CONNECT_HOST APP_TLS_PROBE_PORT APP_TLS_PROBE_SNI_HOST
VERIFY_VERSION=$(sed -n 's/^VERIFY_VERSION=//p' .env | tail -n 1)
VERIFY_VERSION=${VERIFY_VERSION:-true}
[[ $VERIFY_VERSION == true || $VERIFY_VERSION == false ]] || die 'VERIFY_VERSION 只能是 true 或 false'
DRAFT=
STATE_DRAFT=
trap 'rm -f -- "$DRAFT" "$STATE_DRAFT"' EXIT
write_config() {
  # 首次激活和自动回滚各用独占的新文件，已移走的临时路径不能再次打开写入。
  if [[ -n $DRAFT ]]; then
    rm -f -- "$DRAFT" || return 1
  fi
  DRAFT=$(mktemp .runtime.env.XXXXXX) || return 1
  {
    cat .env && printf '\nIMAGE_TAG=%s\n' "$1"
  } > "$DRAFT" && chmod 0600 "$DRAFT"
}

write_config "$NEW_TAG"
ENV_FILE=$DRAFT
config=$(compose config --format json | python3 -c '
import json, sys
app = json.load(sys.stdin)["services"]["app"]
port = app["ports"][0]
host = port.get("host_ip", "127.0.0.1")
if host in ("0.0.0.0", "::"):
    host = "127.0.0.1"
if ":" in host and not host.startswith("["):
    host = f"[{host}]"
token = app["environment"]["APP_DEPLOY_TOKEN"]
if any(ch in token for ch in "\r\n"):
    sys.exit("APP_DEPLOY_TOKEN must be a single line")
print(app["image"].rsplit(":", 1)[0])
published = port["published"]
print(f"http://{host}:{published}")
print(token)
') || die '无法读取 Compose 配置'
{
  read -r ACR_IMAGE_REPO
  read -r BASE_URL
  IFS= read -r APP_DEPLOY_TOKEN || APP_DEPLOY_TOKEN=
} <<< "$config"
unset config

probe() { curl --noproxy '*' -fsS --max-time 3 "$BASE_URL$1"; }
api_ok() {
  python3 -c '
import json, sys
payload = json.load(sys.stdin)
code = payload.get("code")
ok = type(code) is int and code == 0
if len(sys.argv) > 1:
    ok = ok and payload["data"]["ok"] is True
sys.exit(0 if ok else 1)
' "$@"
}

healthy() {
  local health version
  health=$(probe /healthz 2>/dev/null) && [[ $health == ok ]] || return 1
  probe /api/v1/readyz 2>/dev/null | api_ok ready 2>/dev/null || return 1
  version=$(probe /build-info.json 2>/dev/null | python3 -c '
import json, sys
version = json.load(sys.stdin)["version"]
if not isinstance(version, str) or not version:
    sys.exit(1)
print(version)
' 2>/dev/null) || return 1
  [[ $VERIFY_VERSION == false || $version == "$1" ]]
}

wait_for_app() {
  local attempt
  for attempt in {1..30}; do
    if healthy "$1"; then return 0; fi
    sleep 2
  done
  echo "[错误] $1 健康检查或版本校验失败" >&2
  return 1
}

image_digest() {
  local ref
  ref=$(docker image inspect -f '{{if .RepoDigests}}{{index .RepoDigests 0}}{{else}}{{.Id}}{{end}}' "$1") || return 1
  printf '%s\n' "${ref##*@}"
}

read_last_good() {
  [[ -f $LAST_GOOD ]] || return 0
  python3 -c '
import json, sys
state = json.load(sys.stdin)
print(state["tag"], state.get("imageId", ""), sep="\n")
' < "$LAST_GOOD"
}

remember_previous() {
  local running app_id ref saved
  PREV_TAG= PREV_ID=
  app_id=$(compose ps -q app)
  if [[ -n $app_id ]]; then
    running=$(docker inspect -f '{{.Config.Image}} {{.Image}}' "$app_id")
    read -r ref PREV_ID <<< "$running"
    PREV_TAG=${ref##*:}
    if [[ $ref == "$ACR_IMAGE_REPO:"* ]] && valid_tag "$PREV_TAG" && healthy "$PREV_TAG"; then return 0; fi
  fi
  saved=$(read_last_good)
  {
    read -r PREV_TAG
    read -r PREV_ID || true
  } <<< "$saved"
  if valid_tag "$PREV_TAG" && [[ -z $PREV_ID ]]; then
    PREV_ID=$(docker image inspect -f '{{.Id}}' "$ACR_IMAGE_REPO:$PREV_TAG" 2>/dev/null || true)
  fi
  if ! valid_tag "$PREV_TAG" || [[ ! $PREV_ID =~ ^sha256:[0-9a-f]{64}$ ]]; then
    PREV_TAG= PREV_ID=
  fi
}

save_last_good() {
  local tag=$1 id=$2 digest
  digest=$(image_digest "$id")
  STATE_DRAFT=$(mktemp "$LAST_GOOD.XXXXXX")
  printf '{"tag":"%s","digest":"%s","imageId":"%s"}\n' "$tag" "$digest" "$id" > "$STATE_DRAFT"
  reject_symlink "$LAST_GOOD"
  mv -fT -- "$STATE_DRAFT" "$LAST_GOOD"
  STATE_DRAFT=
}

activate() {
  local tag=$1
  write_config "$tag" || return 1
  reject_symlink .runtime.env
  mv -fT -- "$DRAFT" .runtime.env || return 1
  DRAFT=
  ENV_FILE=.runtime.env
  if ! compose up -d --remove-orphans --pull never app; then
    echo "[错误] Compose 启动 $tag 失败" >&2
    return 1
  fi
  wait_for_app "$tag"
}

record_release() {
  [[ -n $APP_DEPLOY_TOKEN ]] || return 0
  local tag=$1 digest=$2 status=$3 note=$4 payload
  payload=$(python3 -c '
import json, sys
tag, digest, status, note, seconds = sys.argv[1:]
print(json.dumps(dict(version=tag, imageDigest=digest, status=status, note=note,
                      durationSec=int(seconds))))
' "$tag" "$digest" "$status" "$note" "$SECONDS")
  if curl --noproxy '*' -fsS --max-time 5 -H @- -H 'Content-Type: application/json' \
      --data-binary "$payload" "$BASE_URL/api/v1/internal/releases" \
      <<< "X-Deploy-Token: $APP_DEPLOY_TOKEN" | api_ok 2>/dev/null; then
    return 0
  fi
  echo '[警告] 发版接口写入失败，追加到 ./data/release-fallback.jsonl' >&2
  reject_symlink ./data
  reject_symlink ./data/release-fallback.jsonl
  printf '%s,"deployedAt":"%s"}\n' "${payload%?}" "$(date -u +%FT%TZ)" >> ./data/release-fallback.jsonl
}

prune_images() {
  local previous=$1 tag
  while IFS= read -r tag; do
    valid_tag "$tag" || continue
    [[ $tag == "$NEW_TAG" || $tag == "$previous" ]] && continue
    docker image rm "$ACR_IMAGE_REPO:$tag" || echo "[警告] 未清理 $tag" >&2
  done < <(docker image ls "$ACR_IMAGE_REPO" --format '{{.Tag}}')
}

auto_rollback() {
  if [[ -n $PREV_ID && ( $PREV_ID != "$NEW_ID" || $PREV_TAG != "$NEW_TAG" ) ]]; then
    if docker image tag "$PREV_ID" "$ACR_IMAGE_REPO:$PREV_TAG" && activate "$PREV_TAG"; then
      [[ -f $LAST_GOOD ]] || save_last_good "$PREV_TAG" "$PREV_ID"
      record_release "$NEW_TAG" "$DIGEST" rolled_back "Automatic rollback to $PREV_TAG"
      echo "[回滚] 已恢复 $PREV_TAG，本次发布失败" >&2
      return
    fi
    record_release "$NEW_TAG" "$DIGEST" failed "Automatic rollback to $PREV_TAG failed"
  else
    record_release "$NEW_TAG" "$DIGEST" failed 'Deployment failed, no rollback target'
  fi
  echo '[错误] 应用未恢复，请检查 docker compose --env-file .runtime.env logs app' >&2
}

remember_previous
IMAGE="$ACR_IMAGE_REPO:$NEW_TAG"
if [[ ${SKIP_PULL_IF_LOCAL:-false} != true ]] || ! docker image inspect "$IMAGE" >/dev/null 2>&1; then
  docker pull "$IMAGE"
fi
NEW_ID=$(docker image inspect -f '{{.Id}}' "$IMAGE")
DIGEST=$(image_digest "$IMAGE")

echo "[部署] $IMAGE ($DIGEST)"
if ! activate "$NEW_TAG"; then
  auto_rollback
  exit 1
fi

KEEP_TAG=$PREV_TAG
if [[ -n $PREV_ID && $PREV_TAG != "$NEW_TAG" ]]; then
  save_last_good "$PREV_TAG" "$PREV_ID"
elif [[ -f $LAST_GOOD ]]; then
  saved=$(read_last_good)
  KEEP_TAG=${saved%%$'\n'*}
else
  save_last_good "$NEW_TAG" "$NEW_ID"
fi

if [[ $MODE == rollback ]]; then
  if [[ -n $PREV_ID && $PREV_ID != "$NEW_ID" ]]; then
    record_release "$PREV_TAG" "$(image_digest "$PREV_ID")" rolled_back "Manual rollback to $NEW_TAG"
  fi
  record_release "$NEW_TAG" "$DIGEST" live 'Manual rollback'
else
  record_release "$NEW_TAG" "$DIGEST" live 'ECS deployment'
fi
prune_images "$KEEP_TAG"
echo "[完成] $IMAGE"
