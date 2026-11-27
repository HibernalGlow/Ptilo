#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

if [[ "${PTILO_AUDIT_SKIP_CLI_SYNC:-0}" != "1" ]]; then
  echo "[ui-visual-audit] Pulling latest device settings from cloud via Ptilo CLI..."
  if ! ./gradlew :cli:run --args="sync --policy remote" --console=plain --quiet; then
    echo "[ui-visual-audit] WARN: CLI cloud sync failed; falling back to local ~/.ptilo cache (or factory defaults)." >&2
  fi
fi

echo "[ui-visual-audit] Running visual & mobile layout audits..."
exec ./gradlew :shared:jvmTest \
  --tests '*PtiloVisualAudit*' \
  --tests '*PtiloAllScreensPhoneLayoutAuditTest*' \
  --tests '*PtiloScrollAway*' \
  --tests '*SettingsPanesVerificationTest*' \
  --tests '*PtiloLocalRankingPresetSelectionTest*' \
  --console=plain \
  --max-workers=2 \
  "$@"
