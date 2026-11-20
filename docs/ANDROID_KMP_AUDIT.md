# Ptilo Android / KMP 渐进迁移审计

审计日期：2026-11-20。范围：当前工作区（含已有未提交修改），以 `settings.gradle.kts` 中实际启用的 11 个子项目为准。本次只新增审计材料，不迁移实现、不修改已有源码或构建配置。

**结论：保留桌面与 CLI 的 JVM 实现，先清理核心边界，再共享 Ptilo UI；不需要全仓 KMP 化，也没有证据支持先整体替换网络库或桌面数据库。**

本文的“可复用”“可迁移”是源码审计判断，不等于 Android 真机验证通过。现有 Android 包可以构建，但尚未接入 Ptilo 业务。

## 1. 对原建议的必要修正

1. **不是从零搭建 KMP。** `shared/build.gradle.kts:25-35,57-139` 已配置 Android + JVM、Compose Multiplatform、Room、Koin 和平台 source set。可先复用现有 `shared`，没有必要为了模块命名再建一个笼统的 `shared-core`。
2. **Android 入口仍是 Tomato。** `androidApp/build.gradle.kts:139-163` 只声明了 `:shared` 这个项目依赖；`androidApp/src/main/java/org/nsh07/pomodoro/MainActivity.kt:62-89` 调用的是计时器 `AppScreen`。桌面入口 `desktopApp/src/main/kotlin/org/nsh07/pomodoro/Main.kt:85-113` 才调用 `PtiloMainScreen`。
3. **`application` 并非 Android 安全的纯 JVM 业务库。** `core/application/src/main/kotlin/org/ptilo/core/application/PixivUgoiraUseCases.kt:205-241` 直接使用 `javax.imageio` 和 `java.awt.image.BufferedImage`。这不是 JVM target 降级或 Java API desugaring 能解决的问题。
4. **`java.io.File` 要区分目标。** Android 支持 `File`，但它不能直接进入 KMP `commonMain`，也不能代表 SAF 的 `content://` 文档。桌面路径默认值和 Android 公共目录权限还需要单独处理。
5. **SQLite 有两套，不应混为一谈。** Tomato 已有 Room 跨平台数据库；Ptilo 的账号、历史、下载等另用 Xerial JDBC 数据库。现有 Room 并未实现这些 Ptilo Repository。
6. **JLAYER 已有平台隔离。** 它只在 `shared` 的 `jvmMain` 声明，调用也在 JVM 文件中，不是此次 Android 迁移的前置阻塞项。
7. **排序、过滤不是从零设计。** `PixivUseCases.searchIllustrations()` 已承载搜索目标、日期、排序、AI/年龄/尺寸/收藏数及屏蔽过滤。应保留这些规则；确有替换实现需求时再增加策略接口。

## 2. 逐模块清单

成本按相对工作量估计，不是工期承诺：低＝构建/source set/测试迁移为主；中＝少量能力分离及调用点适配；高＝多条平台能力、持久化或 UI 状态边界联动。

| 当前模块 | 构建与关键直接依赖 | Android / commonMain 判断 | 建议与成本 |
| --- | --- | --- | --- |
| `:core:contracts` | JVM 17；serialization JSON | 生产代码仅 Kotlin + serialization；适合优先做 Android JVM 依赖验证及 KMP 化 | 保留 DTO、JSON、错误码与 CLI 契约，迁入 `commonMain`；JUnit 测试另适配；低 |
| `:core:domain` | JVM 17；contracts、coroutines | `File` 对 Android 可用，对 `commonMain` 不可用；模型还使用 `System.currentTimeMillis()` | 下载目的地抽象化，文本解析与文件读取分离，时间来源平台无关化；低至中 |
| `:infrastructure:config` | JVM 17；domain、serialization | `ShaftSettingsCompat.kt` 实际是 JSON/枚举/键值转换，没有文件存取；可共享候选 | 可先原模块 KMP 化；后续再决定归为核心配置编解码还是保留兼容层；低 |
| `:core:application` | JVM 17；domain、contracts、**config** | 含 AWT/ImageIO、文件导出、URL/ZIP、UUID、System；不能整体直接放入 `commonMain`，Android 完整能力也未成立 | 保留业务编排，拆出平台执行能力与配置编解码依赖；中至高 |
| `:infrastructure:pixiv-network` | JVM 17；domain、OkHttp 4.12.0、5 个 Shaft 源文件、运行时提取 pixiv-login AAR 的 classes.jar | OkHttp/JDK 网络 API 具备 Android 复用基础；OAuth 路径、反射、TLS、打包仍需验证；不是 common 代码 | 优先保留 Android/JVM 网络实现，隔离配置来源与落盘；不先换 Ktor；中 |
| `:infrastructure:storage` | JVM 17；domain、config、Xerial sqlite-jdbc 3.47.1.0 | JDBC/native 桌面驱动不是可直接复用的 Android SQLite 实现 | 保留桌面 JDBC，为 Android 实现同一组 Repository；高 |
| `:shared` | KMP Android/JVM；CMP、Room 3、Koin、FileKit；JVM-only JLAYER/SQLite 驱动 | 已有跨平台 UI/主题/资源/数据库底座，但不是 Ptilo 的共享功能层 | 先在此承载共享 Ptilo UI，或有独立职责时再提取专门 UI 模块；中 |
| `:desktopApp` | JVM Compose；shared、3 个 core、3 个 infrastructure；JavaFX | Ptilo UI 与 AWT/JavaFX/Skia/JDBC/直接网络调用混合，不能整目录移动 | 保留入口、窗口、浏览器及桌面服务；分批提取状态/组件；高 |
| `:androidApp` | Android application；shared、Activity、Koin Android、Glance；play 变体另有 RevenueCat | Java/Kotlin target 17，minSdk 26；已有 Android 壳，但无 Ptilo 装配 | 增量接入核心和共享页面；实现应用目录、OAuth、导出和生命周期适配；中至高 |
| `:cli` | JVM 17 application；core、infrastructure、mcp、Clikt | 无需迁移 Android；认证有 AWT 浏览器调用，导出有 File | 保留 JVM 与命令/JSON/退出码契约，作为核心迁移回归消费者；低 |
| `:mcp` | JVM 17；contracts、application | 当前是工具契约注册表，不是独立 MCP 传输服务；不需为 Android 迁移 | 保留 JVM 及工具描述，验证核心 API 兼容；低 |

