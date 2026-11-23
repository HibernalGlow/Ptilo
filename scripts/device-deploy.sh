#!/usr/bin/env bash
# Ptilo 手机端按需部署：源码变化后构建并覆盖安装 debug 包（会重启应用，不保留状态）。
#
# 用法：
#   scripts/device-deploy.sh            # 监听 shared/src 与 androidApp/src，变化后部署
#   scripts/device-deploy.sh --once     # 只构建并安装一次
#   ANDROID_SERIAL=<serial> scripts/device-deploy.sh
#
# Tailscale 真机：先 adb connect <手机 Tailscale IP>:5555，确认 adb devices 显示 device 后运行。
# 桌面端的秒级热更新用 ./gradlew :desktopApp:hotRun；本脚本只负责真机验证。
set -euo pipefail
cd "$(dirname "$0")/.."

TASK=":androidApp:installFossDebug"
ONCE=0
[ "${1:-}" = "--once" ] && ONCE=1

command -v adb >/dev/null 2>&1 || { echo "错误：未找到 adb" >&2; exit 1; }

device_count() {
  adb devices | awk 'NR > 1 && $2 == "device" { c++ } END { print c + 0 }'
}

if [ "$(device_count)" -eq 0 ]; then
  echo "错误：没有已授权的设备。Tailscale 真机先执行：" >&2
  echo "  adb connect <手机 Tailscale IP>:5555" >&2
  exit 1
fi

deploy() {
  local started
  started=$(date +%s)
  echo "==> $(date '+%H:%M:%S') 构建并覆盖安装 ${TASK}"
  if ./gradlew "$TASK" --console=plain; then
    echo "==> 完成，用时 $(( $(date +%s) - started ))s（应用已重启，状态不保留）"
  else
    echo "==> 构建或安装失败，修正后保存即可重试" >&2
  fi
}

if [ "$ONCE" -eq 1 ]; then
  deploy
  exit 0
fi

command -v fswatch >/dev/null 2>&1 || {
  echo "错误：需要 fswatch，安装：brew install fswatch" >&2
  exit 1
}

echo "==> 监听 shared/src 与 androidApp/src（Ctrl-C 退出）"
# -o 合并事件突发，-l 1.0 秒延迟以合并连续保存；只监听源码目录，避免 Gradle 写 build/ 触发回环。
fswatch -o -l 1.0 shared/src androidApp/src | while read -r _; do
  deploy || true
done
