<div align="center">

<p align="right">
  <strong>简体中文</strong> · <a href="./README.en.md">English</a>
</p>

<a href="https://github.com/HibernalGlow/Ptilo">
  <img src="./assets/readme/hero-zh.svg" width="100%" alt="Ptilo — Material 3 Expressive 跨平台 Pixiv 客户端与 Agent-First CLI / MCP 引擎">
</a>

<br><br>

<img src="./assets/readme/badges.svg" width="100%" alt="Ptilo 项目徽章：Kotlin 2.4.20、Compose Multiplatform 1.13、Material 3 Expressive、Desktop & Android、GPL-3.0、Room 3 WAL、PiPixiv ECH + Shaft QUIC、Zipline 1.28、18+ MCP Tools、v2.0.1">

<br>

**Ptilo** 是一个基于 Kotlin Multiplatform 与 Compose Multiplatform 编写的第三方 Pixiv 客户端，覆盖 **Desktop（macOS / Windows / Linux）**、**Android**、**Agent-First CLI (`ptilo`)** 与 **MCP 工具边界**。

UI 底座复用 [Tomato](https://github.com/nsh07/Tomato) 的 Material 3 Expressive 组件体系，直连传输直接复用 [PiPixiv](https://github.com/darriousliu/PiPixiv) 的 ECH / No-SNI TLS 实现，下载、搜索增强与 QUIC 能力对齐 [Pixiv-Shaft](https://github.com/CeuiLiSA/Pixiv-Shaft)。桌面端、命令行与 MCP 共用同一套核心用例和 `~/.ptilo/ptilo_room.db`（Room 3 + SQLite WAL）数据库。

</div>

> [!NOTE]
> 本项目是非官方第三方 [Pixiv](https://www.pixiv.net) 客户端，仅用于学习与个人日常浏览。所有插画、漫画与小说作品的版权均归原作者或 Pixiv 所有。

<div align="center">
  <img src="./assets/readme/capabilities-zh.svg" width="100%" alt="Ptilo 24 项核心能力矩阵">
</div>

## 功能特性

<table>
<tr>
<td width="50%" valign="top">

#### 统一流与发现页
- 插画与小说通过**媒体透镜**和混合卡片在同一条流里共存，不用来回切整套模式；R-18 作为可隐藏的标签页收在发现/推荐内。
- 支持今日 / 周 / 月 / 原创 / 新人 / 漫画 / R-18 榜单，带**历史榜单日期选择器**随时翻回任意一天。
- 发现页模块顺序可自定义；推荐历史按批次缩略图存进收藏库，支持滚动自动加载开关。
- 6 档排序、时间范围、收藏数门槛（`1000 / 5000 / 10000users入り`）、AI 三态开关与尺寸筛选，筛选栏单屏直出不折腾滚动。

#### 画师工作区与悬浮气泡
- `PtiloArtistWorkspaceHost` 在桌面与平板端保留侧边导航栏，顶栏只留头像、昵称、简介统计和关注按钮，常用动作收进底部悬浮 MD3E 胶囊栏。
- **工作区气泡栏**把圆形画师气泡与方形小说进度气泡放在一起：桌面端最多 3 个嵌入侧栏、超出部分悬浮在侧栏旁，移动端变成可拖拽的边缘把手。
- 瀑布流卡片区分 4 种画师状态（已关注 / 收藏过作品 / 普通 / 已屏蔽）并高亮标签；收藏作品时触发原地连体胶囊动画，点一下直接跳进画师主页。

#### 小说、漫画与动图阅读器
- **NovelReaderV3（CMP）**：移植自 Shaft 的小说阅读器，进度条直接标出内嵌插图位置，悬停或轻点预览、长按跳转；支持云端书签同步、系列目录、本地 TXT 自动识别编码（GBK / UTF-8）导入与 Markdown/TXT 导出。
- **漫画阅读器**：日漫右起（RTL）、双页跨页、条漫连续卷轴与单页缩放，带章节目录与快捷书签。
- **Ugoira 与以图搜图**：Canvas 逐帧播放器，支持导出 GIF / WebP / 原始帧 ZIP；内置 SauceNAO、Ascii2D、IQDB、TinEye 等多引擎以图搜图。

#### 搜索预设与本地热度采集
- 不用 Pixiv Premium，也能按自定义搜索预设在本地跑增量采集与历史快照刷新，生成本地热度榜。
- GUI 关闭后同样能定时跑：在搜索页「本地热度榜 → 采集设置」开启自动采集，macOS 可配合 `launchd` 定期执行 `ptilo --no-input --json preset collect`，GUI 与 CLI 共用数据库租约不打架。

</td>
<td width="50%" valign="top">

#### 双上游直连网络与全链路自检
- **App API 与 OAuth** 在直连模式下优先走 `upstream/pipixiv` 的 ECH（Conscrypt），强制校验服务器证书与原始主机名，不做 POST 重放。
- **图床流量**走独立 No-SNI TLS 路径，并内置 5 档图床镜像（含 `pixiv.cat` / `pixiv.re` / `pixiv.nl` 与自定义域名）。
- **Web 与下载**对齐 `upstream/pixiv-shaft` 的 QUIC（Cronet）与断点续传；同时支持 HTTP / SOCKS5 与 PxveAPI 代理覆盖。
- 内置 **Shaft 完整直连测试**（GUI 与 `ptilo direct-test` 共用）：逐项检查 DNS 污染、IPv6、DoH、5 秒握手采样、CDN 节点、样例图片测速与指定作品 API 探测。

#### 断点续传、屏蔽与本地收藏库
- 桌面端、CLI 与 MCP 共用 Room 3 持久化下载队列，支持断点续传、并发数控制、文件名模板、失败任务一键重试，以及 **Aria2 RPC** 远程推送到 NAS。
- **屏蔽系统**：按标签、画师、单作品分表存入 SQLite，瀑布流卡片自动毛玻璃遮罩并支持「点击揭晓」；设置页带独立屏蔽管理面板。
- **本地稍后再看（Watch Later）**：纯本地离线画廊，随手存、随时看，不回传服务器。

#### Agent-First CLI 与 MCP 工具边界
- 16 组 CLI 命令全部支持 `--json` 结构化 Envelope 输出、`--no-input` 无头执行和确定性退出码。
- 多账号管理支持内置 WebView PKCE、外部浏览器 `pixiv://` 回调和 Refresh Token；CLI 支持 `--account <uid>` 单次命令账号隔离，不改全局默认账号。
- `:mcp` 模块内置 **18 项核心工具契约**，并自动汇总已启用 Zipline 插件注册的动态工具，AI Agent 可直接编排。

#### Zipline 插件沙箱（`.ptplugin`）
- 基于 Cash App Zipline `1.28.0` 运行 Kotlin/JS 插件，宿主严格隔离登录凭据、网络代理与底层数据库。
- 安装包校验路径穿越、解压体积上限与 SHA-256；插件升级若新增权限会挂起激活，直到用户在 GUI 或 `ptilo plugin approve` 显式确认。
- 已开放查询改写、搜索源、结果过滤、自定义排序、作品动作、CLI 命令与 MCP 工具扩展点。

</td>
</tr>
</table>

## 核心架构

<div align="center">
  <img src="./assets/readme/architecture.svg" width="100%" alt="Ptilo 四端共享清洁架构图">
</div>

- **四端共用核心**：Desktop GUI（`:desktopApp`）、Android App（`:androidApp`）、命令行工具（`:cli`）与 MCP 边界（`:mcp`）全部调用同一套 `:core:application` 用例与 `:shared` 共享层，不再为不同端写重复逻辑。
- **统一 Room 3 存储**：新版 Desktop GUI、CLI 与 MCP 共用 `~/.ptilo/ptilo_room.db`（首次启动会自动从旧 `~/.ptilo/ptilo.db` 只读迁移并校验）；Android 使用应用私有目录中的 `ptilo_room.db`。详见 [`docs/PTILO_STORAGE_UPGRADE.md`](./docs/PTILO_STORAGE_UPGRADE.md)。
- **清晰的上游边界**：ECH / TLS / `DirectSocket` 直接编译自 `upstream/pipixiv` 源码目录，QUIC / 搜索增强 / 断点续传通过薄适配层对接 `upstream/pixiv-shaft`，不复制改包名，也不做脆弱的字符串补丁代码生成。

## 双上游直连管道

<div align="center">
  <img src="./assets/readme/network-pipeline.svg" width="100%" alt="Ptilo 双上游直连网络管道图">
</div>

详细路由优先级、Conscrypt 平台依赖与实测命令见 [`docs/PIXIV_DIRECT_CONNECT.md`](./docs/PIXIV_DIRECT_CONNECT.md)。

## 支持平台与快速开始

### 支持平台

| 平台 | 运行要求 / 产物 | 说明 |
| --- | --- | --- |
| **macOS** | Apple Silicon / Intel · `.dmg` / Homebrew Cask | 支持 Compose Hot Reload 与 `launchd` 定时采集 |
| **Windows** | x86_64 · `.exe` | 原生桌面安装包，与 CLI 共用本地库 |
| **Linux** | x86_64 · `.AppImage` / `.deb` / `.rpm` | 支持系统托盘与自定义代理 |
| **Android** | Android 8.0+（Min SDK `26`，Target SDK `37`） | 自适应手机/平板布局、边缘气泡与 Cronet QUIC |
| **CLI / MCP** | JDK 21+（推荐 OpenJDK 21） | `./gradlew :cli:installDist`，无头 JSON 与 Agent 编排 |

### 1. 克隆仓库并初始化上游子模块

```bash
git clone https://github.com/HibernalGlow/Ptilo.git
cd Ptilo
git submodule update --init upstream/pixiv-shaft upstream/pipixiv
```

### 2. 运行桌面端 GUI 与 Android

```bash
# 运行桌面端 GUI
./gradlew :desktopApp:run

# UI 迭代时使用热重载（自动绕过配置缓存与 macOS 守护进程卡 Dock 问题）
./desktopApp/scripts/hot-run.sh

# 打包当前系统原生安装包（.dmg / .exe / .AppImage / .deb / .rpm）
./gradlew :desktopApp:packageDistributionForCurrentOS

# 构建 Android Debug APK
./gradlew :androidApp:assembleDebug
```

> 改了数据类构造函数、接口签名或跨模块依赖后，热重载不会替换已加载的旧类；遇到 `NoSuchMethodError` 时直接停掉重开即可。macOS 若普通启动只出 Dock 图标，加 `--no-daemon` 运行 `./gradlew --no-daemon :desktopApp:run`。

### 3. Homebrew 安装（macOS）

```bash
brew tap HibernalGlow/ptilo
brew install --cask ptilo
```

分架构 DMG、升级/卸载以及发版后更新 Cask 的步骤见 [`homebrew/README.md`](./homebrew/README.md)。

### 4. 使用 Agent-First CLI (`ptilo`)

```bash
./gradlew :cli:installDist
alias ptilo="./cli/build/install/ptilo/bin/ptilo"
```

常用工作流：

```bash
# 1. 登录并管理多账号（支持浏览器 PKCE、--refresh-token 或无头 --no-input）
ptilo auth login
ptilo auth list

# 2. 跑一次完整直连诊断（DNS 污染 / DoH / 握手采样 / CDN / 样例图）
ptilo direct-test --skip-image
ptilo direct-test --illust 12345678 --json

# 3. 搜索插画并输出结构化 JSON（6 档排序、AI / R-18 / 尺寸筛选）
ptilo search illustrations "白面鸮" --sort POPULAR_DESC --ai HIDE_AI --limit 20 --json

# 4. 刷榜、下载原图、导出小说与动图
ptilo feed home --mode day --date 2026-11-01
ptilo download illustration <illust_id> -o ./downloads
ptilo novel export <novel_id> --format md -o ./novels
ptilo ugoira export <illust_id> --format gif -o ./ugoira

# 5. 运行搜索预设本地热度采集（适合定时任务）
ptilo --no-input --json preset collect --mode incremental

# 6. 管理 Zipline 插件与查看 MCP 工具契约
ptilo plugin list
ptilo plugin install ./example.ptplugin
ptilo mcp tools --json
```

<details>
<summary><b>展开查看全部 16 组 CLI 命令与 18 项内置 MCP 工具</b></summary>

| 命令组 | 核心子命令 | 用途 |
| --- | --- | --- |
| `auth` | `status` / `login` / `list` / `switch` / `remove` / `copy-token` | 多账号 PKCE / Refresh Token 登录、切换与凭据导出 |
| `feed` | `home` / `following` / `following-users` / `history` / `new` / `mypixiv` / `spotlight` / `notifications` | 排行榜（含历史日期）、关注动态、特辑、通知与浏览历史 |
| `search` | `illustrations` / `novels` / `users` / `trending` | 插画/小说/画师搜索与实时热门标签 |
| `preset` | `collect` | 搜索预设本地增量采集与历史热度快照刷新 |
| `user` | `info` / `works` / `bookmarks` / `follow` / `unfollow` | 画师主页信息、作品/收藏列表与关注操作 |
| `illustration` | `info` / `related` / `comments` / `comment` | 插画元数据、相关推荐与评论读写 |
| `bookmarks` | `list` / `add` / `remove` | 个人收藏增删查 |
| `download` | `illustration` / `user` / `novel` / `caption` | 原图/批量画师下载、小说与作品说明导出 |
| `novel` | `read` / `export` / `recommended` / `new` / `ranking` / `following` | 小说阅读、TXT/Markdown 导出与小说专属频道 |
| `ugoira` | `export` | 动图帧解包并导出 GIF / ZIP |
| `mute` | `list` / `add` / `remove` | 标签、画师与单作品屏蔽规则管理 |
| `watchlater` | `list` / `add` / `remove` | 本地离线「稍后再看」画廊管理 |
| `settings` | `get` / `set` / `export` / `import` / `diagnostics` / `direct-test` | Shaft JSON 兼容配置往返（自动脱敏）与网络诊断 |
| `direct-test` | *(顶层快捷命令)* | 等同 `ptilo settings direct-test`，一键执行全链路直连测试 |
| `tasks` | `list` / `status` / `cancel` / `retry` | 查看、取消与一键批量重试共享下载队列 |
| `plugin` | `list` / `install` / `enable` / `disable` / `approve` / `uninstall` / `commands` / `run` | 管理 `.ptplugin` 沙箱插件、审批权限与执行插件命令 |
| `mcp` | `tools` | 列出 18 项内置 MCP 工具及插件动态注册工具 |

</details>
AGENTS.md`](./AGENTS.md) 约束：除 `upstream/` 外，所有源码与配置文件严格控制在 **≤ 1000 物理行**，按职责拆分并通过模块 `jvmTest` 与双端编译校验。


## 常见问题

<details>
<summary><b>国内网络怎么直连？连不上怎么排查？</b></summary>
<br>
在设置里开启「直连模式」与 DoH 后，App API 和 OAuth 会优先走 PiPixiv ECH，图床走独立 No-SNI TLS 或切换 5 档镜像站。如果遇到超时或 DNS 污染，直接跑设置页的「直连测试」或在终端执行 <code>ptilo direct-test</code>，它会把 DNS、IPv6、握手延迟、CDN 节点和样例图下载逐项列出来。
</details>

<details>
<summary><b>没有 Pixiv Premium 也能按热度找图吗？</b></summary>
<br>
可以。除了搜索页自带的热度预览与 <code>users入り</code> 快捷门槛，还可以把常搜标签存成搜索预设，用本地热度采集器在后台定期增量拉取和刷新快照（甚至在 GUI 关闭时用 <code>ptilo preset collect</code> 定时跑），本地直接按收藏热度排序。
</details>

<details>
<summary><b>从旧版升级后数据库怎么迁移？</b></summary>
<br>
新版统一使用 <code>~/.ptilo/ptilo_room.db</code>。升级前先关掉旧版 GUI 和 CLI/MCP 定时任务，首次启动新版会自动从旧的 <code>~/.ptilo/ptilo.db</code> 只读导入并校验，不会破坏旧文件。具体注意事项见 <a href="./docs/PTILO_STORAGE_UPGRADE.md">PTILO_STORAGE_UPGRADE.md</a>。
</details>

<details>
<summary><b>第三方 .ptplugin 插件安全吗？会拿到我的账号凭据吗？</b></summary>
<br>
不会。Zipline 插件运行在隔离的 JS 沙箱中，宿主不会向插件暴露 OAuth 令牌、Cookie 或底层数据库直连权限。安装时会校验路径穿越、解压体积上限与 SHA-256；更新如果申请新权限，必须由你手动确认后才会启用。
</details>

## 致谢与协议

- **[nsh07/Tomato](https://github.com/nsh07/Tomato)**：Material 3 Expressive UI 底座与动效组件体系。
- **[CeuiLiSA/Pixiv-Shaft](https://github.com/CeuiLiSA/Pixiv-Shaft)**：QUIC、搜索增强、断点续传、NovelReaderV3 与直连诊断参考。
- **[darriousliu/PiPixiv](https://github.com/darriousliu/PiPixiv)**：ECH / No-SNI TLS 与 `DirectSocketFactory` 传输层上游复用。
- **[Cash App Zipline](https://github.com/cashapp/zipline)**：跨平台 Kotlin/JS 插件沙箱运行时。

本项目遵循 [GNU General Public License v3.0](./LICENSE) 开源协议。

<br>

<div align="center">
  <a href="https://github.com/HibernalGlow/Ptilo">
    <img src="./assets/readme/cta-zh.svg" width="100%" alt="开始使用 Ptilo — Desktop, Android, CLI, MCP & Zipline Plugins">
  </a>
</div>
