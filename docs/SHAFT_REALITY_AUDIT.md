# Ptilo ← Pixiv-Shaft 真实完成度审计

> 审计基准：`feat/tomato-base` @ `57e3fc11b`（工作区含并行未提交改动）
> 审计方法：字段真实引用 + 用例实现 + UI 暴露 三重判据
> 结论：**此前 `SHAFT_MIGRATION_PROGRESS.md` 的「100% 完成」不成立。实际形态是「字段/JSON 兼容 + 最小实现」。**

---

## 一、审计方法

单看「文件是否存在」「模型字段是否齐全」会得出错误的乐观结论。本次审计对每个功能域做三重核对：

1. **字段真实引用**：统计设置字段在 `core` / `infrastructure` / `shared` / `cli` 中的引用，并**排除** `Models.kt`（定义处）与 `ShaftSettingsCompat.kt`（JSON 兼容层）。引用为 0 即说明该字段不驱动任何行为。
2. **用例实现**：`core:application` 中是否存在对应业务用例，且调用真实 Gateway。
3. **UI 暴露**：`shared` 设置面板是否给出可操作入口。

只有三者同时成立，才判定为「已迁移」。

---

## 二、总体结论

| 层次 | 状态 | 说明 |
| :--- | :--- | :--- |
| 数据模型字段 | ⚠️ 大量存在 | `PtiloSettings` 已有 200+ 字段，含大量 Shaft 下载字段 |
| JSON 兼容层 | ✅ 较完整 | `ShaftSettingsCompat` 覆盖大量 Shaft 键，可与 Shaft JSON 往返 |
| 业务行为 | ❌ 大面积缺失 | 20+ 下载字段、收藏/关注/历史/评论/AI/动图等大量字段引用为 0 |
| UI 设置项 | ❌ 覆盖极低 | 下载面板仅 3 项（并发数、目录、单一模板） |

**核心判断：本仓库当前是「兼容 Shaft 的配置外壳 + 功能骨架」，不是「功能等价迁移」。**

---

## 三、逐模块矩阵

上游规模为 `upstream/pixiv-shaft` 中对应 `ui/` 子包的 `.kt` 文件数，仅用于衡量功能面。

| 功能域 | 上游规模 | Ptilo 实际 | 判定 |
| :--- | :--- | :--- | :--- |
| 下载与命名 | download 62 + ui/download 12 | 并发数 / 目录 / 单一模板（3 项） | ❌ 严重缺失 |
| 小说阅读 | ui/novel 87 | 字号 / 行距 / 阅读器 / 本地 TXT | ⚠️ 部分（过滤、标签等缺） |
| 作品详情 | ui/detail 35 | 详情抽屉 / 多页 / 相关作品 | ✅ 基本可用 |
| 推荐/首页 | ui/recommend 26 + ui/home 8 | 推荐 / 关注动态 / 榜单 | ✅ 基本可用 |
| 漫画阅读 | ui/comic 23 | RTL / 双页 / 条漫 / 缩放 | ✅ 基本可用 |
| 画师主页 | ui/user 22 | 作品 / 收藏 / 关注切换 | ✅ 基本可用 |
| 搜索 | ui/search 21 | 历史 / 置顶 / 预设 / 排序 / 过滤 | ⚠️ 部分（部分记忆项为哑字段） |
| 评论 | ui/comments 16 | 查看 / 发表 | ⚠️ 部分（过滤开关为哑字段） |
| 屏蔽 | ui/muted 4 | 标签 / 画师 / 作品 + 遮罩 | ✅ 基本可用 |
| 收藏/书签 | ui/bookmark 2 | 收藏 / 取消 | ⚠️ 部分（私密/镜像/删除开关为哑字段） |
| 历史 | ui/history 2 | 浏览历史列表 / 清空 | ⚠️ 部分（保存/云同步开关为哑字段） |
| 设置 | ui/settings 24 | 6 分类，但下载仅 3 项 | ❌ 覆盖极低 |
| 同步 | webdav 4 + snapshot 29 | WebDAV / GitHub 同步引擎 | ✅ 已有实现（本轮并行新增） |
| 插件 | — | Zipline 插件体系 + 示例 | ✅ 已落地（Ptilo 自有扩展） |

