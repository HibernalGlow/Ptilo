# Ptilo 多图源与 Booru 接入架构设计（Multi-Source & Booru Architecture）

> 状态：已定稿并进入分阶段落地（M1 → M3）  
> 适用范围：`core:contracts`、`core:domain`、`infrastructure:config`、`infrastructure:storage`、`infrastructure:booru-network`、`plugins:ptilo-api`、`plugins:ptilo-host`、`shared`、`cli`、`mcp`

---

## 1. 背景与设计原则

Ptilo 当前以 Pixiv 为核心图源，围绕 `upstream/pixiv-shaft` 与 `upstream/pipixiv` 构建了 Clean Architecture 分层、故障隔离体系（`PtiloFaultRegistry`）、本地留存（Keep）、自定义下载路径模板与 Zipline 插件宿主。为了在不破坏 Pixiv 现有生态和上游同步边界的前提下，将 Danbooru、Gelbooru、Moebooru（Yande.re / Konachan）、e621/e926 等 Booru 站点以及后续自定义图源纳入统一体验，确立以下五项硬约束：

1. **统一内核 + 能力扩展面（Capability Facets）**：内核只依赖通用作品标识（`MediaKey`）与通用作品模型（`UnifiedArtwork`），Pixiv 专属能力（多页漫画、小说、Ugoira 帧动画、12 维榜单、画师关注与本地镜像）与 Booru 专属能力（分类标签、内容分级、Pool 连载池、Parent/Child 差分、翻译便签 Notes）通过可选能力接口按需暴露，拒绝制造臃肿的“超级 DTO”。
2. **零侵入上游边界**：严禁修改 `upstream/pixiv-shaft`、`upstream/pipixiv` 及 `infrastructure:pixiv-network` 的 ECH/TLS 链路；Booru 原生网络栈独立收敛在 `:infrastructure:booru-network`，复用仓库现有的 **OkHttp 5.3.2 + `kotlinx.serialization.json`**，不引入多余网络依赖。
3. **双轨接入（4 大协议族内置 + Zipline 插件扩展）**：高频稳定的 Danbooru v2、Gelbooru DAPI、Moebooru、e621/e926 由原生 Kotlin 模块提供最佳性能、连接池、分站点独立代理与令牌桶限流；长尾站点、易变 HTML 抓取站与用户自定义站点通过 `plugins:ptilo-api` / `plugins:ptilo-host` 的 `ZiplineService` 沙箱插件承载。
4. **故障隔离与安全降级**：每个图源实例（内置站点或 Zipline 插件）拥有独立 `featureId`（如 `source:booru:<siteId>`），任何解析异常、限流 `429`/`503`、鉴权 `401` 或插件崩溃均通过 `PtiloFaultRegistry` 隔离降级，绝不影响 Pixiv 主链路与其他图源。
5. **向后兼容与 ABI 稳定**：不破坏 `PtiloSettings` 顶层构造与 `copy` ABI（新增配置收敛在 `PtiloExtensionSettings` 内）；本地数据库与留存/历史记录兼容历史纯数字 Pixiv ID（默认 `sourceId = "pixiv"`）；单文件物理行数严格 `≤ 1000` 行。

### 1.1 参考竞品与架构借鉴

