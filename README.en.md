<div align="center">

<p align="right">
  <a href="./README.md">简体中文</a> · <strong>English</strong>
</p>

<a href="https://github.com/HibernalGlow/Ptilo">
  <img src="./assets/readme/hero-en.svg" width="100%" alt="Ptilo — Material 3 Expressive Cross-Platform Pixiv Client & Agent-First CLI / MCP">
</a>

<br><br>

<img src="./assets/readme/badges.svg" width="100%" alt="Ptilo Badges: Kotlin 2.4.20, Compose Multiplatform 1.13, Material 3 Expressive, Desktop & Android, GPL-3.0, Room 3 WAL, PiPixiv ECH + Shaft QUIC, Zipline 1.28, 18+ MCP Tools, v2.0.1">

<br>

**Ptilo** is a cross-platform third-party Pixiv client built with Kotlin Multiplatform and Compose Multiplatform, spanning **Desktop (macOS / Windows / Linux)**, **Android**, an **Agent-First CLI (`ptilo`)**, and an **MCP tool boundary**.

Its Material 3 Expressive UI builds on [Tomato](https://github.com/nsh07/Tomato), its direct-connect ECH / No-SNI TLS transport compiles directly from [PiPixiv](https://github.com/darriousliu/PiPixiv), and its QUIC, search filters, resumable downloads, and diagnostics align with [Pixiv-Shaft](https://github.com/CeuiLiSA/Pixiv-Shaft). Desktop GUI, CLI, and MCP share the same core use cases and `~/.ptilo/ptilo_room.db` (Room 3 + SQLite WAL).

</div>

> [!NOTE]
> Ptilo is an unofficial third-party client for [Pixiv](https://www.pixiv.net), open-sourced for learning and personal use. All illustrations, manga, and novels remain copyrighted by their respective creators or Pixiv.

<div align="center">
  <img src="./assets/readme/capabilities-en.svg" width="100%" alt="Ptilo 24-Module Capability Matrix">
</div>

## Features

<table>
<tr>
<td width="50%" valign="top">

#### Unified Stream & Discovery
- Illustrations and novels coexist in one stream via a **media lens** and mixed-shape cards—no jarring full-mode switch; R-18 lives as a hideable tab inside Discover/Recommendations.
- Daily / weekly / monthly / original / rookie / manga / R-18 rankings with a **historical date picker** to revisit any day.
- Reorderable Discover shelf modules; Recommendation History archived with batch thumbnails and an auto-load-on-scroll toggle.
- 6 sort orders, date windows, bookmark-count presets (`1000 / 5000 / 10000users入り`), three-way AI filter, and resolution filters in a single-screen non-scrolling layout.

#### Artist Workspace & Floating Bubbles
- `PtiloArtistWorkspaceHost` keeps the navigation rail visible on desktop/tablet, trims the top bar to avatar, nickname, bio/stats, and follow toggle, and moves actions into a floating MD3E bottom pill bar.
- **Workspace Bubble Bar** mixes circular artist bubbles and square novel progress bubbles: up to 3 embedded in the rail on desktop/tablet (overflow floats beside it), and a draggable edge handle on mobile.
- Waterfall cards distinguish 4 artist states (followed, has bookmarked works, neutral, blocked) and highlight tags; bookmarking triggers an in-place conjoined pill animation to jump straight to the artist page.

#### Novel, Manga & Ugoira Readers
- **NovelReaderV3 (CMP)**: ported from Shaft with embedded illustration markers along the progress bar (hover/tap to preview, long-press to jump), cloud marker sync, series TOC, local TXT import with GBK/UTF-8 detection, and TXT/Markdown export.
- **Manga Reader**: RTL Japanese paging, two-page spread, vertical webtoon scroll, pinch/double-tap zoom, chapter drawer, and quick bookmarks.
- **Ugoira & Reverse Search**: interactive Canvas frame player with GIF / WebP / ZIP export; built-in SauceNAO, Ascii2D, IQDB, and TinEye reverse search.

#### Search Presets & Local Popularity Ranker
- Sort by popularity without Pixiv Premium by turning search queries into local presets with incremental collection and historical snapshot refreshes.
- Runs even when the GUI is closed: enable background collection in the preset settings and schedule `ptilo --no-input --json preset collect` (e.g., via macOS `launchd`) using the shared DB lease.

</td>
<td width="50%" valign="top">

#### Dual-Upstream Direct Connect & Diagnostics
- **App API & OAuth** prefer `upstream/pipixiv` ECH (Conscrypt) in direct mode, strictly verifying server certificates and hostnames without replaying OAuth POSTs.
- **Image traffic** runs on an isolated No-SNI TLS path with 5 image-host mirrors (`pixiv.cat`, `pixiv.re`, `pixiv.nl`, or a custom host).
- **Web & Downloads** align with `upstream/pixiv-shaft` QUIC (Cronet) and resumable downloads, while explicit HTTP / SOCKS5 and PxveAPI proxies always take priority.
- Built-in **Shaft Direct-Test** (shared by GUI and `ptilo direct-test`): checks DNS pollution, IPv6, DoH, 5-second handshake sampling, CDN trace, sample image throughput, and live illust API probes.

#### Resumable Downloads, Mute & Local Library
- Persistent Room 3 download queue shared by Desktop GUI, CLI, and MCP with resume support, concurrency control, naming templates, one-click batch retry, and **Aria2 RPC** forwarding to a NAS.
- **Mute System**: SQLite-backed tag, artist, and work muting with blurred card overlays ("tap to reveal") and a dedicated settings manager.
- **Watch Later**: purely local offline gallery that never reports back to Pixiv.

#### Agent-First CLI & MCP Tool Boundary
- All 16 CLI command groups support structured `--json` envelopes, headless `--no-input` execution, and deterministic exit codes.
- Multi-account auth via embedded WebView PKCE, external `pixiv://` callback, or Refresh Token; pass `--account <uid>` for per-command isolation without changing the global active account.
- `:mcp` exposes **18 built-in tool specs** plus dynamic tools contributed by enabled Zipline plugins for direct AI agent orchestration.

#### Zipline Plugin Sandbox (`.ptplugin`)
- Runs Kotlin/JS guest plugins on Cash App Zipline `1.28.0` while keeping auth credentials, network proxies, and raw DB access strictly inside the host.
- Protects against path traversal and oversized archives, verifies SHA-256, and pauses upgrades that request new permissions until approved in GUI or via `ptilo plugin approve`.
- Supports query transformers, search providers, result filters, custom sorters, work actions, CLI commands, and MCP tools.

</td>
</tr>
</table>

## Architecture

<div align="center">
  <img src="./assets/readme/architecture.svg" width="100%" alt="Ptilo Four-Surface Clean Architecture">
</div>

- **Four Surfaces, One Core**: Desktop GUI (`:desktopApp`), Android (`:androidApp`), CLI (`:cli`), and MCP (`:mcp`) all invoke the same `:core:application` use cases and `:shared` layer.
- **Unified Room 3 Storage**: Desktop GUI, CLI, and MCP share `~/.ptilo/ptilo_room.db` (first launch migrates read-only from legacy `~/.ptilo/ptilo.db` with verification); Android stores its own `ptilo_room.db` in app-private storage. See [`docs/PTILO_STORAGE_UPGRADE.md`](./docs/PTILO_STORAGE_UPGRADE.md).
- **Clean Upstream Boundaries**: ECH / TLS / `DirectSocket` compile directly from `upstream/pipixiv` source roots, while QUIC, search enhancements, and resumable downloads connect through thin adapters to `upstream/pixiv-shaft`.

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
| **Windows** | x86_64 · `.exe` | Native desktop installer sharing local DB with CLI |
| **Linux** | x86_64 · `.AppImage` / `.deb` / `.rpm` | Desktop client with custom proxy & direct connect |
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

# Run Desktop GUI with Compose Hot Reload
./desktopApp/scripts/hot-run.sh

# Package native desktop installer (.dmg / .exe / .AppImage / .deb / .rpm)
./gradlew :desktopApp:packageDistributionForCurrentOS

# Build Android debug APK
./gradlew :androidApp:assembleDebug
```

> Use hot reload for UI iteration. After changing a data-model constructor, interface signature, or cross-module dependency, stop and relaunch so updated classes load cleanly. On macOS, if regular startup stalls on the Dock icon, run `./gradlew --no-daemon :desktopApp:run`.

### 3. Homebrew Install (macOS)

```bash
brew tap HibernalGlow/ptilo
brew install --cask ptilo
```

See [`homebrew/README.md`](./homebrew/README.md) for per-architecture DMGs, upgrade/uninstall commands, and release cask updates.

### 4. Agent-First CLI (`ptilo`)

```bash
./gradlew :cli:installDist
alias ptilo="./cli/build/install/ptilo/bin/ptilo"
```

Common workflows:

```bash
# 1. Authenticate (browser PKCE, --refresh-token, or headless --no-input)
ptilo auth login
ptilo auth list

# 2. Run full direct-connect diagnostics (DNS / DoH / handshake / CDN / sample image)
ptilo direct-test --skip-image
ptilo direct-test --illust 12345678 --json

# 3. Search illustrations as structured JSON
ptilo search illustrations "Ptilopsis" --sort POPULAR_DESC --ai HIDE_AI --limit 20 --json

# 4. Browse historical rankings, download originals, export novels & ugoira
ptilo feed home --mode day --date 2026-11-01
ptilo download illustration <illust_id> -o ./downloads
ptilo novel export <novel_id> --format md -o ./novels
ptilo ugoira export <illust_id> --format gif -o ./ugoira

# 5. Run local popularity preset collection (ideal for scheduled jobs)
ptilo --no-input --json preset collect --mode incremental

# 6. Manage Zipline plugins & inspect MCP tool specs
ptilo plugin list
ptilo plugin install ./example.ptplugin
ptilo mcp tools --json
```

<details>
<summary><b>All 16 CLI command groups &amp; 18+ MCP tools</b></summary>

| Group | Subcommands | Purpose |
| --- | --- | --- |
| `auth` | `status` / `login` / `list` / `switch` / `remove` / `copy-token` | Multi-account PKCE / Refresh Token login & switching |
| `feed` | `home` / `following` / `following-users` / `history` / `new` / `mypixiv` / `spotlight` / `notifications` | Rankings (with date travel), following, spotlight, notifications & history |
| `search` | `illustrations` / `novels` / `users` / `trending` | Artwork, novel, and artist search plus live trending tags |
| `preset` | `collect` | Incremental local preset collection & snapshot refreshes |
| `user` | `info` / `works` / `bookmarks` / `follow` / `unfollow` | Artist profiles, works/bookmarks & follow actions |
| `illustration` | `info` / `related` / `comments` / `comment` | Illustration metadata, related works & comments |
| `bookmarks` | `list` / `add` / `remove` | Manage personal Pixiv bookmarks |
| `download` | `illustration` / `user` / `novel` / `caption` | Original artwork, batch artist download, novel & caption export |
| `novel` | `read` / `export` / `recommended` / `new` / `ranking` / `following` | Novel reader, TXT/Markdown export & novel feeds |
| `ugoira` | `export` | Extract Ugoira frames and export GIF / ZIP |
| `mute` | `list` / `add` / `remove` | Manage muted tags, artists, and individual works |
| `watchlater` | `list` / `add` / `remove` | Local offline Watch Later gallery |
| `settings` | `get` / `set` / `export` / `import` / `diagnostics` / `direct-test` | Shaft-compatible JSON config round-trip (sanitized) & diagnostics |
| `direct-test` | *(top-level shortcut)* | Alias for `ptilo settings direct-test` |
| `tasks` | `list` / `status` / `cancel` / `retry` | Inspect, cancel, and batch-retry shared download jobs |
| `plugin` | `list` / `install` / `enable` / `disable` / `approve` / `uninstall` / `commands` / `run` | Manage `.ptplugin` Zipline plugins, permissions & commands |
| `mcp` | `tools` | List 18 built-in MCP tool specs plus plugin-contributed tools |

</details>

## Under the Hood

<div align="center">
  <img src="./assets/readme/tech-stack.svg" width="100%" alt="Ptilo Tech Stack Grid">
</div>

- Exact dependency versions live in [`gradle/libs.versions.toml`](./gradle/libs.versions.toml) (Kotlin `2.4.20`, Compose Multiplatform `1.13.0-beta02`, Room `3.0.3`, OkHttp `5.3.2`, Conscrypt `2.9.0`, Cronet `143.7445.0`, Zipline `1.28.0`).
- Engineering guardrails in [`AGENTS.md`](./AGENTS.md) enforce a hard **≤ 1000 physical lines per file** ceiling outside `upstream/`, alongside module `jvmTest` and cross-platform build checks.

## Color Impression: Amidst the Clouds

**Ptilo** takes its name from *Ptilopsis*, drawing its palette from Arknights' 0011/Rhyme outfit *Amidst the Clouds* (抚云间): Ink Peak and Cloud Xuan for calm reading contrast, Iris Mist echoing the owl-feather mark in `assets/ptilo_icon.svg`, and restrained Crescent Gold and Rosy Seal accents.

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
Yes. Alongside popularity preview and <code>users入り</code> thresholds, you can save search presets and let Ptilo collect incremental snapshots locally—even while the GUI is closed via <code>ptilo preset collect</code>—then rank the collected pool by bookmark count locally.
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
- **[CeuiLiSA/Pixiv-Shaft](https://github.com/CeuiLiSA/Pixiv-Shaft)** — QUIC, search filters, resumable downloads, NovelReaderV3, and direct-connect diagnostics.
- **[darriousliu/PiPixiv](https://github.com/darriousliu/PiPixiv)** — ECH / No-SNI TLS and `DirectSocketFactory` transport layer.
- **[Cash App Zipline](https://github.com/cashapp/zipline)** — Multiplatform Kotlin/JS plugin sandbox runtime.

Licensed under the [GNU General Public License v3.0](./LICENSE).

<br>

<div align="center">
  <a href="https://github.com/HibernalGlow/Ptilo">
    <img src="./assets/readme/cta-en.svg" width="100%" alt="Get Started with Ptilo — Desktop, Android, CLI, MCP & Zipline Plugins">
  </a>
</div>
