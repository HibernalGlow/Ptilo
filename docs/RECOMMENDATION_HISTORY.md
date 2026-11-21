# 推荐历史：实现、审计与兼容边界

## 审计基线（2026-11-20）

Ptilo 的实际构建模块由 `settings.gradle.kts` 决定；根目录中的 Shaft 历史目录不等于正在编译的应用模块。

- `core/domain`：`PixivIllust`、`PixivUser`、`PagedItems`、账号和存储契约。
- `core/contracts`：已有 `IllustSummaryDto` 是推荐卡片的完整输入，使用 kotlinx.serialization。
- `core/application`：`PixivUseCases.getHomeFeed(mode = "recommended")` 处理推荐入口、屏蔽过滤、数量限制与响应错误。
- `infrastructure/pixiv-network`：Android/Desktop 共用 `PixivAppApiClient` 与 OkHttp 工厂；推荐首屏为 `/v1/illust/recommended?content_type=illust&include_ranking_illusts=true`，后续重放 `next_url`；解析 `illusts`，没有把独立的 `ranking_illusts` 排行预览混入主流。
- `infrastructure/storage`：原有 `PtiloStorageProvider` 统一入口。Desktop/CLI 共用 `~/.ptilo/ptilo.db` 的 SQLite JDBC/WAL；Android 使用 `shared` 中独立的 `ptilo_room.db`（Room 3 KMP）。未发现应当扩展的 SQLDelight 数据库。
- `shared`：CMP UI，Koin 装配；原发现流仅有 `remember` 内存缓存，账号变化会清内存，但没有推荐批次的磁盘恢复。
- 实际平台是 Android 与 JVM Desktop；CLI/MCP 复用 JVM 业务模块，没有配置 iOS/Web 目标。
- 原同步 envelope 管理设置、浏览历史、稍后再看、屏蔽等；本功能不把推荐历史并入该协议，推荐历史明确为本机数据。
- Gradle wrapper、JVM 测试、Room/BundledSQLiteDriver 测试与 Android assemble 是现有验证方式。

### Shaft 源码核对

本地 `upstream/pixiv-shaft` 基线为 `81294d99d3a132be7dfacfe333ed10afaa90f992`；另核对 GitHub HEAD `6bab167f28324894a5e222cc8f0248faf915a1a5` 的以下实现：

- `app/src/main/java/ceui/pixiv/ui/home/RecmdIllustFeedFragment.kt`
- `app/src/main/java/ceui/pixiv/feeds/pixiv/PixivFeedSource.kt`
- `feeds/src/main/java/ceui/pixiv/feeds/cache/FeedFirstPageCache.kt`
- `app/src/main/java/ceui/pixiv/feeds/cache/FileFeedCacheBackend.kt`
- `app/src/main/java/ceui/pixiv/api/API.kt`

Shaft 首屏走 `getRecommendedWorksWithRanking(type)`：`/v1/{type}/recommended?include_ranking_illusts=true&include_privacy_policy=true&filter=for_ios`，响应 `HomeIllustResponse(illusts, ranking_illusts, next_url)`。Ptilo 原有参数不完全等同于 Shaft；本次保留 Ptilo 原参数，没有声称两者逐字一致。

缓存 key 为 `slot#accountId#responseClassName`，推荐使用 `recmd-illust` / `recmd-manga`。首屏成功且映射非空时异步覆盖对应槽位；翻页不更新首屏快照。缓存命中映射为 CacheRestore，不重放拉取成功副作用；是否自动网络刷新由 Shaft 的 `isAutoRefreshHomeFeed` 决定。缓存保留 `nextCursor`，缓存恢复后可沿用，但不保证它一直有效。

**实际生产后端已是文件，不是 Room**（`FeedFirstPageCache` 中仍有旧注释）：

- 目录：Shaft 的 `noBackupFilesDir/feed_cache`。
- 文件名：经过白名单处理的完整 key（上述推荐 key 不发生字符变化）。
- 第一行：`{"v":1,"cursor":"…","savedAt":1793…}`；第一个换行后是未再转义的 Gson 原始响应 JSON。
- 信封版本 1，默认 7 天过期，payload 上限 1,000,000 字符；后端最多保留 24 个槽位，临时文件原子替换，较旧 savedAt 不覆盖较新快照。
- 不同账号 key 不同；账号数据清理调用 `removeByAccount(uid)`。切号不会把一个槽位当成另一个账号的数据。
- 旧 Room `feed_cache_table` 的真实字段可在 Shaft schema 41–44 中核对：`cacheKey, schemaVersion, payloadJson, nextCursor, savedAt`。