| 参考项目 | 关键借鉴点 | 在 Ptilo 中的落地方式 |
| :--- | :--- | :--- |
| [RarDog/Prisma](https://github.com/RarDog/Prisma) | 跨平台统一浏览 Pixiv + 多 Booru、切源保留搜索词、Notes 便签叠层 | Source Switcher / Lens 切源保留查询词，详情页按能力面动态挂载扩展块 |
| [khoadng/Boorusama](https://github.com/khoadng/Boorusama) | 引擎能力声明、5+ 类标签着色（Artist/Copyright/Character/General/Meta/Species）、多层黑名单 | `BooruEngineType` + `TagCategory` + 分站点/全局黑名单过滤器 |
| [xplusky/MoeLoaderP](https://github.com/xplusky/MoeLoaderP) | 分站点独立代理、下载命名模板支持 Booru 标签变量、自定义站点配置 | `BooruSiteConfig` 独立代理字段、可扩展站点列表与下载变量映射 |
| [flexbooru/flexbooru](https://github.com/flexbooru/flexbooru) | Kotlin 下 Danbooru / Moebooru / Gelbooru 响应字段兼容经验 | 宽松 JSON 字段归一化与可空宽高/URL 兜底解析 |
| [cashapp/zipline](https://github.com/cashapp/zipline) | 跨 JVM/Android QuickJS `ZiplineService` 沙箱与 `suspend` 桥接 | `PtiloArtworkSourcePluginService` 桥接协议与宿主受控 HTTP 转发 |

---

## 2. 分层架构与模块职责

```text
┌─────────────────────────────────────────────────────────────────────────┐
│ shared (Compose Multiplatform UI) · cli · mcp                           │
│  ├─ Source Switcher / Booru Explore & Multi-Tag Search + Autocomplete   │
│  ├─ Category-Colored Tag Chips · Rating Badge · Pixiv Source Jump       │
│  └─ Settings → Booru 站点管理（内置预设 / 自定义站点 / 凭据 / 独立代理 / 黑名单）│
└───────────────────────────────┬─────────────────────────────────────────┘
                                │
┌───────────────────────────────▼─────────────────────────────────────────┐
│ core:contracts & core:domain                                            │
│  ├─ MediaKey(sourceId, nativeId) · SourceIds.PIXIV                      │
│  ├─ UnifiedArtwork · MediaVariant · NormalizedTag(TagCategory)          │
│  ├─ ContentRating · ArtworkQuery · ArtworkPage · ArtworkSource          │
│  ├─ Capability Facets: TagAutocompleteCapable / PoolCapable /           │
│  │                     PostRelationsCapable / TranslationNotesCapable   │
│  └─ BooruSiteConfig · BooruEngineType · BooruProxyConfig · Blacklist    │
└───────────┬──────────────────────────┬────────────────────────┬─────────┘
            │                          │                        │
┌───────────▼───────────┐  ┌───────────▼────────────┐  ┌────────▼────────┐
│ Pixiv Thin Adapter    │  │ infrastructure:        │  │ plugins:        │
│ (Zero upstream touch) │  │   booru-network        │  │   ptilo-api     │
│ IllustSummaryDto ->   │  │  ├─ DanbooruV2Engine   │  │   ptilo-host    │
│ UnifiedArtwork        │  │  ├─ GelbooruDapiEngine │  │  └─ Zipline     │
│                       │  │  ├─ MoebooruEngine     │  │     ArtworkSource│
│                       │  │  ├─ E621Engine         │  │     Bridge      │
│                       │  │  ├─ TokenBucketLimiter │  └─────────────────┘
│                       │  │  └─ BooruSourceRegistry│
└───────────────────────┘  └────────────────────────┘
```

---

## 3. 核心契约与领域模型（M1）

### 3.1 复合标识 `MediaKey`

位置：`core:contracts`（`org.ptilo.core.contracts.MultiSourceContracts.kt`）

- `MediaKey(val sourceId: String, val nativeId: String)`
  - 规范字符串序列化格式：`"$sourceId:$nativeId"`（如 `"pixiv:12345678"`、`"booru.danbooru:9876543"`）。
  - `MediaKey.parse(raw: String)`：若不含 `:` 且为纯数字，自动兼容映射到 `MediaKey(SourceIds.PIXIV, raw)`，保证历史数据与旧 CLI 参数无缝迁移。
- 预置 `SourceIds` 常量：
  - `PIXIV = "pixiv"`
  - `BOORU_DANBOORU = "booru.danbooru"`
  - `BOORU_SAFEBOORU_DONMAI = "booru.safebooru_donmai"`
  - `BOORU_GELBOORU = "booru.gelbooru"`
  - `BOORU_SAFEBOORU_ORG = "booru.safebooru_org"`
  - `BOORU_YANDERE = "booru.yandere"`
  - `BOORU_KONACHAN = "booru.konachan"`
  - `BOORU_E621 = "booru.e621"`
  - `BOORU_E926 = "booru.e926"`

### 3.2 统一作品模型 `UnifiedArtwork`

- `key: MediaKey`
- `title: String?`（Booru 站点通常无标题，可为空或由角色/版权标签合成展示名）
- `authors: List<ArtworkAuthorRef>`（Pixiv 映射画师 ID/昵称，Booru 映射 `TagCategory.ARTIST` 标签）
- `mediaAssets: List<MediaVariant>`（`PREVIEW` / `SAMPLE` / `ORIGINAL`，含 `url`、`width`、`height`、`mimeType`、`md5`、`fileSizeBytes`）
- `tags: List<NormalizedTag>`（`name`、`translatedName`、`category: TagCategory`、`postCount`）
  - `TagCategory`：`GENERAL`、`ARTIST`、`CHARACTER`、`COPYRIGHT`、`META`、`SPECIES`
- `rating: ContentRating`：`GENERAL`、`SENSITIVE`、`QUESTIONABLE`、`EXPLICIT`、`UNKNOWN`
- `score: Int = 0`、`favoriteCount: Int = 0`
- `sourceUrl: String? = null`（若匹配 `pixiv.net/artworks/{id}` 或 `i.pximg.net/.../{id}_p0`，可一键识别并提取 `pixivIllustId`）
- `parentId: String? = null`、`hasChildren: Boolean = false`
- `pageCount: Int = 1`、`createdAt: String = ""`、`extMetadata: Map<String, String> = emptyMap()`

### 3.3 `ArtworkSource` 与能力扩展面（`core:domain`）

位置：`core:domain`（`org.ptilo.core.domain.source.ArtworkSource.kt`）

- 基础接口 `ArtworkSource`：
  - `val descriptor: ArtworkSourceDescriptor`（`sourceId`、`displayName`、`kind: ArtworkSourceKind`、`engineType: BooruEngineType?`、`baseUrl`、`capabilities: Set<SourceCapability>`）
  - `suspend fun search(query: ArtworkQuery): ArtworkPage`
  - `suspend fun getDetail(nativeId: String): UnifiedArtwork?`
  - `fun resolveMediaHeaders(url: String): Map<String, String>`
- 可选能力扩展面：
  - `TagAutocompleteCapable`：`suspend fun autocompleteTags(prefix: String, limit: Int = 15): List<TagSuggestion>`
  - `PoolCapable`：`suspend fun listPools(query: String, page: Int = 1): List<ArtworkPool>`、`suspend fun getPoolPosts(poolId: String, page: Int = 1): ArtworkPage`
  - `PostRelationsCapable`：`suspend fun getRelatedPosts(nativeId: String): List<UnifiedArtwork>`
  - `TranslationNotesCapable`：`suspend fun getTranslationNotes(nativeId: String): List<ArtworkTranslationNote>`
- Pixiv 薄适配：`IllustSummaryDto.toUnifiedArtwork()` 与 `UnifiedArtwork.extractPixivIllustId()` 位于 `core:domain`，零改动现有 Pixiv 业务逻辑。

---

## 4. 四大内置 Booru 协议引擎规范（M2）

新增模块 `:infrastructure:booru-network`（注册于 `settings.gradle.kts`），依赖 `:core:domain`、`okhttp`、`kotlinx.serialization.json`（测试依赖 `okhttp-mockwebserver` 与 `junit4`）。

### 4.1 协议适配矩阵

| 引擎枚举 `BooruEngineType` | 代表站点 | 核心端点 | 分页机制 | 鉴权与请求头 | 限流与特殊注意点 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `DANBOORU_V2` | Danbooru、Safebooru.donmai | `GET /posts.json`、`GET /posts/{id}.json`、`GET /autocomplete.json`、`GET /notes.json` | 游标 `page=b{minId}` 或页码 | 可选 HTTP Basic Auth (`login:api_key`) | 单页上限 `limit=200`；解析 5 类分类标签字符串（[Danbooru API](https://danbooru.donmai.us/wiki_pages/help:api)） |
| `GELBOORU_DAPI` | Gelbooru、Safebooru.org、Rule34.xxx | `GET /index.php?page=dapi&s=post&q=index&json=1`、`s=tag` | 0-based `pid` + `limit` | Query 参数 `api_key` + `user_id` | Gelbooru 主站匿名 DAPI 返回 `401`，客户端检测到 `401` 时抛出带明确指引的 `BooruAuthRequiredException`；兼容顶层 `{ "post": [...] }` 与裸数组响应 |
| `MOEBOORU` | Yande.re、Konachan | `GET /post.json`、`GET /tag.json` | 1-based `page` + `limit` | 可选 `login` + `password_hash` | 标签为空格分隔字符串；提供 `md5`、`parent_id`、`has_children`、`preview_url`/`sample_url`/`file_url` |
| `E621` | e621.net、e926.net | `GET /posts.json`、`GET /posts/{id}.json`、`GET /tags/autocomplete.json` | 游标 `page=b{minId}` 或页码 | 可选 Basic Auth (`login:api_key`)；**强制非浏览器自定义 `User-Agent`**（默认 `Ptilo/2.0 (by HibernalGlow)`） | 硬性限流 ≤ 2 req/s（[xe621 文档](https://docs.rs/xe621)），内置令牌桶默认 **1.0 req/s**；完整映射 `artist`/`character`/`copyright`/`species`/`general`/`meta` 分类标签 |

### 4.2 分站点独立代理、限流与黑名单

- **分站点代理 `BooruProxyConfig`**：`DIRECT`（直连）、`FOLLOW_GLOBAL`（跟随 Ptilo 全局代理）、`HTTP`、`SOCKS5`（独立 `host` / `port`），由 `BooruHttpClientFactory` 按站点实例构建独立 `OkHttpClient`（共享底层连接池策略与超时参数），完全隔离于 `infrastructure:pixiv-network`。
- **令牌桶限流器 `SiteRateLimiter`**：按 `sourceId` 维护最小请求间隔（默认 Danbooru/Gelbooru/Moebooru `250ms`，e621/e926 强制至少 `1000ms`），并发协程安全排队，避免触发 `429`/`503`。
- **黑名单与分级过滤 `BooruFilterEvaluator`**：支持全局黑名单 + 站点级黑名单（多行规则，单行内空格表示 AND，前缀 `-` 表示排除），以及站点 `allowExplicit` / `maxRating` 过滤，客户端侧二次兜底拦截。

---

## 5. 配置 Schema 与本地存储扩展（M1）

### 5.1 设置模型（遵守 `PtiloSettingsAbiTest`）

在 `PtiloExtensionSettings` 内新增：
- `val booru: BooruSourcesSettings = BooruSourcesSettings()`
  - `val enabled: Boolean = true`
  - `val activeSourceId: String = SourceIds.PIXIV`
  - `val globalBlacklistTags: List<String> = emptyList()`
  - `val defaultMaxRating: ContentRating = ContentRating.SENSITIVE`
  - `val sites: List<BooruSiteConfig> = BooruPresetSites.defaults()`

在 `infrastructure:config` 新增 `BooruSettingsCodec.kt`，接入 `ShaftSettingsCompat` 的 JSON 导出/导入（节点位于 `ptiloExtensions.booru`，旧配置缺失该节点时自动回落默认预设站点，零破坏兼容性）。

### 5.2 Room 数据库演进（v11 → v12）

- 现有 `ptilo_keeps` 表保持原样服务 Pixiv `Long` ID 零回归。
- 新增 `ptilo_multi_source_keeps` 表（主键 `(sourceId, nativeId)`，索引 `createdAt`），附带 `PTILO_MIGRATION_11_12`：
  - 建表 `ptilo_multi_source_keeps(sourceId TEXT NOT NULL, nativeId TEXT NOT NULL, title TEXT NOT NULL DEFAULT '', previewUrl TEXT NOT NULL DEFAULT '', createdAt INTEGER NOT NULL, PRIMARY KEY(sourceId, nativeId))`
  - `MultiSourceKeepRepository` 对 `sourceId == "pixiv"` 自动双写/回读历史 `ptilo_keeps` 表，确保 Pixiv 留存与多图源留存完全互通且不丢失老数据。

---

## 6. Zipline 插件桥接协议（M4 契约先行，M2 落地桥接层）

在 `plugins:ptilo-api` 新增：
- `PluginArtworkSourceDescriptor`、`PluginUnifiedArtwork`、`PluginArtworkPage`、`PluginTagSuggestion`
- `interface PtiloArtworkSourceService : ZiplineService`
  - `suspend fun listSources(): List<PluginArtworkSourceDescriptor>`
  - `suspend fun search(sourceId: String, query: String, cursor: String?, limit: Int): PluginArtworkPage`
  - `suspend fun getDetail(sourceId: String, nativeId: String): PluginUnifiedArtwork?`
  - `suspend fun autocompleteTags(sourceId: String, prefix: String, limit: Int): List<PluginTagSuggestion>`
- 在 `PtiloPluginServices` 新增常量 `ARTWORK_SOURCES = "ptilo.ext.artwork_sources"`。
- 在 `plugins:ptilo-host` 新增 `listArtworkSources()`、`searchArtworkSource()`、`getArtworkSourceDetail()`、`autocompleteArtworkSourceTags()`，所有调用经由 `ZiplinePluginInstance.runSafely` 与 `PtiloFaultRegistry` 隔离保护；插件网络请求一律走宿主受控 `HostHttpRequest`（禁止插件直接操作 Socket）。

---

## 7. CMP 多源 UI 与交互融合（M3）

遵循 `AGENTS.md` 中的 Expressive UI 与“减少摩擦”原则及 360dp 窄屏基线：

1. **搜索页 Source Lens 切换**：在搜索页顶栏提供轻量 Source Switcher 胶囊（`Pixiv` / 已启用的 Booru 站点），切换图源时保留当前查询词不清空；切到 Booru 站点时显示多标签提示、分级筛选芯片、防抖标签自动补全建议与网格作品流。
2. **Booru 作品详情与 Pixiv 原图反链跳转**：点击 Booru 卡片打开详情弹窗/面板，展示大图、尺寸与评分徽章、按 `TagCategory` 着色的可点击标签（点标签直接追加/检索）、一键本地留存（`MultiSourceKeepRepository`）；当 `sourceUrl` 识别到 Pixiv 作品 ID 时，直接展示「在 Ptilo 打开 Pixiv 原作」快捷按钮，一步直达原生 Pixiv 详情页。
3. **设置页 Booru 站点管理**：在设置页提供「多图源与 Booru」入口，支持一键启停内置预设站点（Danbooru / Safebooru / Gelbooru / Yande.re / Konachan / e621 / e926）、添加/编辑自定义 Booru 站点、填写 API Key / User ID、配置分站点独立代理与全局标签黑名单。

---

## 8. 分阶段验收与测试门禁

| 阶段 | 交付范围 | 自动化验证门禁 |
| :--- | :--- | :--- |
| **M1** | `MediaKey` / `UnifiedArtwork` / `ArtworkSource` + `BooruSiteConfig` + `BooruSettingsCodec` + Room `PTILO_MIGRATION_11_12` | `:core:contracts:jvmTest`、`:core:domain:jvmTest`（含 `PtiloSettingsAbiTest`）、`:infrastructure:config:jvmTest`、`:infrastructure:storage:jvmTest` |
| **M2** | `:infrastructure:booru-network` 四大协议引擎 + `SiteRateLimiter` + `BooruSourceRegistry` + `plugins:ptilo-api/host` Zipline 桥接 | `:infrastructure:booru-network:jvmTest`（MockWebServer 离线覆盖 Danbooru / Gelbooru 200+401 / Moebooru / e621 UA 与限流）、`:plugins:ptilo-host:jvmTest` |
| **M3** | `shared` 搜索页 Source Lens、Booru 浏览/自动补全/详情/Pixiv 反链跳转、设置页 Booru 站点管理 | `:shared:jvmTest`、`:desktopApp:classes`、`:androidApp:assembleDebug`、单文件行数 `≤ 1000` 校验 |
| **M4–M5** | 独立 Zipline Booru 示例插件包、Danbooru Notes 叠层、Pool 连载页、CLI/MCP `--source` 参数 | 后续迭代按需推进 |

---

## 9. BooruFlow（`ref/BooruFlow`）参考仓库对齐与功能复刻清单

参考仓库：[normalllll/BooruFlow](https://github.com/normalllll/yande_gui)（GPL-3.0，`v0.13.1`，本地路径 `ref/BooruFlow`，已于 `.gitignore` 与 `ref/UPSTREAM_REFERENCES.md` 登记为只读参考仓库）。

| BooruFlow 核心能力 | Ptilo 原生 KMP / CMP 复刻实现 | 所在模块与文件 |
| :--- | :--- | :--- |
| **多图源引擎矩阵**（Danbooru / AIBooru / Gelbooru / Yande.re / Konachan / Wallhaven / Anime-Pictures） | 6 大协议引擎全部原生实现（`DanbooruV2Source`、`GelbooruDapiSource`、`MoebooruSource`、`E621Source`、`WallhavenSource`、`AnimePicturesSource`）+ 预置与自定义站点管理 | `:infrastructure:booru-network`、`BooruPresetSites.kt` |
| **热门作品发现（Popular Posts）** | `PopularPostsCapable` 能力面（`DAY` / `WEEK` / `MONTH`），已接入 Danbooru、Moebooru、Wallhaven、Anime-Pictures 与搜索页模式切换 | `ArtworkSource.kt`、`PtiloBooruBrowsePane.kt` |
| **真瀑布流浏览（Waterfall Browsing）** | 基于真实宽高比的 `LazyVerticalStaggeredGrid` 瀑布流卡片，带分级/Pixiv 反链徽章与多选高亮 | `PtiloBooruBrowsePane.kt` |
| **媒体详情、关联作品与全屏缩放** | `PostRelationsCapable` 关联作品横向缩略条、元数据（尺寸/体积/MD5/评分/视频标识）、全屏手势缩放/平移/双击复位查看器 | `PtiloBooruDetailAndQueueDialogs.kt` |
| **去重即时下载队列与按源归档** | `BooruDownloadManager`（按 `MediaKey` 防重入队、入队即刻并发下载、`<DownloadDir>/Booru/<sourceId>/` 按源归档、进度条/重试/取消/清理）+ 瀑布流批量多选下载 | `BooruDownloadManager.kt`、`PtiloBooruDetailAndQueueDialogs.kt` |
| **分站点账号、代理与连接诊断** | `BooruSiteConfig` 独立凭据与代理（`FOLLOW_GLOBAL` / `DIRECT` / `HTTP` / `SOCKS5`）+ `BooruSourceDiagnostics` 一键连接诊断（延迟、HTTP 状态、401 鉴权指引） | `BooruSourceDiagnostics.kt`、`PtiloBooruSettingsPane.kt` |
| **标签本地化翻译（Tag Translations）** | `BooruTagTranslator` 内置高频 Booru 标签中文词典与自定义覆盖，应用于自动补全与详情分类标签 | `BooruTagTranslator.kt` |
