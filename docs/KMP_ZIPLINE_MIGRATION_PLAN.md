# Ptilo KMP 跨平台架构迁移与 Cash App Zipline 插件体系实施计划

> 审计基准分支：`feat/tomato-base`
> 工具链版本：`Kotlin 2.4.20` · `AGP 9.4.0` · `Compose Multiplatform 1.13.0-beta02` · `Koin 4.2.2` · `Room 3.0.3` · `kotlinx-serialization-json 1.8.0` · `kotlinx-coroutines 1.11.0`

---

## 一、仓库现状审计

### 1.1 当前模块与源集分布

| 模块 | 当前插件 | 源集 | 当前职责与问题 |
| --- | --- | --- | --- |
| `:shared` | `kotlin-multiplatform` + `android-kotlin-multiplatform-library` + `compose-multiplatform` | `commonMain`, `androidMain`, `jvmMain`, `jvmTest` | 已是标准 KMP + CMP 模块，承载 Tomato M3E 底座、主题与资源，但尚未承载 Ptilo 共享业务 UI |
| `:core:contracts` | `kotlin-jvm` + `kotlin-serialization` | `main`, `test` | 纯 DTO 与序列化契约，**0 个 JVM-only API**，可直接转 KMP `commonMain` |
| `:core:domain` | `kotlin-jvm` + `kotlin-serialization` | `main`, `test` | 领域模型、仓储契约与小说解析器；仅 3 处 JVM 依赖（`System.currentTimeMillis()`、`Repositories.kt` 的 `java.io.File`、`NovelTextParser.parseFile(File)`） |
| `:core:application` | `kotlin-jvm` | `main`, `test` | 全部业务用例（Auth/Pixiv/Download/Settings/Mute/WatchLater/Ugoira/Social）；含 `java.io.File`、`UUID.randomUUID()`、`System.currentTimeMillis()`、`System.getProperty("user.home")` 及 `PixivUgoiraUseCases` 中的 `HttpURLConnection`/`ZipFile` |
| `:infrastructure:config` | `kotlin-jvm` + `kotlin-serialization` | `main`, `test` | `ShaftSettingsCompat` 纯 JSON 序列化/键值读写，**0 个 JVM-only API**，可直接转 KMP `commonMain` |
| `:infrastructure:pixiv-network` | `kotlin-jvm` + `kotlin-serialization` | `main` (+ `upstream/pixiv-shaft` 5 个零 Android 依赖文件) | OkHttp4 + DoH + Shaft `ImageHostManager` / `PixivHeaders` / `IPv4OnlyDns` + `pixiv-login` AAR 提取；OkHttp4 在 Android & JVM 均可原生运行 |
| `:infrastructure:storage` | `kotlin-jvm` | `main`, `test` | `sqlite-jdbc` WAL 存储（`~/.ptilo/ptilo.db`），适合 Desktop / CLI / MCP；Android 需独立 SQLite/SQLiteOpenHelper 或 Room KMP 实现 |
| `:androidApp` | `android-application` | `main`, `foss`, `play` | 当前仅挂载 `:shared`（原 Tomato 番茄钟入口），未接入 Ptilo Core 与共享业务 UI |
| `:desktopApp` | `kotlin-jvm` + `compose-multiplatform` | `main` | 当前承载了全部 40+ 个 Ptilo UI 文件 + JavaFX OAuth WebView + Skia SVG/图片缓存 + Koin `ptiloCoreModule` |
| `:cli` | `kotlin-jvm` + `application` | `main`, `test` | Clikt CLI，复用 Core + Infrastructure + MCP，不加载 Compose |
| `:mcp` | `kotlin-jvm` + `kotlin-serialization` | `main`, `test` | JSON-RPC MCP 工具注册表，依赖 `:core:contracts` 与 `:core:application` |

### 1.2 Core 层 JVM-only API 清单与消除策略

