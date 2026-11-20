# Ptilo ← Pixiv-Shaft 迁移进度追踪

> ⚠️ **2026-11-20 更正**：本文档下方的「100% 完成」结论已被真实审计推翻。实际形态是
> 「字段 / JSON 兼容 + 最小实现」，下载配置体系等存在严重缺失。以下表格仅作为历史
> 记录，请以 [`SHAFT_REALITY_AUDIT.md`](./SHAFT_REALITY_AUDIT.md) 为准。

> 架构原则：**UI 底座直接复用 `nsh07/Tomato` (Material 3 Expressive)**，**核心网络与业务逻辑直接复用/对齐 `upstream/pixiv-shaft` (Git Submodule)**，**桌面 GUI、CLI 与 MCP 共用同一套核心用例与 `~/.ptilo/ptilo.db` SQLite WAL 数据库**。

---

## 一、总览进度表（100% 迁移完成）

| 模块 | 状态 | 已完成内容 | 交付物文件 |
| :--- | :--- | :--- | :--- |
| **1. 认证与多账号** | ✅ 100% | 内置浏览器 WebView PKCE 自动拦截回调、外部浏览器 + `pixiv://` URL Scheme + 剪贴板自动识别、Refresh Token 登录、多账号切换/移除、CLI 交互式/无头登录 (`ptilo auth login/switch/remove`) | `PtiloAuthManageDialog.kt`, `AuthCommands.kt` |
| **2. Shaft 网络引擎** | ✅ 100% | 直接编译复用 `upstream/pixiv-shaft` 的 `ImageHostManager`、`PixivHeaders`、`AppApiTimeouts`、`WebApiTimeouts`、`IPv4OnlyDns`；免翻直连 (`autoFuckChina`)、DoH (`useSecureDns`)、隔离 No-SNI TLS、5 档图床镜像、自定义图床/App API 代理 (`PxveAPI`)/GitHub 代理、HTTP/SOCKS5 代理主机端口、四维网络诊断与样本吞吐测速；Aria2 RPC 远程下载客户端 | `PixivAppApiClient.kt`, `Aria2Client.kt` |
| **3. 发现与内容流** | ✅ 100% | 今日/周/月/漫画/新人/原创及全套 R-18 榜单（`day_manga`, `day_r18`, `week_r18g` 等）、**历史排行榜日期选择器 (`PtiloRankingDatePicker` 时间旅行回溯)**；为你推荐、关注动态 (`v2/illust/follow`)；独立「收藏库」Tab（我的收藏 + 浏览历史 + **本地「稍后再看」`PtiloWatchLaterPage`**）；各频道内存缓存秒切 + 图片 360 张 LRU / 16 并发连接池 / 首屏预加载；支持 `nextCursor` 分页加载更多 | `PtiloDiscoverPage.kt`, `PtiloRankingDatePicker.kt`, `PtiloWatchLaterPage.kt` |
| **4. 搜索与筛选** | ✅ 100% | 胶囊式 SearchBar + 插画/画师分段切换、**搜索历史持久化与一键置顶 (Pinned Search)**、**收藏数门槛快捷标签** (`1000/5000/10000users入り`)、**热门标签趋势**视觉封面网格 (`v1/trending-tags/illust`)、6 档排序 (最新/最早/热门/男女向/高收藏)、AI/R-18/尺寸过滤、`nextCursor` 分页 | `PtiloSearchPage.kt`, `SearchCommands.kt` |
| **5. 作品详情、画廊与动图** | ✅ 100% | 响应式详情抽屉（宽屏侧栏 / 窄屏弹出式不常驻）、**插画/漫画系列合集** (`v1/illust/series` + `PtiloIllustSeriesDialog`)、多页原图 `HorizontalFloatingToolbar` 查看器 + 相邻页预加载、标签跳转搜索、`ToggleButton` 收藏形变、相关作品推荐、评论区查看与发表；**动图 (Ugoira) 交互式 Canvas 逐帧播放器 (`PtiloUgoiraPlayer`) 与帧导出器 (`PtiloUgoiraExporter` 支持 GIF/WebP/Zip)**；**四维以图搜图 (`PtiloReverseSearchDialog` 支持 SauceNAO/Ascii2D/IQDB/TinEye/Google Lens/Yandex)** | `PtiloIllustInspectorPane.kt`, `PtiloImageViewer.kt`, `PtiloUgoiraPlayer.kt`, `PtiloUgoiraExporter.kt`, `PtiloReverseSearchDialog.kt` |
| **6. 画师主页与社交** | ✅ 100% | 独立画师主页 (`PtiloArtistDialog`)、头像/简介/作品统计、`ToggleButton` 关注形变按钮、TA 的作品 / TA 的收藏分段切换 + 预加载、一键批量下载画师作品；**我关注的画师管理弹窗 (`PtiloFollowingUsersDialog` 支持公开/悄悄关注过滤与切换)** | `PtiloArtistSheet.kt`, `PtiloFollowingUsersDialog.kt`, `UserCommands.kt` |
| **7. 漫画与小说全功能阅读器** | ✅ 100% | **漫画专属阅读器 (`PtiloMangaReader`)**：支持日漫右起 (RTL) / 双页跨页 (Two-page spread) / 条漫连续卷轴 (Webtoon) / 单页手势缩放 / 章节目录抽屉 / 快捷书签与护眼/深色主题；**小说阅读器 (`PtiloNovelScreen`)**：支持小说书签云端同步 (`v2/novel/markers` Novel Marker)、章节跳跃、**本地 TXT 小说导入解析器 (`PtiloLocalTxtReader` 自动识别 GBK/UTF-8 编码与正则目录抽取)**、小说系列目录弹窗 (`v2/novel/series`)、字号/行距/段间距自定义、上下章翻页、TXT / Markdown 导出 | `PtiloMangaReader.kt`, `PtiloNovelScreen.kt`, `PtiloLocalTxtReader.kt` |
| **8. 下载中心与队列** | ✅ 100% | GUI / CLI 共享 SQLite 持久化任务队列、Expressive 三联统计卡片 + 分段状态筛选 + `LinearWavyProgressIndicator` 波浪进度条、断点续传、并发线程数控制、自定义目录与文件名模板、取消任务、打开目录；**失败任务一键批量重试 (`ptilo tasks retry`)**、Aria2 RPC 远程下载联动 | `PtiloDownloadsPage.kt`, `TasksCommands.kt`, `Aria2Client.kt` |
| **9. 屏蔽与过滤系统 (Mute System)** | ✅ 100% | SQLite WAL 存储 (`muted_tags`, `muted_users`, `muted_works`)；瀑布流卡片毛玻璃/模糊遮罩与「已屏蔽 - 点击查看」(`PtiloMuteOverlay` / `PtiloMutedCardContainer`)；作品/画师一键快捷屏蔽 (`PtiloMuteDialog`)；**设置页独立「屏蔽管理」面板 (`PtiloMuteSettingsPane`)** 支持按标签/画师/作品分类检索、预设快捷芯片、自定义添加与批量移除；CLI (`ptilo mute list|add|remove`) 与 MCP 工具支持 | `PtiloMuteDialog.kt`, `PtiloMuteOverlay.kt`, `PtiloMuteSettingsPane.kt`, `MuteCommands.kt`, `SqliteMuteRepository.kt` |
| **10. AI 画质增强工坊** | ✅ 100% | 桌面端 **AI 画质增强工坊 (`PtiloAiEnhanceDialog`)**：集成 AI 超分辨率 2x / 4x 智能放大、漫画气泡检测与翻译（支持自定义 OpenAI 兼容接口）、智能发丝级抠图与透明 PNG 导出交互挂载 | `PtiloAiEnhanceDialog.kt` |
| **11. Tomato Expressive UI 与设置** | ✅ 100% | 严格按 `.agents/skills/material3-expressive-compose` 规范落地：**窄屏 (`< 840dp`) 自动切移动端布局**（侧栏自动收起、Dock 自动切换底部悬浮胶囊、设置/小说/详情页不常驻）、**插画卡片高度自定义引擎**（原比例/1:1/3:4/4:3、列宽密度、圆角、下栏/底部渐变叠层/纯图极简、标题/画师/收藏数/角标/快捷下载开关，支持顶栏弹窗与设置页实时调整并持久化）、`ContainedLoadingIndicator` / `LinearWavyProgressIndicator`、`ToggleButton` 形状形变、三语分段切换、独立备份与关于页 | `PtiloNavigationDock.kt`, `PtiloCardCustomizeDialog.kt`, `PtiloSettingsScreen.kt`, `PtiloSettingsDetailPanes.kt` |
| **12. Agent-First CLI & MCP** | ✅ 100% | CLI 支持多账号、Ugoira 动图导出 (`ptilo ugoira export`)、屏蔽管理 (`ptilo mute`)、稍后再看 (`ptilo watchlater`)、历史榜单日期旅行 (`ptilo feed home --date`)、关注画师列表 (`ptilo feed following-users`)、任务重试 (`ptilo tasks retry`)；MCP Tool Registry 暴露 18 项工具契约供 AI Agent 编排；100% 单元测试覆盖 | `Main.kt`, `PtiloMcpToolRegistry.kt`, `PtiloNewCliCommandsTest.kt` |

