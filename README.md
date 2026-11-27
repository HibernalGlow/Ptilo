<div align="center">

<p align="right">
  <strong>简体中文</strong> · <a href="./README.en.md">English</a>
</p>

<a href="https://github.com/HibernalGlow/Ptilo">
  <img src="./assets/readme/hero-zh.svg" width="100%" alt="Ptilo — Material 3 Expressive 跨平台 Pixiv 客户端与 Agent-First CLI / MCP 引擎">
</a>

<br><br>

<img src="./assets/readme/badges.svg" width="100%" alt="Ptilo 项目徽章：Kotlin 2.4.20、Compose Multiplatform 1.13、Material 3 Expressive、Desktop & Android、GPL-3.0、Room 3 WAL、PiPixiv ECH + Shaft QUIC、Zipline 1.28、27 Built-in + Ext MCP Tools、v2.0.1">

<br>

**Ptilo** 是一个以 Kotlin Multiplatform 与 Compose Multiplatform 构建的第三方全场景 Pixiv 客户端与自动化工具链，覆盖 **Desktop（macOS / Windows / Linux）**、**Android**、**Agent-First CLI (`ptilo`)** 与 **MCP 工具边界**。

UI 底座复用 [Tomato](https://github.com/nsh07/Tomato) 的 Material 3 Expressive 组件体系，直连传输直接编译复用 [PiPixiv](https://github.com/darriousliu/PiPixiv) 的 ECH / No-SNI TLS 实现，搜索过滤、QUIC、阅读器与断点续传对齐 [Pixiv-Shaft](https://github.com/CeuiLiSA/Pixiv-Shaft)。桌面端、命令行与 MCP 共用同一套核心用例与 `~/.ptilo/ptilo_room.db`（Room 3 + SQLite WAL）本地数据库。

</div>

> [!NOTE]
> 本项目为非官方第三方 [Pixiv](https://www.pixiv.net) 客户端，仅用于学习与个人日常浏览。所有插画、漫画与小说作品的版权均归原作者或 Pixiv 所有。

## 实机画面一览

> 来自实际桌面端与移动端渲染测试（浅色与深色模式 · Olive-Tomato 动态 Material 3 Expressive 主题）：

<div align="center">
  <img src="./assets/readme/showcase-hero-zh.png" width="100%" alt="Ptilo 桌面端深色发现页、Android 深色收藏镜像与浅色推荐瀑布流实机截图">
</div>

<br>

<div align="center">
  <img src="./assets/readme/showcase-expressive-zh.png" width="100%" alt="Ptilo Bento 分组设置、动态配色引擎、悬浮工作区气泡与 StackReviewEngine 交互卡片栈截图">
</div>

<br>

<div align="center">
  <img src="./assets/readme/showcase-workflows-zh.png" width="100%" alt="Ptilo V3 单屏全维搜索筛选与历史榜单任意日期回溯截图">
</div>

## 能力矩阵与核心特性

<div align="center">
  <img src="./assets/readme/capabilities-zh.svg" width="100%" alt="Ptilo 16 项核心能力矩阵">
</div>

### 1. 统一信息流、发现定制与空间交互

- **插画 / 小说统一流**：通过**媒体透镜**与混排卡片在同一信息流中协同浏览，免去频繁切换整套页面；R-18 作为可隐藏页签收拢在发现与推荐入口内。
- **发现定制与历史榜单回溯**：支持今日 / 周 / 月 / 原创 / 新人 / 漫画 / R-18 榜单与**历史日期选择器**；发现页支持模块重排，推荐历史按批次自动归档进本地收藏库。
- **`StackReviewEngine` 卡片栈回顾**：支持瀑布流与堆叠卡片栈两种快速回顾布局——向下短拖切换下一张、深拉超过 68% 直接展开队列多卡。
- **画师工作区与悬浮气泡**：`PtiloArtistWorkspaceHost` 在桌面/平板端保留侧栏导航并收敛顶栏，常用动作聚合到底部悬浮胶囊栏；**工作区气泡栏**把画师气泡与小说进度气泡收进侧栏或移动端可拖拽边缘把手。

### 2. 深阅读器、V3 搜索筛选与扩展生态

- **NovelReaderV3 (CMP)**：完整移植自 Shaft 的长篇阅读引擎，滚动条直标插图锚点（悬停/轻点预览、长按定位），支持云端书签同步、系列目录、自动识别编码（GBK / UTF-8）导入本地 TXT 以及 Markdown/TXT 导出。
- **漫画、动图与以图搜图**：支持日漫右起（RTL）、双页跨页、条漫连续滚动与单页缩放；内置 Canvas 逐帧 **Ugoira** 播放器（导出 GIF / WebP / 原始帧 ZIP）及 SauceNAO / Ascii2D / IQDB / TinEye 四引擎以图搜图。
- **零滚动 V3 筛选与客户端二次过滤**：单屏容纳 6 档排序、`users入り` 收藏门槛、时间窗口、画幅比、分辨率、作品类别、AI 与 R-18 三态开关；本地热度榜同步接入同一套客户端二次过滤。
- **Extended / Community / Fanbox 接入**：完整对齐 Shaft 扩展接口、社区动态与 Fanbox 数据适配。

### 3. 双上游直连、MediaAI 与本地数据引擎

- **双上游直连引擎**：App API 与 OAuth 走 `upstream/pipixiv` Conscrypt **ECH**（严格校验服务端证书与主机名，不做 POST 重放）；图床流量走独立 **No-SNI TLS** 路径与 5 档镜像；Web 与下载对齐 `upstream/pixiv-shaft` **Cronet QUIC** 与断点续传。
- **完整直连诊断**：GUI 设置与 `ptilo direct-test` 共用全链路诊断，逐项核验 DNS 污染、IPv6、DoH、5 秒握手采样、CDN 节点与样例图吞吐。
- **断点续传与 Aria2 RPC**：四端共享 Room 3 持久化下载队列，支持并发控制、命名模板、批量重试与远程 NAS Aria2 推送。
- **MediaAI 本地推理与画质增强**：集成本地 ONNX / NCNN 管线（`ptilo ai`），支持图片超分辨率增强（Real-ESRGAN / Real-CUGAN / 保边增强）、智能发丝级抠图（Rembg / ISNet-Anime）与漫画气泡检测 OCR。
- **免会员热度采集与离线库**：可将搜索标签存为预设，按全量/增量定时抓取并刷新本地热度榜；内置标签/画师/单作品 SQLite 屏蔽（毛玻璃点击揭晓）、`Keep` 留存、纯本地 `Watch Later` 与 WebDAV / GitHub 跨端云同步。

### 4. Agent-First CLI、27+ MCP 工具与 `.ptplugin` 插件沙箱

- **19 组 JSON CLI**：覆盖浏览、搜索、榜单采集、下载、小说/动图导出、书签标签批量同步、云同步与 MediaAI，全部支持 `--json` 结构化 Envelope、`--no-input` 无头模式以及 `--account <uid>` 单次账号隔离。
- **27 项内置 MCP 工具**：通过 `:mcp` 暴露标准化契约（覆盖搜索、本地排行、收藏标签治理、Keep/WatchLater、屏蔽、小说/动图导出与下载队列），并自动聚合启用插件贡献的动态工具。
- **Zipline 安全沙箱**：基于 Cash App Zipline `1.28.0` 运行 Kotlin/JS 插件，隔离登录凭据、网络代理与底层数据库；安装校验路径穿越、包体积与 SHA-256，权限升级须用户显式审批。

## 核心架构

<div align="center">
  <img src="./assets/readme/architecture.svg" width="100%" alt="Ptilo 四端共享清洁架构图">
</div>

- **四端共享核心**：Desktop GUI（`:desktopApp`）、Android App（`:androidApp`）、CLI（`:cli`）与 MCP 边界（`:mcp`）共同调用 `:core:application` 与 `:shared`，拒绝在端侧重复造轮子。
- **统一 Room 3 本地库**：桌面 GUI、CLI 与 MCP 共用 `~/.ptilo/ptilo_room.db`（首次启动会只读迁移旧 `~/.ptilo/ptilo.db` 并校验完整性）；Android 使用应用私有 `ptilo_room.db`。详见 [`docs/PTILO_STORAGE_UPGRADE.md`](./docs/PTILO_STORAGE_UPGRADE.md)。
- **干净的上游边界**：ECH / TLS / `DirectSocket` 直接编译自 `upstream/pipixiv` 源码根目录，QUIC / Extended / 断点续传通过薄适配层对接 `upstream/pixiv-shaft`，不修改上游源码包名。

## 双上游直连网络管道

<div align="center">
  <img src="./assets/readme/network-pipeline.svg" width="100%" alt="Ptilo 双上游直连网络管道图">
</div>

路由优先级、Conscrypt 运行时与实测细则见 [`docs/PIXIV_DIRECT_CONNECT.md`](./docs/PIXIV_DIRECT_CONNECT.md)。

## 支持平台与快速开始

### 支持平台

| 平台 | 运行要求 / 产物 | 说明 |
| --- | --- | --- |
| **macOS** | Apple Silicon / Intel · `.dmg` / Homebrew Cask | 支持 Compose Hot Reload 与 `launchd` 定时预设采集 |
| **Windows** | x86_64 · `.exe` | 原生桌面端安装包，与 CLI 共用 `~/.ptilo/ptilo_room.db` |
| **Linux** | x86_64 · `.AppImage` / `.deb` / `.rpm` | 支持自定义代理、Direct Mode 与本地 CLI 联动 |
| **Android** | Android 8.0+（Min SDK `26`，Target SDK `37`） | 自适应手机 / 平板排版、边缘气泡与 Cronet QUIC |
| **CLI / MCP** | JDK 21+（推荐 OpenJDK 21） | `./gradlew :cli:installDist`，无头 JSON 与 Agent 编排 |

### 1. 克隆仓库与初始化子模块

```bash
git clone https://github.com/HibernalGlow/Ptilo.git
cd Ptilo
git submodule update --init upstream/pixiv-shaft upstream/pipixiv
```

### 2. 运行桌面端 GUI 与 Android

```bash
# 启动桌面端 GUI
./gradlew :desktopApp:run

# UI 热重载启动（自动绕过配置缓存并避免 macOS Dock 卡死）
./desktopApp/scripts/hot-run.sh

# 打包当前系统原生安装包（.dmg / .exe / .AppImage / .deb / .rpm）
./gradlew :desktopApp:packageDistributionForCurrentOS

# 构建 Android Debug APK
./gradlew :androidApp:assembleDebug
```

> 提示：修改数据类构造函数、接口签名或跨模块依赖后，热重载不会替换已加载的旧类；遇到 `NoSuchMethodError` 时直接重启应用即可。macOS 若普通启动停留在 Dock，使用 `./gradlew --no-daemon :desktopApp:run`。

### 3. macOS Homebrew 安装

```bash
brew tap HibernalGlow/ptilo
brew install --cask ptilo
```

分架构 DMG（Apple Silicon / Intel）及 Cask 维护说明见 [`homebrew/README.md`](./homebrew/README.md)。

### 4. Agent-First CLI (`ptilo`) 与 MCP

```bash
./gradlew :cli:installDist
alias ptilo="./cli/build/install/ptilo/bin/ptilo"
```

常用自动化命令：

```bash
# 1. 多账号管理（内置 WebView / 浏览器 PKCE / --refresh-token / 无头 --no-input）
ptilo auth login
ptilo auth list

# 2. 全链路直连自检（DNS 污染 / DoH / 握手采样 / CDN / 样例图）
ptilo direct-test --skip-image
ptilo direct-test --illust 12345678 --json

# 3. V3 全维搜索并输出结构化 JSON Envelope
ptilo search illustrations "白面鸮" \
  --type illust_and_ugoira --sort POPULAR_DESC --ai EXCLUDE_AI --limit 20 --json

# 4. 刷历史榜单、下载原图、导出小说与动图
ptilo feed home --mode day --date 2026-11-01
ptilo download illustration <illust_id> -o ./downloads
ptilo novel export <novel_id> --format md -o ./novels
ptilo ugoira export <illust_id> --format gif -o ./ugoira

# 5. 搜索预设本地增量采集、云同步与 MediaAI 增强
ptilo --no-input --json preset collect --mode incremental
ptilo sync --policy merge --json
ptilo ai test --json

# 6. Zipline 插件管理与 MCP 工具契约检查
ptilo plugin list
ptilo plugin install ./example.ptplugin
ptilo mcp tools --json
```

<details>
<summary><b>展开查看全部 19 组 CLI 命令与 27 项内置 MCP 工具契约</b></summary>

#### CLI 命令组

| 命令组 | 核心子命令 | 用途 |
| --- | --- | --- |
| `auth` | `status` / `login` / `list` / `switch` / `remove` / `copy-token` | 多账号 PKCE / Refresh Token 登录、切换与凭据导出 |
| `feed` | `home` / `following` / `following-users` / `history` / `new` / `mypixiv` / `spotlight` / `notifications` | 排行榜（含历史日期）、关注动态、特辑、通知与浏览历史 |
| `search` | `illustrations` / `novels` / `users` / `trending` | V3 全维搜索（类别/画幅/清晰度/日期/AI/R-18）与实时热搜标签 |
| `preset` | `list` / `collect` / `rank` | 搜索预设本地增量采集、历史快照刷新与二次筛选排行 |
| `user` | `info` / `works` / `bookmarks` / `follow` / `unfollow` | 画师信息、作品/收藏列表与关注控制 |
| `illustration` | `info` / `related` / `comments` / `comment` | 插画元数据、相关推荐与评论读写 |
| `bookmarks` | `list` / `tags` / `tag rename\|delete\|sync-favorites` / `add` / `remove` | 个人收藏管理及收藏标签批量治理同步 |
| `download` | `illustration` / `user` / `novel` / `caption` | 原图/批量画师下载、小说与作品说明导出 |
| `novel` | `read` / `export` / `recommended` / `new` / `ranking` / `following` | 小说阅读、TXT/Markdown 导出与小说专属频道 |
| `ugoira` | `export` / `verify` | 动图帧解包导出（GIF / WebP / ZIP）及真实帧抽样解码校验 |
| `mute` | `list` / `add` / `remove` | 标签、画师与单作品 SQLite 屏蔽规则管理 |
| `watchlater` | `list` / `add` / `remove` | 本地离线「稍后再看」画廊管理 |
| `keep` | `list` / `add` / `remove` / `toggle` / `status` | 幂等本地「留存 Keep」资产库 |
| `sync` | `--policy merge\|local\|remote` / `--test` | 一键执行 WebDAV / GitHub 跨端云同步 |
| `ai` / `ai-test` | `test` / `download` / `upscale` / `matting` | MediaAI 模型部署、ONNX/NCNN 环境自检、超分增强与发丝抠图 |
| `settings` | `get` / `set` / `export` / `import` / `diagnostics` / `direct-test` | Shaft 兼容配置往返（自动脱敏）与网络诊断 |
| `direct-test` | *(顶层快捷命令)* | 等同 `ptilo settings direct-test`，执行全链路直连测试 |
| `tasks` | `list` / `status` / `cancel` / `retry` | 查看、取消与批量重试共享持久化下载队列 |
| `plugin` | `list` / `install` / `enable` / `disable` / `approve` / `uninstall` / `commands` / `run` | 管理 `.ptplugin` 沙箱插件、审批新权限与调用插件命令 |
| `mcp` | `tools` | 列出 27 项内置 MCP 工具与插件动态贡献工具 |

#### 内置 MCP 工具（`27` 项 Core + 动态 `.ptplugin` 扩展）

- **认证与浏览**：`auth_status` · `search_illustrations` · `preset_rank` · `search_novels` · `get_illustration` · `get_following_users`
- **收藏与标签治理**：`add_bookmark` · `remove_bookmark` · `list_bookmark_tags` · `list_bookmarks_by_tag` · `rename_bookmark_tag` · `delete_bookmark_tag`
- **下载、阅读与媒体导出**：`download_illustration` · `get_download_task` · `read_novel` · `export_novel` · `export_ugoira`
- **屏蔽与本地库**：`list_mutes` · `add_mute` · `remove_mute` · `list_watch_later` · `add_watch_later` · `remove_watch_later` · `list_keeps` · `add_keep` · `remove_keep` · `check_keep`

</details>

## 技术栈与工程规范

<div align="center">
  <img src="./assets/readme/tech-stack.svg" width="100%" alt="Ptilo 核心技术栈卡片矩阵">
</div>

- 依赖版本与插件声明统一维护在 [`gradle/libs.versions.toml`](./gradle/libs.versions.toml)（Kotlin `2.4.20`、Compose Multiplatform `1.13.0-beta02`、Room `3.0.3`、OkHttp `5.3.2`、Conscrypt `2.9.0`、Cronet `143.7445.0`、Zipline `1.28.0`）。
- 遵循 [`AGENTS.md`](./AGENTS.md) 工程红线：除 `upstream/` 外，所有源码与配置文件严格控制在 **≤ 1000 物理行**，按职责拆分并通过模块 `jvmTest` 与双端编译门禁；MediaAI 架构说明见 [`docs/MEDIA_AI_ARCHITECTURE.md`](./docs/MEDIA_AI_ARCHITECTURE.md)。

## 色彩印象：抚云间

**Ptilo** 得名于白面鸮（*Ptilopsis*），主视觉与品牌色板取材自明日方舟 0011 韵系列时装 **「抚云间 / Amidst the Clouds」**：以**墨嶂青**与**云宣白**承托护眼对比，**鸢尾岚**呼应 [`assets/ptilo_icon.svg`](./assets/ptilo_icon.svg) 的羽翼徽记，辅以克制的**弦月金**与**霞落绯**落款点缀，并在客户端内可随 Material Kolor 动态切换多套表达力预设。

<div align="center">
  <img src="./assets/readme/palette-strip.svg" width="100%" alt="抚云间视觉色板：墨嶂青 #1B2332、云宣白 #F5F6FA、鸢尾岚 #6D77B0、烟云灰 #99A3C4、弦月金 #DEC27A、霞落绯 #CF7B88">
</div>

## 常见问题

<details>
<summary><b>国内网络怎么直连？连不上怎么排查？</b></summary>
<br>
在设置中开启「直连模式」与 DoH 后，App API 与 OAuth 优先走 PiPixiv ECH，图床走独立 No-SNI TLS 或切换 5 档镜像站。若遇超时或 DNS 污染，在设置页点击「直连测试」或在终端执行 <code>ptilo direct-test</code>，即可逐项输出 DNS、IPv6、握手延迟、CDN 节点与样例图测速结果。
</details>

<details>
<summary><b>没有 Pixiv Premium 也能按热度找图吗？</b></summary>
<br>
可以。除搜索页自带的热度预览与 <code>users入り</code> 收藏门槛外，还可将常搜标签存为搜索预设，由本地热度采集器增量拉取并刷新快照（关闭 GUI 后也可用 <code>ptilo preset collect</code> 定时运行），直接在本地按真实收藏数与二级筛选排序。
</details>

<details>
<summary><b>从旧版升级后数据库如何迁移？</b></summary>
<br>
当前统一使用 <code>~/.ptilo/ptilo_room.db</code>。升级前请先退出旧版 GUI 及 CLI/MCP 进程，首次启动新版会自动从旧 <code>~/.ptilo/ptilo.db</code> 只读导入并校验完整性，不覆盖原始旧文件。细则见 <a href="./docs/PTILO_STORAGE_UPGRADE.md">PTILO_STORAGE_UPGRADE.md</a>。
</details>

<details>
<summary><b>第三方 .ptplugin 插件安全吗？会拿到我的账号凭据吗？</b></summary>
<br>
不会。Zipline 插件运行在严格隔离的 JS 沙箱中，宿主从不向插件暴露 OAuth Token、Cookie 或底层数据库句柄。安装阶段校验路径穿越、解压体积上限与 SHA-256；插件更新若申请新权限会挂起，直到你手动批准。
</details>

## 致谢与协议

- **[nsh07/Tomato](https://github.com/nsh07/Tomato)**：Material 3 Expressive UI 底座与动效组件体系。
- **[CeuiLiSA/Pixiv-Shaft](https://github.com/CeuiLiSA/Pixiv-Shaft)**：QUIC、搜索增强、扩展社区、NovelReaderV3 与直连诊断参考。
- **[darriousliu/PiPixiv](https://github.com/darriousliu/PiPixiv)**：ECH / No-SNI TLS 与 `DirectSocketFactory` 传输层上游复用。
- **[Cash App Zipline](https://github.com/cashapp/zipline)**：跨平台 Kotlin/JS 插件沙箱运行时。

本项目遵循 [GNU General Public License v3.0](./LICENSE) 开源协议。

<br>

<div align="center">
  <a href="https://github.com/HibernalGlow/Ptilo">
    <img src="./assets/readme/cta-zh.svg" width="100%" alt="开始使用 Ptilo — Desktop, Android, CLI, MCP & Zipline Plugins">
  </a>
</div>