| 文件 | JVM-only API | KMP 迁移方案 |
| --- | --- | --- |
| `core:domain/.../Models.kt` | `System.currentTimeMillis()` | `commonMain` 引入 `expect fun currentTimeMillis(): Long`（`jvmMain` / `androidMain` 分别委托 `System.currentTimeMillis()`） |
| `core:domain/.../Repositories.kt` | `DownloadGateway.downloadFile(..., destFile: File, ...)` | 改为跨平台路径抽象 `destPath: String` + 新增 `PlatformFileSystem` 与 `UgoiraArchiveGateway` 领域接口 |
| `core:domain/.../NovelTextParser.kt` | `parseFile(file: File, ...)` | `commonMain` 保留纯文本 `parse(rawText, ...)`，新增 `parseFilePath(path, fileSystem)`；`jvmMain` 保留 `File` 兼容扩展函数避免破坏现有调用 |
| `core:application/.../DownloadAndSettingsUseCases.kt` | `java.io.File`, `UUID.randomUUID()`, `System.getProperty("user.home")` | 改为注入 `PlatformFileSystem`（默认提供平台实现）+ `expect fun randomUuidString(): String` |
| `core:application/.../PixivUseCases.kt` | `java.io.File`, `System.getProperty("user.home")`, `System.currentTimeMillis()` | 改为使用 `PlatformFileSystem` 与 `currentTimeMillis()` |
| `core:application/.../PixivSocialAndNovelMarkerUseCases.kt` | `java.io.File` | 改为使用 `PlatformFileSystem` 读取本地 TXT |
| `core:application/.../PixivUgoiraUseCases.kt` | `java.io.File`, `HttpURLConnection`, `ZipFile`, `FileOutputStream` | 抽象 `UgoiraArchiveGateway` 接口放入 `core:domain`，由 `infrastructure:pixiv-network` / `infrastructure:platform` 提供真实平台实现 |

---

## 二、Infrastructure 与平台能力迁移策略

1. **网络层 (`:infrastructure:pixiv-network`)**
   - 保留 `upstream/pixiv-shaft` 5 个共享源文件的直接源码映射（`ImageHostManager`、`AppApiTimeouts`、`WebApiTimeouts`、`IPv4OnlyDns`、`PixivHeaders`），确保 `git submodule update --remote` 上游同步能力零损失。
   - OkHttp 4.12 完整兼容 Android 与 JVM，无需重写网络栈；转为 KMP (`jvm()` + `android()`) 或由共同的 JVM/Android OkHttp 实现驱动，绝不向 `core` 泄漏任何 `okhttp3.*` 类型。
2. **文件、下载与平台服务 (`:infrastructure:platform`)**
   - 定义 `PlatformFileSystem`、`PlatformCapabilities`、`PlatformOAuthHandler`、`PlatformExternalOpener` 等跨平台契约。
   - **Desktop (`jvmMain`)**：JVM 文件系统、系统文件对话框、JavaFX WebView OAuth 回调、`Desktop.browse/open`、桌面下载目录与 `~/.ptilo/plugins`。
   - **Android (`androidMain`)**：`Context.filesDir` / SAF / MediaStore、Custom Tabs / Deep Link (`pixiv://`) OAuth 回调、Android Intent 分享与通知。
3. **存储层 (`:infrastructure:storage`)**
   - 统一实现 `core:domain` 的全部 Repository 接口（`AccountRepository`、`TaskRepository`、`SettingsRepository`、`HistoryRepository`、`MuteRepository`、`WatchLaterRepository`）。
   - Desktop / CLI / MCP 继续共用 `~/.ptilo/ptilo.db`（`sqlite-jdbc` WAL，保持 100% 数据互通）；Android 使用原生 Android SQLite (`SQLiteOpenHelper` WAL) 实现同一套表结构与契约。

---

## 三、Cash App Zipline 版本兼容性与插件架构设计

