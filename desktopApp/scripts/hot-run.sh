#!/usr/bin/env bash
set -euo pipefail

cd -- "$(dirname -- "${BASH_SOURCE[0]}")/../.."

if [[ $(uname -s) == Darwin ]]; then
    # A reused daemon can leave AppKit initialization waiting and show only a Dock icon.
    set -- --no-daemon "$@"
fi

# Continuous Gradle builds can fail to reload the task graph from the configuration cache.
# Set this on both the launcher and the Gradle process spawned by Compose Hot Reload.
export GRADLE_OPTS="${GRADLE_OPTS:+$GRADLE_OPTS }-Dorg.gradle.configuration-cache=false"
exec ./gradlew :desktopApp:hotRun --auto -Pcompose.reload.gradle.build.optimize=false "$@"
