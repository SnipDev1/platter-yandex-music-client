#!/usr/bin/env bash
set -euo pipefail

PROJECT_DIR="/home/snip/platter-stats"
BACKUP_DIR="${PROJECT_DIR}/backups"
mkdir -p "${BACKUP_DIR}"
chmod 700 "${BACKUP_DIR}"

source "${PROJECT_DIR}/.env"
TS=$(date -u +"%Y%m%d_%H%M%S")
OUT_FILE="${BACKUP_DIR}/platter_stats_${TS}.dump"

cd "${PROJECT_DIR}"
docker compose exec -T db pg_dump -U "${POSTGRES_USER:-platter}" -d platter_stats -Fc > "${OUT_FILE}.tmp"
chmod 600 "${OUT_FILE}.tmp"
mv "${OUT_FILE}.tmp" "${OUT_FILE}"

# Keep last 14 backups
ls -1t "${BACKUP_DIR}"/platter_stats_*.dump 2>/dev/null | tail -n +15 | xargs -r rm -f