---

## 四、下载模块差距（重点）

### 4.1 Ptilo 现状

`PtiloSettings` 中与下载相关的字段（`Models.kt`）：

```kotlin
val downloadConcurrentTasks: Int = 3,
val fileNameTemplate: String = "{id}_{title}_p{page}",
val desktopDownloadDir: String = "",
```

UI（`PtiloSettingsDetailPanes.kt` 的 `DownloadSettingsDetailPane`）仅暴露上述 3 项。

### 4.2 字段真实引用（排除定义与 JSON 兼容层）

| 字段 | 真实引用 | 字段 | 真实引用 |
| :--- | :--- | :--- | :--- |
| downloadConcurrentTasks | 2 | directDownloadAllImage | 0 |
| fileNameTemplate | 3 | writeTagsToImageExif | 0 |
| desktopDownloadDir | 8 | silentDownload | 0 |
| aria2Enabled | 1 | r18DivideSave / AIDivideSave | 0 |
| aria2RpcUrl | 2 | illustPath / novelPath | 0 |
| | | gifResultPath / gifZipPath / gifUnzipPath | 0 |
| | | webDownloadPath / fileNameJson / rootPathUri | 0 |
| | | downloadWay / downloadLimitType | 0 |
| | | maxConcurrentDownloads | 0 |
| | | saveForSeparateAuthorStatus | 0 |
| | | autoDownloadAfterStar | 0 |
| | | toastDownloadResult / mutedDownloadToasts | 0 |
| | | ugoiraSaveFormat | 0 |

**23 个下载字段中 18 个引用为 0**，即它们只存在于模型与 JSON 兼容层，不驱动任何下载行为。

### 4.3 上游 Shaft 的下载配置体系（未迁移）

| 能力 | 上游实现 | Ptilo |
| :--- | :--- | :--- |
| 按内容类型分桶（插画/动图/小说/合集/简介/备份/日志） | `Bucket` | ❌ 只有单一 Illust 路径 |
| 每桶独立的命名模板 | `BucketConfig.template` | ❌ 单字符串 |
| 存储后端选择 | `StorageChoice`（MediaStore/SAF/AppCache） | ❌ 单一目录 |
| 覆盖策略 | `OverwritePolicy`（Skip/Replace/Rename） | ❌ 无 |
| 页码起始/补零 | `PageNumbering` | ❌ 无（且页码语义固定） |
| 模板引擎 | `TemplateParser` / `TemplateNode` / `TemplateContext` | ❌ 仅 `.replace()` |
| 条件块 | `[?p>1:…]` | ❌ |
| 系列变量 | `{series}` / `{series_order}` / `{chapters}` | ❌ |
| 非法字符清洗 | `FsSanitizer` | ⚠️ 调用处简单替换 |
| 损坏模板兜底 | `SafeTemplateRender` | ❌ |
| WiFi only | `DownloadConfig.wifiOnly` | ❌ |
| EXIF 关键词 / 封面导出 | `ExifKeywordWriter` / `IllustCaptionExporter` | ❌ |
| 重命名清理 / 孤儿清理 | `RenameSweeper` / `MediaStoreOrphanCleaner` | ❌ |

---

## 五、其他功能域的哑字段

以下字段均「存在于模型/兼容层，但真实引用为 0」：

- 收藏：`starWithTagSelectAll`、`privateStar`、`deleteStarIllust`、`filterInvalidBookmarks`、`bookmarkMirrorEnabled`
- 关注：`privateFollow`、`autoFollowAfterStar`
- 历史：`saveViewHistory`、`cloudHistorySync`
- 小说：`novelFilterMinTextLength`、`novelFilterMaxTextLength`、`novelFilterMaxTagNameLength`
- 评论：`filterComment`
- 翻译：`aiTranslateEnabled`
- AI：`defaultUpscaleModel`、`defaultRembgModel`
- 动图：`ugoiraSaveFormat`、`autoPlayUgoira`

---

## 六、本轮已推进（功能真实迁移与测试闭环）

