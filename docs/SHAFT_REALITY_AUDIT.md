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

## 六、本轮已推进（可复用资产）

为补齐下载命名体系，已从上游 Shaft **直接移植并适配**纯逻辑层到
`core/domain/src/commonMain/kotlin/org/ptilo/core/domain/download/`：

| 文件 | 来源 | 适配点 |
| :--- | :--- | :--- |
| `DownloadModels.kt` | Bucket / Author / Flag / RelativePath / ItemMeta | `Instant` → `Long` |
| `TemplateNode.kt` | Condition / TemplateNode | 无 |
| `TemplateParser.kt` | TemplateParser | 无 |
| `PageNumbering.kt` | PageNumbering | 无 |
| `TemplateContext.kt` | TemplateContext | `java.time` → 纯算术 UTC 格式化；去 `ConcurrentHashMap` |
| `Template.kt` | Template | 去 `DownloadsRegistry` 单例依赖 |
| `DefaultTemplates.kt` | DefaultTemplates | 无 |
| `SafeTemplateRender.kt` | SafeTemplateRender | 去 `ConcurrentHashMap` |
| `FsSanitizer.kt` | FsSanitizer | `Character.toChars` → 代理对安全截断 |
| `DownloadConfig.kt` | OverwritePolicy / StorageChoice / BucketConfig / BucketDefaults / DownloadConfig | `android.net.Uri` → `String`；新增 `Directory` |
| `DownloadNaming.kt` | 新增桥接层 | 把 Ptilo 扁平设置接入模板引擎 |

配套：`DownloadTemplateTest.kt`（14 个用例，覆盖变量/条件/补零/清洗/兜底/分桶/日期）全部通过。

同时把 `DownloadAndTaskUseCases.buildFileName` 从 `.replace()` 升级为
`DownloadNaming.renderIllustPath`，使真实下载走完整模板引擎。

---

## 七、后续路线（按优先级）

1. **P0：下载配置持久化 + UI**：为 `PtiloSettings` 增加 `downloadConfig`（分桶模板/存储/覆盖策略/页码规则），并在下载面板暴露。
2. **P0：覆盖率提升**：把 `downloadConcurrentTasks` 真正用于并发调度（当前未驱动并发）。
3. **P1：存储后端**：Desktop `Directory`、Android `MediaStore` / `SAF` 适配。
4. **P1：清理哑字段**：对第五节的字段，要么实现行为，要么标注为「兼容占位」并从 UI 说明中移除。
5. **P2：EXIF / 封面 / 重命名清理**：按用户需求逐步补齐。
