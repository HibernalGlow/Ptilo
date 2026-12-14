# Ptilo CMP：Gobley / UniFFI

`libptilo_uniffi` 同时导出 UniFFI 和 FRB，调用同一个 Rust dispatcher。CMP Android 与 Desktop 从 `:core:application` 使用 Gobley 生成的 Kotlin API；业务调用不使用手写 JNI。Android 仅用 JNI 初始化系统证书验证器（需要 `Context`），SQLite 初始化仍使用 Gobley。

## 单独验证 Android 与 JVM 绑定

从 Ptilo 仓库根目录运行。Gradle 的 `:core:rust-bindings` 使用这里的生成源码，通过 `:core:application` 导出。此检查无需构建旧版 CMP 阅读器和网络模块。

```sh
export CARGO_TARGET_DIR=/Volumes/BOX/rossi-target
cargo build --locked --manifest-path rust/Cargo.toml -p ptilo-uniffi
export PTILO_RUST_LIB="$CARGO_TARGET_DIR/debug/libptilo_uniffi.dylib"
./gradlew :core:rust-bindings:compileAndroidMain :core:rust-bindings:telegramSmoke
```

上例使用 macOS 动态库。Linux 与 Windows 请将 `PTILO_RUST_LIB` 设为对应原生库的绝对路径。JVM 测试使用临时数据库，检查挂起调用、未授权发送拒绝及同步入口拒绝，不登录账号。Android 任务只编译，设备行为需另行验证。

## Android arm64 严格测试包

```sh
./script/android/build_rust_strict_apk.sh
```

需要带 `aarch64-linux-android` target 的 Rustup 工具链、Android SDK、NDK 29.0.14206865。脚本在设置了 `PTILO_ANDROID_QA_OUTPUT` 时将 APK 放入对应目录；否则放在 `$CARGO_TARGET_DIR/ptilo-android-qa`。BOX 盘可用时 Rust 缓存默认写入 `/Volumes/BOX/rossi-target`。Gradle 缓存仍位于本机 APFS。

测试包名 `com.hibernalglow.ptilo.rustqa`，独立于正式版。启动必须成功加载 Rust 和打开独立的 app-private SQLite。已切入 Rust 的仓储与网关禁用 Kotlin 回退；尚未切入的能力不在此保证内。该包不会迁移普通版的 Room 数据。在「设置 → 网络」可查看 Rust 日志和运行自检。

在 Android CLI 模拟器或真机上运行仪器测试：

```sh
./script/android/build_rust_strict_apk.sh :androidApp:assembleFossDebugAndroidTest
adb install -r <output>/ptilo-foss-rust-strict.apk
adb install -r androidApp/build/outputs/apk/androidTest/foss/debug/androidApp-foss-debug-androidTest.apk
adb shell am instrument -w com.hibernalglow.ptilo.rustqa.test/androidx.test.runner.AndroidJUnitRunner
```

## 验证真实 Pixiv 接口

游客推荐走 Rust 的公开 `feed.walkthrough`。Pixiv App API 的榜单和热门标签需要已登录账号；没有登录时不要把游客推荐当成榜单数据。

```sh
runner=com.hibernalglow.ptilo.rustqa.test/androidx.test.runner.AndroidJUnitRunner
case_name=org.nsh07.pomodoro.AndroidRustStrictTest
adb shell am instrument -w -e class "$case_name#liveGuestFeedUsesRustWithoutAccount" -e ptiloLiveGuest true "$runner"
# 在应用的「我的 → 立即登录」通过 Pixiv 官方页面授权后执行：
adb shell am instrument -w -e class "$case_name#liveSignedInRecommendationRankingAndTrendingUseRust" -e ptiloLiveAccount true "$runner"
```

第二项从应用私有 SQLite 读取已保存的登录态，不需要把密码、验证码或令牌写到命令行。两项都检查返回了真实条目，且未增加 Kotlin 回退计数。

## 刷新生成物

Rust 导出使用 UniFFI 0.29.4。安装对应生成器 `cargo install --locked gobley-uniffi-bindgen --version 0.3.7`，编译 `ptilo-uniffi` 后，从仓库根目录运行：

```sh
binding=rust/bindings/ptilo-uniffi
gobley-uniffi-bindgen --library --crate ptilo_uniffi \
  --crate-configs "ptilo_uniffi=$binding/uniffi.toml" \
  --out-dir "$binding/generated" <path-to-libptilo_uniffi>
```

桌面端可用 `PTILO_RUST_ENGINE_LIB` 指定 `libptilo_uniffi` 绝对路径；默认从共享 Rust 缓存或工作区探测。