这只是一份首屏快照，无法推导多次刷新或已经加载过的后续页。Shaft 的网页 R-18 混排、动态补偿和独立排行榜头也不是该快照中可完整还原的推荐序列，本功能不虚构这些数据。

## 数据结构与存储

新增领域模型与契约位于 `core/domain/…/RecommendationHistory.kt`，业务协调位于 `core/application/…/RecommendationHistoryUseCase.kt`。

- `RecommendationBatch`：UUID、accountId、recommendationType、createdAt、updatedAt、可空 lastFetchedAt、PARTIAL/COMPLETE、可空 nextCursor、itemCount、pageCount、schemaVersion、source。
- `RecommendationHistoryItem`：batchId/artworkId 组成稳定身份，position、pageIndex、snapshot、savedAt、schemaVersion。
- `snapshot` **直接复用** `IllustSummaryDto`，保存标题、作者、尺寸、页数、作品类型、标签、AI/R18、收藏/浏览计数、系列与缩略图 URL，不发详情请求，不下载/复制图片。图片继续使用原有缓存；卡片和详情导航也复用原组件。
- `recommendation_batches`：按账号、创建时间和 id 建索引。
- `recommendation_items`：主键 `(batchId, artworkId)`，唯一 `(batchId, position)`。
- `recommendation_pages`：主键 `(batchId, requestCursor)`，记录已接收页和全局页号。
- `recommendation_imports`：独立的旧缓存导入标记 `(accountId, importKey)`。删除批次/清空后保留标记，避免下次启动把已删除数据又导回来。

`SqlRecommendationHistoryRepository` 中的 SQL、去重、排序、清理和事务逻辑是 `commonMain` 代码。`RecommendationHistoryStore` 是很小的驱动边界：Desktop 使用现有 JDBC 连接；Android 使用已有 Room 连接池。两者均采用 IMMEDIATE 写事务，避免多连接在读位置计数后同时追加。没有新增数据库、持久化框架或插件。

## 刷新、分页与恢复

1. 首次没有本地批次时正常获取首屏；主动刷新成功后创建独立 UUID 批次，包括成功但过滤为空的结果。失败不创建批次、不清旧数据。
2. 保存的内容是既有过滤与 limit 之后实际交给卡片的数据，不擅自更改接口或过滤策略。
3. API 响应携带可选 `recommendationBatchId` 与 `persistenceWarning`。存储失败不把已成功的网络响应伪装成网络失败，页面显示保存警告。新首屏保存失败时不会沿用前一批次 ID；后续页也不能因为 cursor 恰好相同而误入旧批次。
4. 后续页显式携带原 batchId；不从全局“当前批次”或相同 cursor 猜测归属。按已保存 itemCount 追加 position，保留首次快照和顺序；页重试不重写元数据。
5. 分页 cursor 必须匹配该批次当前 cursor；已提交页幂等返回。循环 cursor 不无限追载，也不冒称已经完整加载。
6. `PtiloDiscoverFeedState` 在请求前捕获账号、频道、批次及请求代数。刷新后的旧分页只可能追加到旧批次，不会污染新的可见列表。账号变化立即清除可见推荐、游标和内存缓存；晚到响应不会显示到另一个账号。
7. 推荐网络请求在切换到 IO 前绑定发起账号，token 重试也绑定原账号；从缓存恢复的远程 cursor 必须是 HTTPS 官方推荐 endpoint，防止导入文件借游标把 Authorization 发送到其他主机。
8. 重新进入推荐频道时优先复用内存，冷启动优先读取最近的本地插画批次。恢复本身不产生新批次、不自动使用 cursor。先以每次 60 条读取本地页，读取完已保存内容后，只有明确点击“加载更多”才尝试远程继续。
9. 历史详情同样先读本地；“尝试联网继续此批次”是独立操作。游标过期、作品/详情接口失效或图片失败都不会删快照。
10. 退出/切号不自动删除该账号的本地历史，但新账号不能查询它；切回原账号可恢复。显式删除和自动清理仅操作推荐历史四张表中的批次/作品/页，不碰其他业务表。

冷启动停留在已恢复批次是本次新增行为：不会仅因为启动就创建另一批；主动刷新仍照原推荐 API 获取新结果。没有改写 Shaft 的缓存或其自动刷新设置。

## Shaft 兼容导入

