#!/usr/bin/env bash
set -Eeuo pipefail
cd "$(dirname -- "${BASH_SOURCE[0]}")"

APP=ecs-publish-frontend
LAST_GOOD=.last_good_release.json
NEW_TAG=${1:-}
SECONDS=0

die() { echo "[错误] $*" >&2; exit 1; }
valid_tag() { [[ $1 =~ ^[A-Za-z0-9._-]+$ ]]; }

load_config() {
  [[ -f .env ]] || die '请先复制 .env.example 为 .env 并配置 ACR_IMAGE_REPO'
  # 只读取静态配置，不执行文件内容，也不让外部 IMAGE_TAG 覆盖本次发布。
  unset IMAGE_TAG ACR_IMAGE_REPO ACR_REPOSITORY BIND_ADDR HOST_PORT VERIFY_VERSION
  local key value
  while IFS='=' read -r key value || [[ -n $key ]]; do
    case "$key" in
      ACR_IMAGE_REPO|ACR_REPOSITORY|BIND_ADDR|HOST_PORT|VERIFY_VERSION)
        printf -v "$key" '%s' "$value" ;;
    esac
  done < .env
  [[ -n ${ACR_IMAGE_REPO:-} ]] || die '.env 缺少 ACR_IMAGE_REPO'
  ACR_REPOSITORY=${ACR_REPOSITORY:-hejingyuecs/ecs001}
  BIND_ADDR=${BIND_ADDR:-127.0.0.1}
  HOST_PORT=${HOST_PORT:-8080}
  VERIFY_VERSION=${VERIFY_VERSION:-true}
  [[ $VERIFY_VERSION == true || $VERIFY_VERSION == false ]] || die 'VERIFY_VERSION 只能是 true 或 false'
  local host=$BIND_ADDR
  [[ $host != 0.0.0.0 ]] || host=127.0.0.1
  BASE_URL="http://$host:$HOST_PORT"
}

select_compose() {
  if docker compose version >/dev/null 2>&1; then
    COMPOSE=(docker compose)
  elif command -v docker-compose >/dev/null 2>&1; then
    COMPOSE=(docker-compose)
  else
    die '请安装 Docker Compose v2 或支持 --env-file 的 v1'
  fi
}

compose() { "${COMPOSE[@]}" --env-file .runtime.env "$@"; }

write_runtime() {
  # .env 由主机管理员维护。每次切换只替换临时配置，失败或回滚也不会污染下次发布。
  local tmp
  tmp=$(mktemp .runtime.env.XXXXXX) || return 1
  chmod 0600 "$tmp" || return 1
  printf '%s\n' "ACR_IMAGE_REPO=$ACR_IMAGE_REPO" "ACR_REPOSITORY=$ACR_REPOSITORY" \
    "BIND_ADDR=$BIND_ADDR" "HOST_PORT=$HOST_PORT" "VERIFY_VERSION=$VERIFY_VERSION" \
    "IMAGE_TAG=$1" > "$tmp" && mv -f "$tmp" .runtime.env
}

data_shell() {
  docker run --rm -i --network none --user 10001:10001 --read-only \
    --security-opt no-new-privileges:true --cap-drop ALL \
    --entrypoint /bin/sh -v "$PWD/data:/data" "$ACR_IMAGE_REPO:$NEW_TAG" -c "$1"
}

prepare_data() {
  mkdir -p ./data
  if (( EUID == 0 )); then
    chown 10001:10001 ./data
    chmod u+rwx ./data
  elif ! data_shell 'test -w /data && test -x /data' </dev/null; then
    die '容器 UID 10001 无法写入 ./data。请执行 sudo chown 10001:10001 ./data && sudo chmod u+rwx ./data 后重试'
  fi
}

