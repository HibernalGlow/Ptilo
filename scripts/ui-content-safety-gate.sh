#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

echo "[ui-content-safety-gate] Running Content-Area Safety Gate (400x890dp + 360x800dp)..."
exec ./gradlew :shared:jvmTest \
  --tests '*PtiloContentAreaSafetyGateTest*' \
  --rerun-tasks \
  --console=plain \
  --max-workers=2 \
  "$@"