`ShaftRecommendationCacheAdapter` 只读支持：

- 上述当前文件（文件名必须保留带账号与类型的 key）。
- 旧 `feed_cache_table` **单行的 JSON 导出**，包括 pretty-printed JSON；payloadJson 仍为 Gson 响应字符串。没有把不含账号/时间的裸 `illusts` JSON 当成可归属缓存。
- 当前两个推荐槽位、已核对的 `HomeIllustResponse` / `IllustResponse` 类型名；保留 illusts 顺序，按 id 去重；排行榜预览不伪装成推荐作品。
- 首屏保存时间作为 createdAt，未知实际网络时间保持 null；缺少可选字段留 null，已有卡片模型的必填文本使用空串而不是编造标题/作者。
- 严格检查信封版本、账号、7 天有效期、正数作品 id 与大小。payload 仍限制为 1,000,000 字符；旧表行 JSON 的外层输入允许有界的 Unicode 转义膨胀，不把转义后的长度误当 payload 长度。损坏/过期/外账号/不支持的类型跳过，不改动源文件。
- 导入 key 为原 key + savedAt，标记与数据同事务提交，多次/并发导入不重复；源槽位后续的新快照可形成新批次。

自动检查的只读位置：Android **Ptilo 自己**的 `noBackupFilesDir/feed_cache`（例如通过迁移已取得的文件）；Desktop 的 `~/.ptilo/shaft-feed-cache`。目录不存在不影响启动。两端历史页面的“导入 Shaft 缓存”复用项目现有的跨平台文件选择器，用户可选择导出的快照或旧表行 JSON。

Android 无权直接访问另一个应用的私有目录，本实现不绕过沙箱；用户需要先合法导出/复制文件。不直接打开整份旧 Shaft 数据库，也不读取经过未知混淆重命名的 payload 类型。这些属于明确的兼容边界。

**未修改的 Shaft 不能读取 Ptilo 的多批次历史。** Ptilo 原来没有 Shaft legacy writer，因此本次不引入 writer，不覆盖旧缓存、不改变其格式，也没有假设服务端有历史 API。

## 保留策略与迁移

- 默认每账号最多 100 批、保留 30 天；任一限制满足就可清理。0 天表示不按时间清理，但仍限制数量。
- 历史页可设置 20/100/500 批、7/30/90 天/不限；设置存入原 `ptiloExtensions` JSON。CLI 的配置机制也可以管理 `recommendationHistoryMaxBatches`（1–5000）及 `recommendationHistoryMaxAgeDays`（0–3650）。
- 新页保存后、冷启动恢复前、历史页面打开和策略保存时清理。不会启动独立全局调度器。
- Room 数据库版本 1→2 使用 `PTILO_MIGRATION_1_2`，只创建四张表与索引，注册到 Android 的原 builder，无 destructive fallback。
- Desktop 原先没有版本化迁移；此次在原 schema 初始化中以事务执行幂等的增量 DDL，不重建或清空已有表。后续历史结构升级须扩展共同 DDL/显式迁移，不能简单删除历史表。
- 批次和快照 schemaVersion 初始为 1，JSON 忽略未知字段以兼容新增字段；未知未来版本拒绝追加/解码，不静默删除。真实结构变化须提供迁移，版本号不是免迁移许可。

## 同步边界

推荐历史是**本机、按账号隔离**的持久化能力，不加入现有 WebDAV/GitHub/ZIP 同步 envelope。因而不会将别的设备的批次合并进来或产生覆盖冲突，也不声称跨设备同步/备份已经支持推荐历史。UUID 与数据库唯一约束处理同一台机器 GUI/CLI 的多进程写入和重复页；将来如增加同步，需要另行设计删除墓碑、快照合并及导入标记的同步契约。

## 批次 GUI 定位

入口：**收藏与历史（收藏库）→ 推荐历史 → 定位批次**。批次列表显示 UTC 创建时间（保留毫秒）和短 ID；打开批次后可以查看、选中或复制完整 ID 与毫秒时间戳。

定位支持以下输入：

- 完整批次 ID，或至少 4 位的 ID 前缀，忽略大小写；可加 `#` 明确指定 ID。短 ID 冲突时列出所有候选，不猜测目标。
- 10 位 Unix 秒时间戳：匹配这一秒内的批次。
- 13 位 Unix 毫秒时间戳：精确匹配该毫秒。
- UTC 日期、分钟或秒，例如 `2026-11-20`、`2026-11-20 12:30`、`2026-11-20 12:30:45`：匹配对应天、分钟或秒。
- ISO UTC 时间或带毫秒的界面时间，例如 `2026-11-20T12:30:45.123Z`、`2026-11-20 12:30:45.123 UTC`。

