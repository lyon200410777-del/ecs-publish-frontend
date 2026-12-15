#!/usr/bin/env bash
set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "${SCRIPT_DIR}"

ENV_FILE="${SCRIPT_DIR}/.env"
LAST_GOOD_FILE="${SCRIPT_DIR}/.last_good_tag"

if [[ ! -f "${ENV_FILE}" ]]; then
  echo "[ERROR] Missing ${ENV_FILE}. Copy .env.example to .env and configure ACR_IMAGE_REPO first." >&2
  exit 1
fi

# shellcheck disable=SC1090
source "${ENV_FILE}"

NEW_TAG="${1:-${IMAGE_TAG:-}}"
HOST_PORT="${HOST_PORT:-80}"
VERIFY_VERSION="${VERIFY_VERSION:-true}"

if [[ -z "${ACR_IMAGE_REPO:-}" ]]; then
  echo "[ERROR] ACR_IMAGE_REPO is empty in ${ENV_FILE}." >&2
  exit 1
fi

if [[ -z "${NEW_TAG}" ]]; then
  echo "[ERROR] Usage: bash deploy.sh <image_tag> (e.g. bash deploy.sh 1.0.0)" >&2
  exit 1
fi

compose() {
  if docker compose version >/dev/null 2>&1; then
    docker compose "$@"
  elif command -v docker-compose >/dev/null 2>&1; then
    docker-compose "$@"
  else
    echo "[ERROR] Neither 'docker compose' nor 'docker-compose' is installed." >&2
    exit 1
  fi
}

update_env_tag() {
  local tag="$1"
  local tmp_file="${ENV_FILE}.tmp"
  if grep -q '^IMAGE_TAG=' "${ENV_FILE}"; then
    sed "s|^IMAGE_TAG=.*|IMAGE_TAG=${tag}|" "${ENV_FILE}" > "${tmp_file}"
  else
    cat "${ENV_FILE}" > "${tmp_file}"
    printf '\nIMAGE_TAG=%s\n' "${tag}" >> "${tmp_file}"
  fi
  mv "${tmp_file}" "${ENV_FILE}"
}

check_health() {
  local expected_tag="$1"
  local url_health="http://127.0.0.1:${HOST_PORT}/healthz"
  local url_info="http://127.0.0.1:${HOST_PORT}/build-info.json"

  for attempt in $(seq 1 15); do
    if curl -fsS --max-time 3 "${url_health}" | grep -qx "ok"; then
      if [[ "${VERIFY_VERSION}" == "true" ]]; then
        if curl -fsS --max-time 3 "${url_info}" | grep -q "\"version\": \"${expected_tag}\""; then
          echo "[OK] Health check and version verification (${expected_tag}) passed on attempt ${attempt}."
          return 0
        fi
        echo "[WAIT] /healthz is OK, waiting for /build-info.json version=${expected_tag} (attempt ${attempt}/15)..."
      else
        echo "[OK] Health check passed on attempt ${attempt}."
        return 0
      fi
    else
      echo "[WAIT] Waiting for ${url_health} (attempt ${attempt}/15)..."
    fi
    sleep 2
  done

  return 1
}

cleanup_old_images() {
  local keep_current="${ACR_IMAGE_REPO}:${NEW_TAG}"
  local keep_prev=""
  if [[ -f "${LAST_GOOD_FILE}" ]]; then
    local prev_val
    prev_val="$(tr -d '[:space:]' < "${LAST_GOOD_FILE}")"
    if [[ -n "${prev_val}" ]]; then
      keep_prev="${ACR_IMAGE_REPO}:${prev_val}"
    fi
  fi

  echo "[INFO] Pruning stale images for ${ACR_IMAGE_REPO} (keeping current and previous stable tags)..."
  while IFS= read -r img_ref; do
    [[ -z "${img_ref}" || "${img_ref}" == *"<none>"* ]] && continue
    if [[ "${img_ref}" != "${keep_current}" && "${img_ref}" != "${keep_prev}" ]]; then
      docker rmi "${img_ref}" >/dev/null 2>&1 || true
    fi
  done < <(docker images "${ACR_IMAGE_REPO}" --format '{{.Repository}}:{{.Tag}}')

  docker image prune -f >/dev/null 2>&1 || true
}

CURRENT_RUNNING_IMAGE="$(docker inspect -f '{{.Config.Image}}' ecs-publish-frontend 2>/dev/null || true)"
PREV_TAG=""
if [[ -n "${CURRENT_RUNNING_IMAGE}" && "${CURRENT_RUNNING_IMAGE}" == "${ACR_IMAGE_REPO}:"* ]]; then
  PREV_TAG="${CURRENT_RUNNING_IMAGE##*:}"
elif [[ -n "${IMAGE_TAG:-}" && "${IMAGE_TAG}" != "${NEW_TAG}" ]]; then
  PREV_TAG="${IMAGE_TAG}"
fi

if [[ "${SKIP_PULL_IF_LOCAL:-false}" == "true" ]] && docker image inspect "${ACR_IMAGE_REPO}:${NEW_TAG}" >/dev/null 2>&1; then
  echo "[INFO] Local image ${ACR_IMAGE_REPO}:${NEW_TAG} already exists; skipping docker pull."
else
  echo "[INFO] Pulling target image: ${ACR_IMAGE_REPO}:${NEW_TAG}"
  docker pull "${ACR_IMAGE_REPO}:${NEW_TAG}"
fi

if [[ -n "${PREV_TAG}" && "${PREV_TAG}" != "${NEW_TAG}" ]]; then
  printf '%s\n' "${PREV_TAG}" > "${LAST_GOOD_FILE}"
  echo "[INFO] Recorded rollback baseline (.last_good_tag): ${PREV_TAG}"
fi

echo "[INFO] Deploying ${ACR_IMAGE_REPO}:${NEW_TAG} on port ${HOST_PORT}..."
update_env_tag "${NEW_TAG}"
compose up -d --remove-orphans

if check_health "${NEW_TAG}"; then
  cleanup_old_images
  echo "[SUCCESS] Deployment completed: ${ACR_IMAGE_REPO}:${NEW_TAG}"
  exit 0
fi

echo "[ERROR] Deployment verification failed for tag ${NEW_TAG}!" >&2
if [[ -f "${LAST_GOOD_FILE}" ]]; then
  ROLLBACK_TAG="$(tr -d '[:space:]' < "${LAST_GOOD_FILE}")"
  if [[ -n "${ROLLBACK_TAG}" && "${ROLLBACK_TAG}" != "${NEW_TAG}" ]]; then
    echo "[WARN] Triggering automatic rollback to previous stable tag: ${ROLLBACK_TAG}" >&2
    update_env_tag "${ROLLBACK_TAG}"
    compose up -d --remove-orphans
    if check_health "${ROLLBACK_TAG}"; then
      echo "[WARN] Automatic rollback succeeded -> running ${ACR_IMAGE_REPO}:${ROLLBACK_TAG}" >&2
    else
      echo "[FATAL] Rollback health check also failed! Inspect logs via: docker logs ecs-publish-frontend" >&2
    fi
  fi
fi

exit 1
