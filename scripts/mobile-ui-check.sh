#!/usr/bin/env bash
# Ptilo 移动端 UI 体检：JVM 组件级布局回归（无需设备）+（可选）已连接设备冒烟。
set -euo pipefail
cd "$(dirname "$0")/.."

REPORT_DIR="build/reports/mobile-ui"
mkdir -p "$REPORT_DIR"

echo "==> [1/2] JVM Compose UI 布局回归（手机/平板/横屏尺寸矩阵）"
./gradlew :shared:jvmTest --tests '*PtiloScrollAway*' --rerun --console=plain

JVM_REPORT="shared/build/reports/tests/jvmTest/index.html"
if [ -f "$JVM_REPORT" ]; then
  cp "$JVM_REPORT" "$REPORT_DIR/jvm-ui.html" 2>/dev/null || true
fi

echo "==> [2/2] 检测已连接的 Android 设备"
DEVICE_COUNT=$(command -v adb >/dev/null 2>&1 \
  && adb devices | awk 'NR>1 && $2=="device" {c++} END {print c+0}' \
  || echo 0)

if [ "${DEVICE_COUNT:-0}" -gt 0 ]; then
  echo "发现 ${DEVICE_COUNT} 台设备，运行 Android instrumented 测试（如有）。"
  ./gradlew :androidApp:connectedFossDebugAndroidTest --console=plain || {
    echo "设备层未通过或尚无 instrumented 用例；JVM 层结果仍然有效。"
  }
else
  echo "未发现设备，跳过设备层（JVM 层已覆盖尺寸矩阵）。"
fi

echo "完成。报告：${JVM_REPORT}"
