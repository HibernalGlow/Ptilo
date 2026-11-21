<p align="right">
  <a href="./README.md">中文</a> · <strong>English</strong>
</p>

<p align="center">
  <img src="./assets/readme/hero-en.svg" width="100%" alt="Ptilo — Material 3 Expressive Pixiv Desktop Client with an Agent-First CLI and Shared MCP Core">
</p>

**Ptilo** is a cross-platform Pixiv desktop client and Agent-First CLI / MCP engine built with Kotlin Multiplatform and Compose Multiplatform. Its Material 3 Expressive UI builds on [Tomato](https://github.com/nsh07/Tomato), its network stack aligns with [Pixiv-Shaft](https://github.com/CeuiLiSA/Pixiv-Shaft), and its Desktop GUI, `ptilo` CLI, and MCP tool boundary share the same clean-room application use cases and `~/.ptilo/ptilo.db` (SQLite WAL) database.

---

## Architecture

<p align="center">
  <img src="./assets/readme/architecture.svg" width="100%" alt="Ptilo shared architecture: Desktop GUI, Agent-First CLI, and MCP Tool Boundary sharing Core Use Cases, Shaft Network Engine, and SQLite WAL storage">
</p>

- **One Shared State**: Accounts, bookmarks, browsing history, and persistent download queues stay synchronized across Desktop GUI, CLI, and MCP. Use `--account <uid>` for per-command account isolation without changing the global active account.
- **Shaft Network Engine**: Supports direct connection (`autoFuckChina`), DoH (`useSecureDns`), isolated No-SNI TLS, 5 image-host mirrors, HTTP/SOCKS5/PxveAPI proxies, and 4D network diagnostics.
- **Agent-First CLI & MCP**: Every CLI command supports structured `--json` envelopes, headless `--no-input` execution, and deterministic exit codes. The `:mcp` module exposes 10 core tool specs ready for AI agent orchestration.

## Quick Start

Requires **JDK 17+** (Gradle manages Kotlin and Compose Multiplatform dependencies automatically).

### 1. Run the Desktop App

```bash
./gradlew :desktopApp:run
```

For UI development, run with automatic hot reload:

```bash
./desktopApp/scripts/hot-run.sh
```

The launcher disables Gradle’s configuration cache for hot reload only, so continuous builds can rebuild the task graph. On macOS, it avoids reusing a Gradle daemon, which can leave the app stuck with only a Dock icon. If regular startup has the same symptom, run `./gradlew --no-daemon :desktopApp:run`.

Use hot reload for UI iteration. After changing a data model constructor, an interface signature, or a cross-module dependency, stop the hot-reload session and relaunch. If a `NoSuchMethodError` appears, dismissing the dialog or returning to the page does not reload the affected classes.

Package a native installer (`.dmg`, `.exe`, `.AppImage`, `.deb`, or `.rpm`):

```bash
./gradlew :desktopApp:packageDistributionForCurrentOS
```

### 2. Use the Agent-First CLI (`ptilo`)

Install the local distribution or invoke directly via Gradle:

```bash
./gradlew :cli:installDist
alias ptilo="./cli/build/install/ptilo/bin/ptilo"
```

Common workflows:

```bash
# 1. Authenticate (interactive browser PKCE, --refresh-token, or headless --no-input flow)
ptilo auth login
ptilo auth list

# 2. Search illustrations as structured JSON (6 sort modes, AI / R-18 / size filters)
ptilo search illustrations "Ptilopsis" --sort POPULAR_DESC --ai HIDE_AI --limit 20 --json

# 3. Browse rankings, trending tags, and artist works
ptilo feed home --mode day
ptilo search trending
ptilo user works <artist_uid>

# 4. Download original artwork or export novels (backed by the shared SQLite task queue)
ptilo download illustration <illust_id> -o ./downloads
ptilo novel export <novel_id> --format md -o ./novels
ptilo tasks list

# 5. Run network diagnostics and inspect registered MCP tool specs
ptilo settings diagnostics
ptilo mcp tools --json
```

<details>
<summary>Full CLI command groups &amp; MCP tool boundary</summary>

| Group | Subcommands | Purpose |
| --- | --- | --- |
| `auth` | `status` / `login` / `list` / `switch` / `remove` | Multi-account OAuth PKCE / Refresh Token management |
| `feed` | `home` / `following` / `history` | Rankings, recommendations, following feed, and local history |
| `search` | `illustrations` / `novels` / `users` / `trending` | Artwork, novel, and artist search plus trending tags |
| `user` | `info` / `works` / `bookmarks` / `follow` / `unfollow` | Artist profiles, works/bookmarks, and follow actions |
| `illustration` | `info` / `related` / `comments` / `comment` | Illustration metadata, related works, and comments |
| `ugoira` | `export` | Ugoira frame sequence extraction and high-quality GIF / ZIP export |
| `mute` | `list` / `add` / `remove` | Muted tags, artists, and works filtering rules |
| `watchlater` | `list` / `add` / `remove` | Local purely offline 'Watch Later' gallery management |
| `bookmarks` | `list` / `add` / `remove` | Manage personal Pixiv bookmarks |
| `download` | `illustration` / `user` / `novel` | Original artwork, batch artist download, and novel export |
| `novel` | `read` / `export` | Read novel text and export to TXT / Markdown |
| `settings` | `get` / `set` / `export` / `import` / `diagnostics` | Shaft JSON round-trip config (auto-sanitized) &amp; diagnostics |
| `tasks` | `list` / `status` / `cancel` / `retry` | Inspect, cancel, and one-click retry download tasks |
| `mcp` | `tools` | List the 18 MCP tool specs in `PtiloMcpToolRegistry` |

</details>

### 3. Homebrew install (macOS)

Install the desktop app through our self-hosted tap (the repo is currently private and has no published Release — read the notes first):

```bash
brew tap HibernalGlow/ptilo
brew install --cask ptilo
```

See [`homebrew/README.md`](./homebrew/README.md) for per-architecture DMGs, upgrade/uninstall commands, and how to update the cask after a release.

## Feature Status & Roadmap

For detailed migration tracking, see [`docs/SHAFT_MIGRATION_PROGRESS.md`](./docs/SHAFT_MIGRATION_PROGRESS.md):

| Area | Status | Current Coverage |
| --- | --- | --- |
| Auth & Multi-Account | ✅ Done | Embedded WebView PKCE interception, external `pixiv://` callback, Refresh Token, per-command `--account` isolation |
| Shaft Network Engine | ✅ Done | Direct connection, DoH, No-SNI TLS, 5 image mirrors, HTTP/SOCKS5 proxy, 4D diagnostics, Aria2 RPC remote integration |
| Discovery & Search | ✅ Done | Rankings/recommended/following/bookmarks/history, historical date travel picker, illustration & artist search, trending tags, AI / R-18 / size filters |
| Details, Artists & Readers | ✅ Done | Detail side drawer, multi-page original viewer, artist dialog, RTL/spread/webtoon manga reader, dual-pane novel reader, marker sync & local TXT import |
| Ugoira & Mute System | ✅ Done | Interactive Canvas Ugoira player & GIF/WebP export; SQLite mute system with blur/tap-to-reveal; 4D reverse image search; Watch Later |
| Downloads & Expressive UI | ✅ Done | Resumable SQLite queue, batch task retry, Tomato floating dock / rail toggle, dynamic themes, ZH / EN / JA i18n, 100% AGENTS.md compliance (≤ 1000 lines) |

## Color Impression: Amidst the Clouds

**Ptilo** takes its name from *Ptilopsis*, and its palette draws from Arknights' 0011/Rhyme outfit *Amidst the Clouds* (抚云间): deep Ink Peak and Cloud Xuan for calm reading contrast, Iris Mist echoing the owl-feather mark in `assets/ptilo_icon.svg`, and restrained Crescent Gold and Rosy Seal accents.

<p align="center">
  <img src="./assets/readme/palette-strip.svg" width="100%" alt="Amidst the Clouds color palette: Ink Peak #1B2332, Cloud Xuan #F5F6FA, Iris Mist #6D77B0, Cloud Slate #99A3C4, Crescent Gold #DEC27A, Rosy Seal #CF7B88">
</p>

## Acknowledgements & License

- Material 3 Expressive UI foundation adapted from [nsh07/Tomato](https://github.com/nsh07/Tomato).
- Network routing, direct-connect engine, and settings compatibility aligned with [CeuiLiSA/Pixiv-Shaft](https://github.com/CeuiLiSA/Pixiv-Shaft).
- Licensed under the [GNU General Public License v3.0](./LICENSE).
