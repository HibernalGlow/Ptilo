<div align="center">

<p align="right">
  <a href="./README.md">简体中文</a> · <strong>English</strong>
</p>

<a href="https://github.com/HibernalGlow/Ptilo">
  <img src="./assets/readme/hero-en.svg" width="100%" alt="Ptilo — Material 3 Expressive Cross-Platform Pixiv Client & Agent-First CLI / MCP">
</a>

<br><br>

<img src="./assets/readme/badges.svg" width="100%" alt="Ptilo Badges: Kotlin 2.4.20, Compose Multiplatform 1.13, Material 3 Expressive, Desktop & Android, GPL-3.0, Room 3 WAL, PiPixiv ECH + Shaft QUIC, Zipline 1.28, 27 Built-in + Ext MCP Tools, v2.0.1">

<br>

**Ptilo** is a cross-platform third-party Pixiv client and automation suite built with Kotlin Multiplatform and Compose Multiplatform, spanning **Desktop (macOS / Windows / Linux)**, **Android**, an **Agent-First CLI (`ptilo`)**, and an **MCP tool boundary**.

Its Material 3 Expressive UI foundation builds on [Tomato](https://github.com/nsh07/Tomato), direct-connect ECH / No-SNI TLS transport compiles straight from [PiPixiv](https://github.com/darriousliu/PiPixiv), and QUIC, search filtering, readers, and resumable downloads align with [Pixiv-Shaft](https://github.com/CeuiLiSA/Pixiv-Shaft). Desktop GUI, CLI, and MCP share one core domain layer and `~/.ptilo/ptilo_room.db` (Room 3 + SQLite WAL).

</div>

> [!NOTE]
> Ptilo is an unofficial third-party client for [Pixiv](https://www.pixiv.net), open-sourced for learning and personal use. All illustrations, manga, and novels remain copyrighted by their respective creators or Pixiv.

## Live UI Across Desktop & Mobile

> Verified renders across light and dark Olive-Tomato Material 3 Expressive themes:

<div align="center">
  <img src="./assets/readme/showcase-hero-en.png" width="100%" alt="Ptilo Desktop Dark Discover shell alongside Mobile Dark Bookmark Mirror and Mobile Light Recommendations">
</div>

<br>

<div align="center">
  <img src="./assets/readme/showcase-expressive-en.png" width="100%" alt="Ptilo Bento Settings grid, Dynamic Theme Engine, Floating Shortcut Hub & Workspace Bubbles, and StackReviewEngine interactive card stack">
</div>

<br>

<div align="center">
  <img src="./assets/readme/showcase-workflows-en.png" width="100%" alt="Ptilo zero-scroll V3 search filter sheet and historical ranking date travel">
</div>

## Capability Matrix & Core Features

<div align="center">
  <img src="./assets/readme/capabilities-en.svg" width="100%" alt="Ptilo 16 Core Capability Modules">
</div>

### 1. Unified Stream, Custom Discovery & Spatial Workspace

- **Unified Illust & Novel Stream**: Illustrations and novels share a single feed via a **media lens** and mixed-shape cards—no jarring mode switch; R-18 lives in a hideable Discover/Recommendations tab.
- **Historical Rankings & Reorderable Discover**: Switch daily / weekly / monthly / original / rookie / manga / R-18 rankings with an interactive **date picker**, reorder Discover shelf modules, and archive recommendation history batches locally.
- **`StackReviewEngine` Card-Stack Mode**: Flip quick-review batches between masonry grid and stacked tactile cards—short pull swaps cards while pulling past `68%` expands the stacked deck.
- **Artist Workspace & Floating Bubbles**: `PtiloArtistWorkspaceHost` preserves the navigation rail on desktop/tablet, trims headers to essentials, moves actions into a floating pill bar, and pairs artist bubbles with novel-progress bubbles via rail slots or a draggable mobile handle.

### 2. Deep Readers, V3 Filters & Extended Ecosystem

- **NovelReaderV3 (CMP)**: Ported from Shaft with embedded illustration markers on the progress bar (hover/tap preview, long-press jump), cloud marker sync, series TOC, auto-detected `GBK/UTF-8` local TXT import, and TXT/Markdown export.
- **Manga, Ugoira & Reverse Lookup**: Supports Japanese RTL paging, two-page spreads, vertical webtoon scrolling, interactive Canvas **Ugoira** playback with GIF / WebP / ZIP export, and SauceNAO / Ascii2D / IQDB / TinEye reverse search.
- **Zero-Scroll V3 Filter Sheet & Client Secondary Filters**: Single-screen filter sheet packs 6 sort orders, `users入り` thresholds, date windows, aspect ratio, resolution buckets, content type, and three-way AI / R-18 toggles—reused for secondary filtering on local preset rankings.
- **Extended, Community & Fanbox**: Includes adapters and UI sheets for Shaft extended APIs, community feeds, and Fanbox creator support.

### 3. Dual-Upstream Direct Connect, MediaAI & Local Vaults

- **Dual-Upstream Transport**: App API & OAuth traffic prefer `upstream/pipixiv` Conscrypt **ECH** (strict cert/hostname verification, zero POST replay); image hosts use isolated **No-SNI TLS** with 5 mirrors; Web and downloads align with `upstream/pixiv-shaft` **Cronet QUIC**.
- **Shared Direct Diagnostics**: In-app Direct Test and `ptilo direct-test` check DNS pollution, IPv6, DoH, 5-second handshake latency, CDN trace, sample image throughput, and live illust API probes.
- **Resumable Queue & Aria2 RPC**: Persistent Room 3 download queue shared across Desktop, CLI, and MCP with concurrency limits, naming templates, batch retry, and remote **Aria2 RPC** pushing to a NAS.
- **Local MediaAI Inference**: Built-in ONNX / NCNN pipeline (`ptilo ai`) supporting local upscaling (Real-ESRGAN / Real-CUGAN / edge sharpening), subject matting (Rembg / ISNet-Anime), and comic bubble OCR diagnostics.
- **Local Popularity Ranker, Vaults & Cloud Sync**: Collect search presets incrementally on schedule (even with GUI closed) for local popularity sorting; includes SQLite tag/artist/work muting ("tap to reveal"), `Keep` library, offline `Watch Later`, and **WebDAV / GitHub** sync.

### 4. Agent-First CLI, 27+ MCP Tools & Zipline Sandbox

- **19 JSON CLI Command Groups**: Script browsing, search, preset collection, downloads, novel/ugoira export, bookmark-tag sync, cloud sync, and MediaAI with `--json` envelopes, `--no-input`, and `--account <uid>` single-command isolation.
- **27 Built-in MCP Tool Specs**: Exposed via `:mcp` covering search, local rankings, bookmark tag governance, Keep/WatchLater, muting, exports, and download jobs—plus dynamic tools contributed by enabled plugins.
- **Zipline Plugin Sandbox (`.ptplugin`)**: Runs Kotlin/JS plugins inside Cash App Zipline `1.28.0` with strict isolation from tokens, proxies, and DB handles; verifies SHA-256 and archive bounds and pauses permission-expanding upgrades for explicit approval.

## Architecture

<div align="center">
  <img src="./assets/readme/architecture.svg" width="100%" alt="Ptilo Four-Surface Clean Architecture">
</div>

- **Four Surfaces, One Core**: Desktop GUI (`:desktopApp`), Android (`:androidApp`), CLI (`:cli`), and MCP (`:mcp`) invoke the same `:core:application` use cases and `:shared` UI layer with zero duplicated business logic.
- **Unified Room 3 Storage**: Desktop GUI, CLI, and MCP share `~/.ptilo/ptilo_room.db` (first launch migrates read-only from legacy `~/.ptilo/ptilo.db` with verification); Android uses its app-private `ptilo_room.db`. See [`docs/PTILO_STORAGE_UPGRADE.md`](./docs/PTILO_STORAGE_UPGRADE.md).
- **Clean Upstream Boundaries**: ECH / TLS / `DirectSocket` compile straight from `upstream/pipixiv` source roots, while QUIC, Extended APIs, and resumable downloads connect through thin adapters to `upstream/pixiv-shaft`.

## Dual-Upstream Network Pipeline

<div align="center">
  <img src="./assets/readme/network-pipeline.svg" width="100%" alt="Ptilo Dual-Upstream Direct-Connect Pipeline">
</div>

See [`docs/PIXIV_DIRECT_CONNECT.md`](./docs/PIXIV_DIRECT_CONNECT.md) for routing priority, Conscrypt artifacts, and live verification commands.

## Platforms & Quick Start

### Supported Platforms

| Platform | Target / Packaging | Notes |
| --- | --- | --- |
| **macOS** | Apple Silicon / Intel · `.dmg` / Homebrew Cask | Compose Hot Reload & `launchd` preset collection |
| **Windows** | x86_64 · `.exe` | Native desktop installer sharing `~/.ptilo/ptilo_room.db` |
| **Linux** | x86_64 · `.AppImage` / `.deb` / `.rpm` | Desktop client with custom proxy & Direct Mode |
| **Android** | Android 8.0+ (Min SDK `26`, Target SDK `37`) | Adaptive phone/tablet layout, edge bubbles & Cronet QUIC |
| **CLI / MCP** | JDK 21+ (OpenJDK 21 recommended) | `./gradlew :cli:installDist`, headless JSON & MCP tools |

### 1. Clone & Initialize Submodules

```bash
git clone https://github.com/HibernalGlow/Ptilo.git
cd Ptilo
git submodule update --init upstream/pixiv-shaft upstream/pipixiv
```

### 2. Run Desktop GUI & Android

```bash
# Run Desktop GUI
./gradlew :desktopApp:run

# Run Desktop GUI with Compose Hot Reload (bypasses macOS Dock stall)
./desktopApp/scripts/hot-run.sh

# Package native desktop installer (.dmg / .exe / .AppImage / .deb / .rpm)
./gradlew :desktopApp:packageDistributionForCurrentOS

# Build Android debug APK
./gradlew :androidApp:assembleDebug
```

> Note: After changing a data-model constructor, interface signature, or cross-module dependency, restart the app instead of hot-reloading stale classes. On macOS, if regular startup stalls on the Dock icon, pass `--no-daemon` to `:desktopApp:run`.

### 3. Homebrew Install (macOS)

```bash
brew tap HibernalGlow/ptilo
brew install --cask ptilo
```

See [`homebrew/README.md`](./homebrew/README.md) for Apple Silicon / Intel DMGs, upgrades, and cask automation.

### 4. Agent-First CLI (`ptilo`) & MCP

```bash
./gradlew :cli:installDist
alias ptilo="./cli/build/install/ptilo/bin/ptilo"
```

Common automation workflows:

```bash
# 1. Authenticate (embedded/browser PKCE, --refresh-token, or headless --no-input)
ptilo auth login
ptilo auth list

# 2. Run full direct-connect diagnostics (DNS / DoH / handshake / CDN / sample image)
ptilo direct-test --skip-image
ptilo direct-test --illust 12345678 --json

# 3. Search with V3 filters and structured JSON envelopes
ptilo search illustrations "Ptilopsis" \
  --type illust_and_ugoira --sort POPULAR_DESC --ai EXCLUDE_AI --limit 20 --json

# 4. Browse historical rankings, download originals, export novels & ugoira
ptilo feed home --mode day --date 2026-11-01
ptilo download illustration <illust_id> -o ./downloads
ptilo novel export <novel_id> --format md -o ./novels
ptilo ugoira export <illust_id> --format gif -o ./ugoira

# 5. Run preset collector, cloud sync & local MediaAI self-check
ptilo --no-input --json preset collect --mode incremental
ptilo sync --policy merge --json
ptilo ai test --json

# 6. Manage Zipline plugins & inspect MCP tool contracts
ptilo plugin list
ptilo plugin install ./example.ptplugin
ptilo mcp tools --json
```

<details>
<summary><b>View all 19 CLI command groups &amp; 27 built-in MCP tools</b></summary>

#### CLI Command Groups

| Group | Subcommands | Purpose |
| --- | --- | --- |
| `auth` | `status` / `login` / `list` / `switch` / `remove` / `copy-token` | Multi-account PKCE / Refresh Token auth & switching |
| `feed` | `home` / `following` / `following-users` / `history` / `new` / `mypixiv` / `spotlight` / `notifications` | Rankings (with date travel), following, spotlight, notifications & history |
| `search` | `illustrations` / `novels` / `users` / `trending` | V3 multi-axis search (`--type`, `--ratio`, `--resolution`, AI/R-18) & trending tags |
| `preset` | `list` / `collect` / `rank` | Incremental local preset collection, snapshots & secondary ranking |
| `user` | `info` / `works` / `bookmarks` / `follow` / `unfollow` | Artist profiles, works/bookmarks & follow actions |
| `illustration` | `info` / `related` / `comments` / `comment` | Illustration metadata, related works & comments |
| `bookmarks` | `list` / `tags` / `tag rename\|delete\|sync-favorites` / `add` / `remove` | Personal bookmarks & batch bookmark-tag governance |
| `download` | `illustration` / `user` / `novel` / `caption` | Original artwork, batch artist download, novel & caption export |
| `novel` | `read` / `export` / `recommended` / `new` / `ranking` / `following` | Novel reader, TXT/Markdown export & novel feeds |
| `ugoira` | `export` / `verify` | Extract Ugoira frames (GIF / WebP / ZIP) & decode verification |
| `mute` | `list` / `add` / `remove` | Manage muted tags, artists & individual works |
| `watchlater` | `list` / `add` / `remove` | Local offline Watch Later gallery |
| `keep` | `list` / `add` / `remove` / `toggle` / `status` | Idempotent local Keep collection vault |
| `sync` | `--policy merge\|local\|remote` / `--test` | Trigger WebDAV / GitHub cloud sync |
| `ai` / `ai-test` | `test` / `download` / `upscale` / `matting` | MediaAI model management, ONNX/NCNN check, upscale & matting |
| `settings` | `get` / `set` / `export` / `import` / `diagnostics` / `direct-test` | Shaft-compatible JSON config round-trip (sanitized) & diagnostics |
| `direct-test` | *(top-level shortcut)* | Alias for `ptilo settings direct-test` |
| `tasks` | `list` / `status` / `cancel` / `retry` | Inspect, cancel & batch-retry shared download jobs |
| `plugin` | `list` / `install` / `enable` / `disable` / `approve` / `uninstall` / `commands` / `run` | Manage `.ptplugin` Zipline plugins, permissions & commands |
| `mcp` | `tools` | List 27 built-in MCP tool specs plus plugin-contributed tools |

#### Built-in MCP Tools (`27` Core Specs + Dynamic `.ptplugin` Tools)

- **Auth & Discovery**: `auth_status` · `search_illustrations` · `preset_rank` · `search_novels` · `get_illustration` · `get_following_users`
- **Bookmarks & Tags**: `add_bookmark` · `remove_bookmark` · `list_bookmark_tags` · `list_bookmarks_by_tag` · `rename_bookmark_tag` · `delete_bookmark_tag`
- **Downloads & Exports**: `download_illustration` · `get_download_task` · `read_novel` · `export_novel` · `export_ugoira`
- **Moderation & Local Vaults**: `list_mutes` · `add_mute` · `remove_mute` · `list_watch_later` · `add_watch_later` · `remove_watch_later` · `list_keeps` · `add_keep` · `remove_keep` · `check_keep`

</details>

## Under the Hood

<div align="center">
  <img src="./assets/readme/tech-stack.svg" width="100%" alt="Ptilo Tech Stack Grid">
</div>

- Exact dependency versions live in [`gradle/libs.versions.toml`](./gradle/libs.versions.toml) (Kotlin `2.4.20`, Compose Multiplatform `1.13.0-beta02`, Room `3.0.3`, OkHttp `5.3.2`, Conscrypt `2.9.0`, Cronet `143.7445.0`, Zipline `1.28.0`).
- Engineering guardrails in [`AGENTS.md`](./AGENTS.md) enforce a hard **≤ 1000 physical lines per file** ceiling outside `upstream/`, alongside module `jvmTest` and cross-platform build checks; see [`docs/MEDIA_AI_ARCHITECTURE.md`](./docs/MEDIA_AI_ARCHITECTURE.md) for local inference details.

## Color Impression: Amidst the Clouds

**Ptilo** takes its name from *Ptilopsis*, drawing its signature palette from Arknights' 0011/Rhyme outfit *Amidst the Clouds* (抚云间): Ink Peak and Cloud Xuan for calm contrast, Iris Mist echoing the owl-feather mark in [`assets/ptilo_icon.svg`](./assets/ptilo_icon.svg), and restrained Crescent Gold and Rosy Seal accents—complemented inside the app by switchable Material Kolor presets.

<div align="center">
  <img src="./assets/readme/palette-strip.svg" width="100%" alt="Amidst the Clouds color palette: Ink Peak #1B2332, Cloud Xuan #F5F6FA, Iris Mist #6D77B0, Cloud Slate #99A3C4, Crescent Gold #DEC27A, Rosy Seal #CF7B88">
</div>

## FAQ

<details>
<summary><b>How does direct connection work, and how do I troubleshoot it?</b></summary>
<br>
Enable Direct Mode and DoH in Settings: App API and OAuth traffic prefer PiPixiv ECH, while images use isolated No-SNI TLS or any of the 5 built-in mirrors. If requests stall, run the in-app Direct Test or <code>ptilo direct-test</code> to inspect DNS pollution, IPv6, handshake latency, CDN trace, and sample image throughput step by step.
</details>

<details>
<summary><b>Can I rank works by popularity without Pixiv Premium?</b></summary>
<br>
Yes. Alongside popularity preview and <code>users入り</code> thresholds, you can save search presets and let Ptilo collect incremental snapshots locally—even while the GUI is closed via <code>ptilo preset collect</code>—then rank and secondary-filter the collected pool locally.
</details>

<details>
<summary><b>How does the database upgrade from older builds work?</b></summary>
<br>
Current builds use <code>~/.ptilo/ptilo_room.db</code>. Stop older GUI, CLI, and MCP processes before upgrading; the first launch imports and verifies data read-only from legacy <code>~/.ptilo/ptilo.db</code> without overwriting it. See <a href="./docs/PTILO_STORAGE_UPGRADE.md">PTILO_STORAGE_UPGRADE.md</a>.
</details>

<details>
<summary><b>Can .ptplugin plugins access my Pixiv credentials or database?</b></summary>
<br>
No. Zipline plugins run inside a sandboxed JS guest runtime and never receive OAuth tokens, cookies, or direct DB handles. Packages are checked for path traversal, archive size limits, and SHA-256, and any upgrade requesting new permissions pauses until you approve it.
</details>

## Acknowledgements & License

- **[nsh07/Tomato](https://github.com/nsh07/Tomato)** — Material 3 Expressive UI foundation and motion components.
- **[CeuiLiSA/Pixiv-Shaft](https://github.com/CeuiLiSA/Pixiv-Shaft)** — QUIC, search filters, extended community APIs, NovelReaderV3, and direct-connect diagnostics.
- **[darriousliu/PiPixiv](https://github.com/darriousliu/PiPixiv)** — ECH / No-SNI TLS and `DirectSocketFactory` transport layer.
- **[Cash App Zipline](https://github.com/cashapp/zipline)** — Multiplatform Kotlin/JS plugin sandbox runtime.

Licensed under the [GNU General Public License v3.0](./LICENSE).

<br>

<div align="center">
  <a href="https://github.com/HibernalGlow/Ptilo">
    <img src="./assets/readme/cta-en.svg" width="100%" alt="Get Started with Ptilo — Desktop, Android, CLI, MCP & Zipline Plugins">
  </a>
</div>
