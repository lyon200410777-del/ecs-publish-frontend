#!/usr/bin/env bash
set -Eeuo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "${SCRIPT_DIR}"

ENV_FILE="${SCRIPT_DIR}/.env"
LAST_GOOD_FILE="${SCRIPT_DIR}/.last_good_tag"

if [[ ! -f "${ENV_FILE}" ]]; then
  echo "[ERROR] Missing ${ENV_FILE}." >&2
  exit 1
fi

# shellcheck disable=SC1090
source "${ENV_FILE}"

TARGET_TAG="${1:-}"
if [[ -z "${TARGET_TAG}" ]]; then
  if [[ ! -f "${LAST_GOOD_FILE}" ]]; then
    echo "[ERROR] No tag specified and ${LAST_GOOD_FILE} does not exist." >&2
    echo "Usage: bash rollback.sh [target_tag]" >&2
    exit 1
  fi
  TARGET_TAG="$(tr -d '[:space:]' < "${LAST_GOOD_FILE}")"
fi

if [[ -z "${TARGET_TAG}" ]]; then
  echo "[ERROR] Target rollback tag is empty." >&2
  exit 1
fi

echo "[INFO] Rolling back ecs-publish-frontend to tag: ${TARGET_TAG}"
SKIP_PULL_IF_LOCAL=true VERIFY_VERSION="${VERIFY_VERSION:-true}" bash "${SCRIPT_DIR}/deploy.sh" "${TARGET_TAG}"