构建证据：各模块 `build.gradle.kts`。根目录的 `app/`、`models/`、`network-core/`、`network-desktop/`、`storage-desktop/` 等目录不在本次有效 Gradle 模块列表中，不应仅凭目录名作为迁移单元。`upstream/pixiv-shaft` 是子模块输入，不是上述 11 个项目之一。

### 当前依赖方向

```text
androidApp ──> shared (Android 变体；当前为 Tomato)
desktopApp ──> shared (JVM 变体) + core + infrastructure
cli ─────────> core + infrastructure + mcp
mcp ─────────> application + contracts
application ─> domain + contracts + infrastructure:config
storage ─────> domain + infrastructure:config
pixiv-network > domain + OkHttp + 选定 Shaft 源码 / OAuth 运行时 JAR
domain ──────> contracts
config ──────> domain
```

`application → infrastructure:config` 不是循环，但违背严格的核心向内依赖边界。`SettingsUseCases` 直接调用 `ShaftSettingsCompat`。低风险过渡是先让这个无 I/O 的模块成为 KMP；清晰的长期边界则是配置编解码作为共享服务，经接口注入，或调整到适当的核心兼容模块。不要为消除包名而重写 JSON 兼容规则。

## 3. 平台边界与具体文件

以下路径均相对仓库根目录。文件名出现在表格中时，其完整父目录已在表格或小节中标明。

### 3.1 Domain / Application

| 文件或位置 | 已确认限制 | 最小处理 |
| --- | --- | --- |
| `core/contracts/src/main/kotlin/org/ptilo/core/contracts/ApiContract.kt` | 无已见 JVM 平台调用；domain 已依赖其中 DTO | 优先整体保留生产文件，只迁 source set；暂不强行重做 DTO/domain 分层 |
| `core/domain/src/main/kotlin/org/ptilo/core/domain/Models.kt:217-403` | 多个默认时间戳直接用 `System.currentTimeMillis()`；设置含桌面命名空间，下载任务持久化绝对路径 | 替换为共享时钟/时间 API；保持现有序列化字段兼容，新增 Android 目的地语义时显式迁移 |
| `core/domain/src/main/kotlin/org/ptilo/core/domain/Repositories.kt:121-128` | `DownloadGateway.downloadFile()` 签名暴露 `File` | 以下载目标/文件访问能力代替 `File`；桌面适配器仍可使用 File，Android 实现支持应用私有目录或文档 URI |
| `core/domain/src/main/kotlin/org/ptilo/core/domain/NovelTextParser.kt:198-206` | `parseFile(File)` 混在纯文本解析器里 | `parseText`、章节拆分及标记转换保留；文件读取留在平台适配，JVM 包装器保留旧调用方式 |
| `core/application/src/main/kotlin/org/ptilo/core/application/DownloadAndSettingsUseCases.kt:19-20,170-205` | File/UUID；默认 `user.home/Downloads`；DTO 映射还访问磁盘 | 文件定位/大小查询/ID 生成平台化；路径作为 String 不会自动获得 SAF 兼容性 |
| 同目录 `PixivUseCases.kt:390-427` | 小说导出直接创建目录、写文件 | 共享文本生成与业务校验；导出交给文件服务 |
| 同目录 `PixivSocialAndNovelMarkerUseCases.kt:171-189` | 本地小说按文件路径读取 | Android 经 ContentResolver 读文本后调用已有文本解析逻辑 |
| 同目录 `PixivUgoiraUseCases.kt:44-263` | 下载、临时文件