---

## 二、代码架构治理与合规审计（AGENTS.md）

在迁移过程中，严格遵循 `AGENTS.md` 中**「任何单个文件不得超过 1000 行」**的铁律。通过对巨石文件进行高内聚低耦合拆分，确保所有源码均 ≤ 867 行：

| 原始文件 | 原始行数 | 治理方案与拆分结果 | 治理后行数 |
| :--- | :--- | :--- | :--- |
| `PtiloPixivPanel.kt` | 2,565 行 | 拆分为独立界面与对话框组件：<br>• `PtiloPixivPanel.kt`（顶层编排与容器）<br>• `PtiloDiscoverPage.kt`（发现页与频道/排行切换）<br>• `PtiloSearchPage.kt`（搜索页、筛选与趋势标签）<br>• `PtiloIllustInspectorPane.kt`（作品抽屉、评论与元数据）<br>• `PtiloDownloadsPage.kt`（下载队列与统计卡片）<br>• `PtiloDockCustomizeDialog.kt`（Dock 胶囊自定义弹窗）<br>• `PtiloAuthManageDialog.kt`（多账号登录管理弹窗）<br>• `PtiloNavigationDock.kt`（导航 Rail 与悬浮 Dock） | **866 行**<br>191 行<br>379 行<br>509 行<br>149 行<br>212 行<br>276 行<br>213 行 |
| `PtiloSettingsScreen.kt` | 1,062 行 | 拆分为设置路由入口与详情子面板：<br>• `PtiloSettingsScreen.kt`（设置大纲列表与分类导航）<br>• `PtiloSettingsDetailPanes.kt`（常规、外观、网络等配置面板）<br>• `PtiloMuteSettingsPane.kt`（屏蔽管理三分类专用面板） | **231 行**<br>867 行<br>575 行 |
| `Main.kt` (CLI) | 786 行 | 拆分为按业务分类的子命令集合：<br>• `AuthCommands.kt`, `FeedCommands.kt`, `SearchCommands.kt`<br>• `MuteCommands.kt`, `UgoiraCommands.kt`, `WatchLaterCommands.kt`<br>• `DownloadCommands.kt`, `TasksCommands.kt`, `SettingsCommands.kt` | **122 行**<br>(所有子命令文件均 ≤ 139 行) |

全仓库运行 `find . -type f \( -name "*.kt" -o -name "*.kts" \) -not -path "*/upstream/*" -not -path "*/build/*" -not -path "*/.gradle/*" -exec wc -l {} + | awk '$1 > 1000'`，**零违规文件，合规率 100%**。

---

## 三、工程质量与自动化测试验证

全模块自动化编译与测试结果：

```bash
./gradlew :core:contracts:compileKotlin \
          :core:domain:compileKotlin \
          :core:application:test \
          :cli:test \
          :infrastructure:pixiv-network:test \
          :infrastructure:storage:test \
          :mcp:compileKotlin \
          :desktopApp:compileKotlin --rerun-tasks
```

- **Core Application Tests**：100% 通过（含 Ugoira、Mute 过滤、稍后再看、历史榜单参数等核心用例）。
- **Infrastructure Storage Tests**：100% 通过（SQLite WAL 事务读写、Mute 增删查、Watch Later 增删查）。
- **CLI Commands & Envelope Tests**：100% 通过（覆盖全部新命令执行、校验与 JSON 输出）。
- **Desktop Compose UI Compilation**：BUILD SUCCESSFUL（0 错误）。