image_digest() {
  local digest
  digest=$(docker inspect --type image -f '{{if .RepoDigests}}{{index .RepoDigests 0}}{{else}}{{.Id}}{{end}}' "$1") || return 1
  digest=${digest##*@}
  [[ $digest =~ ^sha256:[0-9a-f]{12,}$ ]] || return 1
  printf '%.19s' "$digest"
}

json_field() {
  python3 -c 'import json, sys; print(json.load(sys.stdin)[sys.argv[1]])' "$1"
}

remember_previous() {
  local running ref id digest tmp
  running=$(docker inspect --type container -f '{{if .State.Running}}{{.Config.Image}} {{.Image}}{{end}}' "$APP" 2>/dev/null || true)
  read -r ref id <<< "$running"
  PREV_TAG=''
  if [[ $ref == "$ACR_IMAGE_REPO:"* && $ref != "$ACR_IMAGE_REPO:$NEW_TAG" ]]; then
    PREV_TAG=${ref##*:}
    valid_tag "$PREV_TAG" || die '当前容器的标签无效'
    # 以运行中的镜像 ID 为准，避免同名标签已被重新拉取。
    digest=$(image_digest "$id") || die '无法读取上一版镜像摘要'
    tmp=$(mktemp "$LAST_GOOD.XXXXXX")
    printf '{"tag":"%s","digest":"%s"}\n' "$PREV_TAG" "$digest" > "$tmp"
    mv -f "$tmp" "$LAST_GOOD"
  elif [[ -f $LAST_GOOD ]]; then
    PREV_TAG=$(json_field tag < "$LAST_GOOD")
    valid_tag "$PREV_TAG" || die '回滚文件中的标签无效'
  fi
}

probe() { curl --noproxy '*' -fs --max-time 3 "$BASE_URL$1"; }

healthy() {
  local health version
  health=$(probe /healthz) && [[ $health == ok ]] || return 1
  probe /api/v1/readyz | grep -Eq '"ok"[[:space:]]*:[[:space:]]*true[[:space:]]*[,}]' || return 1
  [[ $VERIFY_VERSION == true ]] || return 0
  version=$(probe /build-info.json | json_field version 2>/dev/null) || return 1
  [[ $version == "$1" ]]
}

start_and_verify() {
  local tag=$1 attempt
  write_runtime "$tag" || return 1
  # 显式处理 up 的非零退出码，否则 set -e 会在执行自动回滚前终止脚本。
  if ! compose up -d --remove-orphans; then
    echo "[错误] Compose 启动 $tag 失败" >&2
    return 1
  fi
  for attempt in {1..15}; do
    if healthy "$tag"; then
      echo "[通过] $tag 已就绪 ($BASE_URL)"
      return 0
    fi
    sleep 2
  done
  echo "[错误] $tag 健康检查或版本校验失败" >&2
  return 1
}

record_release() {
  local status=$1 note=$2 duration=$SECONDS line
  if docker exec "$APP" /usr/local/bin/ecs-showcase record-release \
    -version "$NEW_TAG" -status "$status" -image-digest "$DIGEST" \
    -duration-sec "$duration" -note "$note"; then
    return 0
  fi
  echo '[警告] 数据库记录失败，追加到 ./data/release-fallback.jsonl' >&2
  line=$(printf '{"version":"%s","status":"%s","imageDigest":"%s","durationSec":%d,"note":"%s","deployedAt":"%s"}' \
    "$NEW_TAG" "$status" "$DIGEST" "$duration" "$note" "$(date -u +%FT%TZ)")
  # 非 root 部署用户可能有 Docker 权限，但没有宿主机数据目录的写权限。
  printf '%s\n' "$line" >> ./data/release-fallback.jsonl ||
    data_shell 'cat >> /data/release-fallback.jsonl' <<< "$line" ||
    echo "[错误] 无法保存发布记录：$line" >&2
}

prune_images() {
  local tag
  while IFS= read -r tag; do
    valid_tag "$tag" || continue
    [[ $tag == "$NEW_TAG" || $tag == "$PREV_TAG" ]] && continue
    docker image rm "$ACR_IMAGE_REPO:$tag" || echo "[警告] 未清理 $tag" >&2
  done < <(docker images "$ACR_IMAGE_REPO" --format '{{.Tag}}')
}

auto_rollback() {
  # 仅切换应用镜像，沿用 ./data。恢复旧快照会丢失上线后的写入和发布历史。
  if [[ -z $PREV_TAG || $PREV_TAG == "$NEW_TAG" ]]; then
    record_release failed 'Deployment failed, no rollback target'
    die '没有可回滚的上一版，请检查容器日志'
  fi
  echo "[回滚] $NEW_TAG -> $PREV_TAG" >&2
  if start_and_verify "$PREV_TAG"; then
    record_release rolled_back "Automatic rollback to $PREV_TAG"
    echo "[回滚] 已恢复 $PREV_TAG，本次发布失败" >&2
  else
    record_release failed "Automatic rollback to $PREV_TAG failed"
    die "回滚也失败，请执行 docker logs $APP"
  fi
}

if (( $# != 1 )) || ! valid_tag "$NEW_TAG"; then
  die '用法：bash deploy.sh <标签>，仅允许字母、数字、点、下划线和连字符'
fi
for tool in docker curl python3 flock; do
  command -v "$tool" >/dev/null || die "缺少命令：$tool"
done
# 同一部署目录串行切换，防止两个发布互相覆盖运行配置和回滚基线。
exec 9<docker-compose.yml
flock -n 9 || die '本目录已有发布在运行'
load_config
select_compose
IMAGE="$ACR_IMAGE_REPO:$NEW_TAG"
if [[ ${SKIP_PULL_IF_LOCAL:-false} != true ]] || ! docker image inspect "$IMAGE" >/dev/null 2>&1; then
  docker pull "$IMAGE"
fi
DIGEST=$(image_digest "$IMAGE") || die "无法读取 $IMAGE 的镜像摘要"
prepare_data
remember_previous

echo "[部署] $IMAGE ($DIGEST)"
if ! start_and_verify "$NEW_TAG"; then
  auto_rollback
  exit 1
fi

NOTE='ECS deployment'
if [[ ${DEPLOY_MODE:-deploy} == rollback ]]; then
  NOTE='Manual rollback'
fi
record_release live "$NOTE"
prune_images
echo "[完成] $IMAGE"
