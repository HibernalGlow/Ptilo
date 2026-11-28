# Ptilo 跨平台视频播放与 Web 过盾方案评估及模块化架构

## 1. 跨平台视频播放方案评估：`open-ani/mediamp` vs `kdroidFilter/ComposeMediaPlayer`

结合 Ptilo 当前技术栈（Kotlin Multiplatform Android + Desktop JVM、AGP 9.4.0、CMP `1.13.0-beta02`、`compileSdk 37`、GPL-3.0）以及 Booru 站点的核心视频格式需求（**WebM/VP9** + MP4），对两个候选开源库进行对比：

| 评估维度 | [open-ani/mediamp](https://github.com/open-ani/mediamp)（`0.5.1`） | [kdroidFilter/ComposeMediaPlayer](https://github.com/kdroidFilter/ComposeMediaPlayer)（`0.11.4`） |
| :--- | :--- | :--- |
| **WebM (VP8/VP9) 跨端支持** | **Desktop (MPV) ✅ + Android (ExoPlayer) ✅**（桌面内置 `libmpv` + `FFmpeg` + `dav1d` AV1，全平台通吃 WebM / MP4 / MKV） | Android ✅ / Linux ✅，但 **macOS / iOS 走 AVFoundation 不原生支持 WebM ❌** |
| **桌面端后端与零安装依赖** | 内置 `libmpv` + `FFmpeg` 原生运行库（`mediamp-mpv-runtime-<os>-<arch>`），硬件解码 VideoToolbox / D3D11VA / VAAPI | macOS AVFoundation / Windows Media Foundation / Linux GStreamer |
| **Android 后端** | Media3 ExoPlayer（支持 WebM / MP4 / HLS） | Media3 ExoPlayer |
| **CMP / AGP / SDK 兼容性** | `0.4.0–0.5.1` 基于公开 `LocalAwtWindow` API，明确面向 **CMP 1.12+ / AGP 9 / Gradle 9 / compileSdk 37** | 已升级至 CMP 1.12 / compileSdk 37 |
| **状态模型与单测能力** | 三轴原子快照 `PlayerState`（`mediaStatus` / `playWhenReady` / `isBuffering`）+ `mediamp-test` 脚本化单测玩家 | 常规状态持有者 |
| **开源协议兼容性** | 代码 Apache-2.0；macOS/Windows/Android runtime 为 Apache-2.0 + LGPL-2.1+，Linux runtime 为 GPL-3.0 —— 与 Ptilo **GPL-3.0 完全兼容** | MIT |

### 选型与模块化落地（`:infrastructure:media-player`）
- **正式接入 [open-ani/mediamp](https://github.com/open-ani/mediamp) `0.5.1`**：
  - 新建独立 KMP 模块 `:infrastructure:media-player`（封装 `org.openani.mediamp:mediamp-all:0.5.1`），定义零耦合端口 `PtiloVideoPlayerBackend`、`PtiloVideoPlaybackSnapshot`、`LocalPtiloVideoPlayerBackend` 与默认实现 `MediampVideoPlayerBackend`。
  - `desktopApp` 按宿主机架构自动引入 `org.openani.mediamp:mediamp-mpv-runtime-<os>-<arch>:0.5.1` 原生硬解运行时。
  - `desktopApp/Main.kt` 与 `androidApp/MainActivity.kt` 通过 `CompositionLocalProvider(LocalPtiloVideoPlayerBackend provides MediampVideoPlayerBackend)` 注入；`shared` 中 `PtiloExpressiveVideoPlayer` 提供 Material 3 Expressive 播控 UI（波浪缓冲条、交互式进度拖拽、播放/暂停形变胶囊、静音、循环、倍速与下载操作），透传 Booru 站点的 `Referer` / `Cookie` / `User-Agent`，并具备异常时降级至封面与下载卡片的故障隔离能力。

---

## 2. WebView 网页过盾与 Cookie 同步模块化设计

针对受 Cloudflare / 站点登录墙保护的 Booru 站点（如 Gelbooru / Yande.re / Danbooru）：
1. **配置模型与网络注入**：`BooruSiteConfig.cookieHeader` 与 `customUserAgent` 自动注入 `BooruNetworkSupport.executeBooruGet`、`BooruDownloadManager` 及视频播放请求头。
2. **跨平台解耦 `PtiloBooruWebVerifyDialog`（`expect/actual` + `LocalPtiloDesktopWebVerifyLauncher`）**：
   - **Android 端**：内置原生 `android.webkit.WebView` 的 MD3E 弹窗，提供顶部 URL 胶囊、实时 Cookie 数量徽章、加载波浪进度条（`LinearWavyProgressIndicator`）、刷新按钮与一键提取 `CookieManager` + `userAgentString`。
   - **Desktop JVM 端**：通过 `LocalPtiloDesktopWebVerifyLauncher` 复用 `desktopApp` 内置 JavaFX `WebView`（`PtiloBooruEmbeddedVerifyBrowser`），借助 `java.net.CookieManager` 自动捕获含 `HttpOnly`（如 `cf_clearance`）在内的完整 Cookie 与 `User-Agent`；同时保留「系统浏览器打开 + 手动粘贴」降级路径与「即时连通性检测」按钮。

---

## 3. 下载队列 Room 持久化与 HTTP `Range` 断点续传

- **Room 数据库 v12 → v13（`PTILO_MIGRATION_12_13`）**：新增 `ptilo_booru_download_tasks` 表，并在 `PtiloSharedModule.kt` 中向 Koin 注册 `BooruDownloadTaskRepository` 与 `MultiSourceKeepRepository`，重启应用后自动恢复历史队列并将上次未完成任务转为 `PAUSED`。
- **HTTP `Range` 暂停与续传**：暂停时取消网络流并保留磁盘 `.part` 临时文件；恢复时携带 `Range: bytes=<partSize>-`，支持 `206 Partial Content` 追加写入与 `200 OK` / `416` 安全回退。
- **主「下载中心」统一融合**：通过 `BooruGlobalDownloadHub` 与 `PtiloBooruDownloadsBridge`（含 `rememberBooruDownloadSummary`）将 Booru 队列无缝并入 `PtiloDownloadsPage`，同步驱动顶部三联指标卡、来源 Tab 计数与「全部断点续传」操作。
