# Ptilo ← Pixiv-Shaft 迁移进度追踪

> 架构原则：**UI 底座直接复用 `nsh07/Tomato` (Material 3 Expressive)**，**核心网络与业务逻辑直接复用/对齐 `upstream/pixiv-shaft` (Git Submodule)**，**桌面 GUI、CLI 与 MCP 共用同一套核心用例与 `~/.ptilo/ptilo.db` SQLite WAL 数据库**。

---

## 一、总览进度

| 模块 | 状态 | 已完成内容 | 待迁移 / 下一阶段 |
| :--- | :--- | :--- | :--- |
| **1. 认证与多账号** | ✅ 已完成 | 内置浏览器 WebView PKCE 自动拦截回调、外部浏览器 + `pixiv://` URL Scheme + 剪贴板自动识别、Refresh Token 登录、多账号切换/移除、CLI 交互式/无头登录 (`ptilo auth login/switch/remove`) | 游客注册 / Cookie 同步（可选） |
| **2. Shaft 网络引擎** | ✅ 已完成 | 直接编译复用 `upstream/pixiv-shaft` 的 `ImageHostManager`、`PixivHeaders`、`AppApiTimeouts`、`WebApiTimeouts`、`IPv4OnlyDns`；完整迁移免翻直连 (`autoFuckChina`)、DoH (`useSecureDns`)、隔离 No-SNI TLS、5 档图床镜像、自定义图床/App API 代理 (`PxveAPI`)/GitHub 代理、HTTP/SOCKS5 代理主机端口、四维网络诊断与样本吞吐测速 | Cronet/HTTP3 可选探测（桌面 JVM 侧用 OkHttp HTTP/2 + DoH 替代） |
| **3. 发现与内容流** | ✅ 已完成 | 今日榜、为你推荐、关注动态 (`v2/illust/follow`)、我的收藏 (`v1/user/bookmarks/illust`)、本地浏览历史、本周/本月/原创/新人榜；支持 `nextCursor` 分页加载更多 | 漫画榜 (`mode=day_manga`)、R-18 独立排行榜开关、发现页下拉刷新 |
| **4. 搜索与筛选** | ✅ 已完成 | 插画搜索 + **画师搜索**双模式切换、**热门标签趋势** (`v1/trending-tags/illust`)、排序 (最新/最早/热门/男女向/高收藏)、AI 过滤、R-18 过滤、尺寸过滤、`nextCursor` 分页加载 | 搜索历史持久化与固定标签 (Pinned Search)、小说/系列高级筛选 |
| **5. 作品详情与画廊** | ✅ 已完成 | 侧边详情抽屉、多页原图完整翻页查看 (`v1/illust/detail` `pageUrls`)、标签点击跳转搜索、收藏/取消收藏、**相关作品推荐** (`v2/illust/related`)、**作品评论区查看与发表** (`v3/illust/comments` & `v1/illust/comment/add`) | 动图 (Ugoira) 帧拉取与播放/GIF 导出、作品描述 HTML 富文本渲染 |
| **6. 画师主页与社交** | ✅ 已完成 | 独立画师主页 (`PtiloArtistDialog`)、头像/简介/作品统计、关注/取消关注 (`v1/user/follow/add` & `delete`)、TA 的作品 / TA 的收藏双瀑布流、一键批量下载画师作品 | 关注列表页（查看我关注的所有画师）、悄悄关注 (Private Follow) |
| **7. 小说阅读与导出** | ✅ 已完成 | 小说搜索、双栏阅读器、字号/行距持久化、章节前后翻页、TXT / Markdown 导出 | 小说收藏/书签 (Novel Marker)、小说系列详情与追更 (Watchlist) |
| **8. 下载中心与队列** | ✅ 已完成 | GUI / CLI 共享 SQLite 持久化任务队列、断点续传、并发线程数控制、自定义目录与文件名模板、取消任务、打开目录 | 任务失败一键重试、批量多选下载、下载完成系统通知 |
| **9. 屏蔽与过滤系统** | 🚧 待迁移 | 已支持搜索级 AI / R-18 过滤 | 标签屏蔽 (Mute Tag)、画师屏蔽 (Mute User)、单作品屏蔽与管理页 |
| **10. Tomato Expressive UI 与设置** | ✅ 已完成 | 完整复用 Tomato 原版 `HorizontalFloatingToolbar` 悬浮 Dock、`SegmentedListItem`、`LargeFlexibleTopAppBar`、`ThemePickerListItem`、`ColorSchemePickerListItem`、`SliderListItem`、`LicenseBottomSheet`；动态配色/主题/AMOLED 持久化；桌面端可选左侧 `NavigationRail` 侧栏开关；中/英/日三语 i18n；独立备份与恢复页（原生文件对话框 + Shaft JSON 往返脱敏）；独立关于页；标准 SVG 矢量图标 (`assets/ptilo_icon.svg`) | 全局快捷键（搜索、翻页、下载）、系统托盘常驻（可选） |
| **11. Agent-First CLI & MCP** | ✅ 已完成 | 直接复用 Shaft `pixiv-login` 零配置登录；支持多账号 `auth list/switch/remove` 及全局 `--account <uid>` 单次命令隔离；补齐 `feed home/following/history`、`user info/works/bookmarks/follow/unfollow`、`search trending`、`illustration related/comments/comment` 及核心/CLI 单元测试 | 动图 Ugoira CLI 导出、屏蔽词 CLI 管理 |

---

## 二、下一阶段推荐推进顺序

1. **动图 (Ugoira) 播放与导出**：接入 `v1/ugoira/metadata`，下载 zip 帧包在桌面端 `Canvas` 按帧延迟逐帧播放并支持导出 GIF。
2. **屏蔽管理（Mute System）**：在 SQLite 中增加 `muted_tags` / `muted_users` 表并在发现/搜索列表自动过滤，在设置页提供屏蔽管理面板。
3. **搜索历史与我关注的画师列表**：持久化搜索词历史（含置顶），并在发现页增加「我关注的画师」入口。
4. **小说收藏与系列追更**：接入 `v2/novel/bookmark/add` 与小说系列页。
