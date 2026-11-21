<p align="right">
  <strong>中文</strong> · <a href="./README.en.md">English</a>
</p>

<p align="center">
  <img src="./assets/readme/hero-zh.svg" width="100%" alt="Ptilo — Material 3 Expressive 跨平台 Pixiv 桌面端与 Agent-First 原生 CLI / MCP 客户端">
</p>

**Ptilo** 是一个基于 Kotlin Multiplatform 与 Compose Multiplatform 构建的 Pixiv 桌面端及 Agent-First CLI / MCP 客户端。UI 底座复用 [Tomato](https://github.com/nsh07/Tomato) 的 Material 3 Expressive 组件体系，网络引擎对齐 [Pixiv-Shaft](https://github.com/CeuiLiSA/Pixiv-Shaft)，桌面 GUI、命令行工具 `ptilo` 与 MCP 工具边界共用同一套核心用例和 `~/.ptilo/ptilo.db`（SQLite WAL）本地数据库。

---

## 核心架构

<p align="center">
  <img src="./assets/readme/architecture.svg" width="100%" alt="Ptilo 三端共享核心架构：Desktop GUI、Agent-First CLI 与 MCP 共用 Core Use Cases、Shaft 网络引擎与 SQLite WAL 存储">
</p>

- **三端状态同步**：在桌面端登录的多账号、收藏、浏览历史与下载任务队列，在 CLI 和 MCP 中实时共享；支持 `--account <uid>` 单次命令账号隔离，不篡改全局活跃账号。
- **Shaft 网络引擎**：支持免翻直连（`autoFuckChina`）、DoH（`useSecureDns`）、隔离 No-SNI TLS、5 档图床镜像、自定义代理（HTTP/SOCKS5/PxveAPI）以及四维网络诊断。
- **Agent-First CLI & MCP**：所有 CLI 命令支持 `--json` 结构化 Envelope 输出、`--no-input` 无头执行和确定性退出码；`:mcp` 模块已暴露 10 项核心工具契约供 AI Agent 直接编排。

## 快速开始

需要 **JDK 17+**（Gradle 会自动管理 Kotlin 与 Compose Multiplatform 依赖）。

### 1. 运行桌面端 GUI

```bash
./gradlew :desktopApp:run
```

开发界面时，使用自动热重载：

```bash
./desktopApp/scripts/hot-run.sh
```

脚本仅为热重载禁用 Gradle 配置缓存，避免持续构建读不到任务图。在 macOS 上，这个脚本会避免复用 Gradle 守护进程，以免启动时只出现 Dock 图标。若普通启动也遇到此问题，运行 `./gradlew --no-daemon :desktopApp:run`。

热重载用于界面迭代。修改数据模型的构造函数、接口签名或跨模块依赖后，请结束当前热重载会话并重新启动；若出现 `NoSuchMethodError`，仅关闭报错弹窗或重新进入页面不会更新已加载的类。

打包原生安装包（支持 macOS `.dmg`、Windows `.exe`、Linux `.AppImage` / `.deb` / `.rpm`）：

```bash
./gradlew :desktopApp:packageDistributionForCurrentOS
```

### 2. 使用 Agent-First CLI (`ptilo`)

安装到本地分发目录，或直接通过 Gradle 运行：

```bash
./gradlew :cli:installDist
alias ptilo="./cli/build/install/ptilo/bin/ptilo"
```

常用命令示例：

```bash
# 1. 登录 Pixiv（支持交互式浏览器 PKCE、--refresh-token 或无头 --no-input 两步登录）
ptilo auth login
ptilo auth list

# 2. 搜索插画并输出结构化 JSON（支持 6 档排序、AI / R-18 / 尺寸筛选）
ptilo search illustrations "白面鸮" --sort POPULAR_DESC --ai HIDE_AI --limit 20 --json

# 3. 查看首页排行、画师作品与热门标签
ptilo feed home --mode day
ptilo search trending
ptilo user works <artist_uid>

# 4. 下载插画原图或导出小说（写入与 GUI 共享的持久化任务队列）
ptilo download illustration <illust_id> -o ./downloads
ptilo novel export <novel_id> --format md -o ./novels
ptilo tasks list

# 5. 查看网络诊断与已注册的 MCP 工具清单
ptilo settings diagnostics
ptilo mcp tools --json
```

<details>
<summary>查看完整 CLI 命令组与 MCP 工具契约</summary>

| 命令组 | 核心子命令 | 说明 |
| --- | --- | --- |
| `auth` | `status` / `login` / `list` / `switch` / `remove` | 多账号认证、PKCE / Refresh Token 登录与切换 |
| `feed` | `home` / `following` / `history` | 今日/周/月/原创/新人榜、关注动态与浏览历史 |
| `search` | `illustrations` / `novels` / `users` / `trending` | 插画/小说/画师搜索与热门标签趋势 |
| `user` | `info` / `works` / `bookmarks` / `follow` / `unfollow` | 画师主页信息、作品/收藏列表与关注操作 |
| `illustration` | `info` / `related` / `comments` / `comment` | 插画元数据、相关作品与评论区读写 |
| `ugoira` | `export` | 动图帧序列解包与高质量 GIF / ZIP 导出 |
| `mute` | `list` / `add` / `remove` | 标签、画师与单作品屏蔽规则管理 |
| `watchlater` | `list` / `add` / `remove` | 本地「稍后再看」离线画廊管理 |
| `bookmarks` | `list` / `add` / `remove` | 个人收藏管理 |
| `download` | `illustration` / `user` / `novel` | 原图/批量画师作品下载与小说导出 |
| `novel` | `read` / `export` | 小说正文读取与 TXT / Markdown 导出 |
| `settings` | `get` / `set` / `export` / `import` / `diagnostics` | Shaft JSON 兼容配置往返（自动脱敏）与四维网络诊断 |
| `tasks` | `list` / `status` / `cancel` / `retry` | 查看、取消与一键批量重试下载任务 |
| `mcp` | `tools` | 列出 `PtiloMcpToolRegistry` 中的 18 项 MCP 工具规范 |

</details>

### 3. Homebrew 安装（macOS）

通过自建 tap 安装桌面端（当前仓库为私有且尚无 Release，安装前请先阅读说明）：

```bash
brew tap HibernalGlow/ptilo
brew install --cask ptilo
```

详见 [`homebrew/README.md`](./homebrew/README.md)：分架构 DMG、升级/卸载方法，以及发版后更新 Cask 的步骤。

## 功能进度与路线图

详细迁移记录见 [`docs/SHAFT_MIGRATION_PROGRESS.md`](./docs/SHAFT_MIGRATION_PROGRESS.md)：

| 模块 | 状态 | 当前覆盖范围 |
| --- | --- | --- |
| 认证与多账号 | ✅ 已完成 | 内置 WebView PKCE 拦截、外部浏览器 `pixiv://` 回调、Refresh Token、多账号切换与 CLI `--account` 隔离 |
| Shaft 网络引擎 | ✅ 已完成 | 直连、DoH、No-SNI TLS、5 档图床镜像、HTTP/SOCKS5 代理、四维网络诊断、Aria2 RPC 远程下载联动 |
| 发现与搜索 | ✅ 已完成 | 排行榜/推荐/关注/收藏/历史、历史榜单日期选择器（时间旅行回溯）、插画/画师双搜、热门标签趋势、AI / R-18 / 尺寸筛选 |
| 详情、画师与阅读器 | ✅ 已完成 | 侧边详情抽屉、多页原图翻页、画师主页、关注管理弹窗、日漫右起/条漫/双页跨页漫画阅读器、双栏小说阅读、断点书签同步与本地 TXT 导入 |
| 动图与屏蔽系统 | ✅ 已完成 | Ugoira 动图交互式 Canvas 逐帧播放器与 GIF/WebP/Zip 导出；SQLite 屏蔽系统与卡片毛玻璃「点击揭晓」、设置页独立屏蔽面板；四维以图搜图；本地「稍后再看」 |
| 下载中心与 Expressive UI | ✅ 已完成 | 断点续传持久化队列、任务失败一键重试、Tomato 悬浮 Dock / 侧边栏切换、动态配色与中/英/日三语、全量单文件 ≤ 1000 行架构审计 |

## 视觉印象：抚云间

项目名 **Ptilo** 源自白面鸮（*Ptilopsis*），视觉配色以《明日方舟》0011 韵系列皮肤「抚云间」为灵感——取墨嶂青与云宣白构筑阅读对比，以鸢尾岚衔接羽毛徽标 `assets/ptilo_icon.svg`，并以弦月金与霞落绯作克制点缀。

<p align="center">
  <img src="./assets/readme/palette-strip.svg" width="100%" alt="抚云间视觉色板：墨嶂青 #1B2332、云宣白 #F5F6FA、鸢尾岚 #6D77B0、烟云灰 #99A3C4、弦月金 #DEC27A、霞落绯 #CF7B88">
</p>

## 致谢与协议

- UI 底座与 Material 3 Expressive 组件设计基于 [nsh07/Tomato](https://github.com/nsh07/Tomato)。
- 网络直连、图床路由与配置兼容层对齐 [CeuiLiSA/Pixiv-Shaft](https://github.com/CeuiLiSA/Pixiv-Shaft)。
- 本项目遵循 [GNU General Public License v3.0](./LICENSE) 开源协议。