唯一匹配直接打开本地快照；多个匹配显示分页候选列表；无匹配有单独空状态，可重新定位或返回全部批次。详情页也可以再次定位，跳到其他批次时重置作品网格的滚动位置。

查询由现有 Repository 在数据库内完成，按账号隔离，不只搜索已加载的前 30 条，也不为定位发送网络请求。ID 查询采用绑定参数的字面前缀匹配，不把 `%`、`_` 当 SQL 通配符。时间查询使用左闭右开区间，并继续复用账号/创建时间索引。复用原有四张表，**不涉及 schema 变更或数据迁移**。

## 验证

测试覆盖首屏成功、二次刷新、分页、同批去重/重放、请求失败、重启、过期 cursor、本地分页、账号切换、刷新竞态、并发事务、回滚、删除中分页、保留策略、其他业务数据隔离、Shaft 文件/旧表行导入与幂等、Room v1→v2 全 schema 验证和旧数据保留。

首次持久化功能验收时执行了以下相关模块测试，JUnit XML 实测 **254 项，0 失败、0 错误、0 跳过**；其中当时新增推荐历史测试 **34 项**（JDBC/业务集成 18、Shaft 适配 7、Room/迁移 3、共享推荐流状态 6）：

```sh
./gradlew :core:domain:jvmTest :core:application:jvmTest \
  :infrastructure:config:jvmTest :infrastructure:storage:jvmTest \
  :infrastructure:pixiv-network:jvmTest :shared:jvmTest \
  :mcp:test :cli:test --console=plain --max-workers=2 --continue
```

此前 `SocialUseCasesTest.testFeedAndRankingFiltering` 的递归溢出在并行工作修正后重新执行通过；最终相关测试没有遗留失败。本任务没有为此覆盖或回退他人的修改。

首次持久化功能验收时已通过的构建：公共 KMP metadata（domain/application/storage）、Desktop classes、CLI classes、Android `assembleDebug`（FossDebug 与 PlayDebug）：

```sh
./gradlew :core:domain:allMetadataJar :core:application:allMetadataJar \
  :infrastructure:storage:allMetadataJar :desktopApp:classes \
  :androidApp:assembleDebug :cli:classes --console=plain --max-workers=2
```

已检查功能相关源码、网络入口和模块构建配置的物理行数，均不超过 1000；`git diff --check` 通过。项目仍有既有的 Kotlin 层级模板、实验 API 与 Compose 弃用警告，不影响上述构建。

可重复验收命令及结果绑定在 `GATES.md`。首次 CMP 界面验收为源码、状态集成与编译验收，**未进行真机/桌面视觉测试、真实 Pixiv 登录测试或真实过期游标端到端测试**。游标失效后的本地保留通过替身网络加真实 SQLite 验证。没有 iOS/Web 构建目标；没有实现推荐历史跨设备同步、整份旧 Shaft 数据库直接导入或绕过 Android 沙箱读取。

### 批次定位 GUI 增补验收

新增 16 项定位相关测试：解析 7 项、JDBC 查询 6 项、Room 查询 1 项、界面时间格式往返 2 项。

- 已通过：7 项解析和 6 项真实 JDBC 查询测试；`core:application:jvmTest` 与 `infrastructure:storage:jvmTest` 整体通过。公共 KMP metadata 和 CLI classes 也再次构建通过。
- 暂未完成：新增 Room/界面测试、Desktop 与 Android 整包构建，均被同时进行的其他 shared UI 修改的编译错误阻塞。最后一次 `:shared:compileKotlinJvm` 报错涉及 `PtiloDownloadSettingsDetailPane.kt` / `PtiloSettingsDetailPanes.kt` 的 `shape` 参数、`PtiloTabRouter.kt` 的未解析类型和回调类型，以及 `PtiloPrimeTagsDialog.kt` 的 `verticalItemSpacing` 参数；没有改动这些不属于批次定位的文件来绕过验收。
- 以上是当前工作区的编译阻塞，不代表批次定位已经通过完整平台验收。待这些并行修改稳定后，应重新执行 `GATES.md` 的 G9、G11 命令，并进行实际界面验证。
- 本次增补涉及的 12 个源码/测试/文档文件均低于 1000 行，`git diff --check` 通过。
