# External UI & Architecture References (`ref/`)

1. **Rhythm** (`https://github.com/cromaguy/Rhythm`)
   - Referenced for separating **Theme** (live preview, theme presets, dynamic palette intensity & contrast) from **Appearance & Layout** (frame/card customization, dock/topbar, navigation), plus global **Settings Search** and **Section Quick-Jump** pill dropdown.
2. **NeriPlayer** (`https://github.com/cwuom/NeriPlayer`, GPL-3.0)
   - Referenced for **WebDAV** + **GitHub Repository** metadata sync, ETag/fingerprint conflict protection, 3-way merge, separated credential storage, and debounced + periodic background sync scheduling.

Run in local terminal (with GitHub access/proxy) if you also want full local read-only clones in `ref/`:
```bash
git clone --depth 1 https://github.com/cromaguy/Rhythm.git ref/Rhythm
git clone --depth 1 https://github.com/cwuom/NeriPlayer.git ref/NeriPlayer
```

3. **Flare** (`https://github.com/flaresocialapp/Flare`)
   - Referenced for CMP social timelines, multi-image grid/carousel media, and per-page presentation overrides.
   - Reviewed at `d1246f4`; Ptilo uses its own Compose components and settings schema.
   - Local path: `ref/Flare` (`git clone --depth 1 https://github.com/flaresocialapp/Flare.git ref/Flare`).
   - Reference only: it is a regular local clone, not a Git submodule, and is excluded from repository sync.

4. **BooruFlow** (`https://github.com/normalllll/BooruFlow`, GPL-3.0, formerly `normalllll/yande_gui`)
   - Referenced at `v0.13.1` for cross-platform multi-source Booru architecture: Danbooru / AIBooru / Gelbooru / Moebooru (Yande.re, Konachan) / Wallhaven / Anime-Pictures engines, popular posts discovery, staggered waterfall browsing, related posts & fullscreen zoom viewer, deduplicated batch download queue organized by source, per-source connection diagnostics, and Booru tag translations.
   - Local path: `ref/BooruFlow` (`git clone --depth 1 https://github.com/normalllll/BooruFlow.git ref/BooruFlow`).
   - Reference only: excluded from repository sync via `.gitignore`; Ptilo implements all features natively in Kotlin Multiplatform / Compose Multiplatform.