### 6.1 下载域真实迁移与并发调度（`DownloadAndSettingsUseCases.kt`）
- **真并发调度**：`settings.downloadConcurrentTasks` 通过 `kotlinx.coroutines.sync.Semaphore` 驱动多页插画与批量用户插画并发下载，替代原串行阻塞循环。
- **分桶与多目录路由**：
  - `settings.r18DivideSave` 驱动分流至 `R-18/` 目录。
  - `settings.AIDivideSave` 驱动分流至 `AI/` 目录。
  - `settings.saveForSeparateAuthorStatus` 驱动分流至作者专属目录（非法字符经安全清洗）。
  - 支持多重分桶组合（如 `R-18/AI/<AuthorName>_<AuthorId>/`）。
- **下载选项行为真实化**：
  - `settings.directDownloadAllImage`：为 `false` 时仅下载首页 (p0)，为 `true` 时并发下载全部页面。
  - `settings.autoPostLikeWhenDownload`：下载启动时自动调用 `PixivGateway.postLike`。
- **模板引擎**：全量接入 `DownloadNaming.renderIllustPath`，支持条件块 `[?p>1:...]`、补零、非法字符清洗与损坏模板安全兜底。
- **测试覆盖**：`DownloadUseCasesTest.kt`（9 个测试用例，457 行），测试覆盖并发、单/多页、分桶、自动点赞与失败重试。

### 6.2 社交与足迹域真实迁移（`PixivUseCasesExtras.kt`）
- **收藏策略驱动**：`settings.privateStar` 真实驱动默认公开/私密收藏（`restrict` 参数传递）；`settings.deleteStarIllust` 提供取消收藏能力；`settings.autoFollowAfterStar` 收藏后联动自动关注作者；`settings.starWithTagSelectAll` 驱动标签全选预设。
- **关注策略驱动**：`settings.privateFollow` 真实驱动默认公开/私密关注。
- **足迹开关驱动**：`settings.saveViewHistory` 为 `false` 时，各详情与阅读用例严格跳过足迹持久化。
- **信息流过滤**：`filterRankBookmarked`、`filterRecmdBookmarked`、`searchFilterBookmarked` 真实剔除已收藏作品。
- **测试覆盖**：`SocialUseCasesTest.kt`（7 个测试用例，494 行），测试覆盖公开/私密收藏与关注、取消收藏、联动关注、足迹开关与已收藏过滤。

### 6.3 过滤与 AI 决策域真实迁移（`PtiloAiTagRules.kt`）
- **小说长度过滤**：`settings.novelFilterMinTextLength`、`settings.novelFilterMaxTextLength`、`settings.novelFilterMaxTagNameLength` 真实阻断不符长度的小说。
- **评论反垃圾**：`settings.filterComment` 移植 Shaft 32 条内置域名/正则规则，识别纯表情评论与 8+ 连续字符滥发。
- **AI 作品规则**：支持 `deleteAIIllust`、`aiBlockStrength`（0=隐藏, 1=模糊）、内置与用户自定义 AI 标签池、已关注画师豁免白名单与画师例外白名单。
- **测试覆盖**：`PtiloFilterRulesTest.kt`（15 个测试用例，507 行），测试覆盖小说字数、评论反垃圾/纯表情与 AI 标签/白名单。

---

## 七、全量验证与代码规范状态

1. **Gradle 测试**：
   - `:core:domain:jvmTest`：32 个测试全部 PASS（0 failures）。
   - `:core:application:jvmTest`：25 个测试全部 PASS（0 failures）。
   - `:infrastructure:config:jvmTest`：5 个测试全部 PASS（0 failures）。
   - 全仓库 `./gradlew test`：426 个测试全部 PASS。
2. **代码行数规范（AGENTS.md）**：
   - 全库检索 `find . -name '*.kt'`，所有 Kotlin 源码物理行数均 ≤ 1000 行。
   - `PixivUseCasesExtras.kt`（831 行）、`DownloadAndSettingsUseCases.kt`（426 行）、`PtiloAiTagRules.kt`（605 行）、`DownloadUseCasesTest.kt`（457 行）、`SocialUseCasesTest.kt`（494 行）、`PtiloFilterRulesTest.kt`（507 行）。