### 3.1 版本兼容性核查（已验证）
- **Cash App Zipline `1.28.0`**（发布于 2026-09-29，Maven Central：`app.cash.zipline:zipline:1.28.0`、`app.cash.zipline:zipline-loader:1.28.0`、Gradle 插件 `app.cash.zipline` `1.28.0`）**官方直接适配 `Kotlin 2.4.20`**（上游 PR #1829），支持 Android (API 23+)、JVM (macOS/Linux/Windows x64 & ARM64) 与 Kotlin/JS Guest。
- Ptilo 当前 `gradle/libs.versions.toml` 恰好为 `kotlin = "2.4.20"`、`agp = "9.4.0"`，**无需升级或降级任何工具链版本**。

### 3.2 模块分层（严格解耦）
- **通用插件框架（零 Ptilo / Pixiv / Compose 依赖，可独立复用）**：
  - `:plugin-system:api` — `PluginManifest` (`plugin.json`)、语义化版本兼容校验、权限枚举/声明、能力协商 (`HostCapabilities`)、`PluginLifecycleState`、通用 `PluginCoreService : ZiplineService`。
  - `:plugin-system:zipline` — Zipline Runtime 封装、单插件独立单线程 `ExecutorCoroutineDispatcher`、本地 `.ptplugin` 解压后的 `manifest.zipline.json` + `*.zipline` 加载、`bind<T>()` / `take<T>()`、异常隔离与 `close()` 资源彻底释放。
  - `:plugin-system:manager` — `.ptplugin`（ZIP）安全解包（防路径穿越 Zip Slip + ZIP Bomb 大小/文件数上限 + SHA-256 哈希校验 + 签名验证预留）、本地/GitHub Release URL 安装、启用/禁用、更新与权限变更二次确认、回滚与目录管理（Desktop/CLI/MCP 共用 `~/.ptilo/plugins`）。
- **Ptilo 业务插件适配层**：
  - `:plugins:ptilo-api` — 跨平台（含 JS Target）DTO 与 `ZiplineService` 协议，覆盖 9 类逻辑扩展点：Commands、Search Providers、Search Query Transformers、Filters、Sorters/Ranking、Work Actions、Events、Scoped Storage、MCP Tools；严禁跨边界传递 Composable 或 Token。
  - `:plugins:ptilo-host` — 将 `plugins:ptilo-api` 桥接到 `core:application`、权限守卫（读写分离、写入类操作显式授权）、独立插件 KV 存储与 `mcp` 工具注册表。
- **端到端示例插件工程**：
  - `examples/ptilo-sample-plugin`（独立 Kotlin/JS + `app.cash.zipline` 工程 + 轻量 `.ptplugin` 打包任务），演示 `Zipline.get()` / `take<T>()` / `bind<T>()`，验证 Desktop / Android / CLI / MCP 加载、业务调用与卸载释放。

---

## 四、分阶段实施路线

1. **Phase 2 (`core:contracts`, `core:domain`, `core:application`, `infrastructure:config`)**：转为 KMP（`commonMain` + `jvmMain` + `androidMain`），消除 `commonMain` 全部 JVM 依赖并跑通编译与单测。
2. **Phase 3 (`infrastructure:platform`, `infrastructure:pixiv-network`, `infrastructure:storage`)**：抽象平台文件系统、动图归档与原生能力，补齐 Android 与 JVM 实现。
3. **Phase 4 (`shared`, `androidApp`, `desktopApp`, `cli`, `mcp`)**：收敛共享 UI/状态到 `shared/commonMain`，Android 与 Desktop 变为薄 Composition Root 入口，CLI/MCP 保持零 Compose 依赖复用同一 Core。
4. **Phase 5 (`plugin-system:*`, `plugins:ptilo-*`)**：实现与 Ptilo 解耦的 Zipline 插件体系、管理器安全校验与 9 类 Ptilo 逻辑扩展点 Host 适配。
5. **Phase 6 (`examples/ptilo-sample-plugin` + 全端测试)**：端到端构建 `.ptplugin` 包并在 JVM/Desktop/Android/CLI/MCP 验证安装、执行、MCP 工具注册与卸载释放。
