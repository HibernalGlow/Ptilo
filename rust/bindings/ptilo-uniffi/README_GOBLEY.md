# `ptilo-uniffi` — Gobley + UniFFI 接入指南（CMP Android + CMP Desktop JVM）

本 crate 是原版 Ptilo（Compose Multiplatform）接入 `ptilo-core` 的薄绑定壳，对应 **ADR-0018**：

1. **Android 端**：通过 Gobley Gradle 插件自动调用 `cargo build --target aarch64-linux-android`，产出 `libptilo_uniffi.so` 并生成 `androidMain` Kotlin 绑定（底层走 JNA/JNI，无需手写 JNI）。
2. **CMP Desktop（macOS / Windows / Linux）**：通过 Gobley 自动编出 `.dylib` / `.dll` / `.so` 并经 JNA 暴露至 `jvmMain`，不另起独立后台服务进程。
3. **接入方式**：在 `vendor/ptilo` 对应 KMP 模块 `build.gradle.kts` 应用 `dev.gobley.cargo` + `dev.gobley.uniffi` 插件，将 `packageDirectory` 指向 `rust/bindings/ptilo-uniffi`，并由各 UseCase 的 `BackendSelector` 在原 Kotlin 实现与 `ptilo-uniffi` 之间按能力域切流。
