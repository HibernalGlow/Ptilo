# Compose Multiplatform — Material 3 Expressive compatibility notes

Researched 2026-11-19. Purpose: decide what can go in `commonMain` for a CMP project and what must be guarded.

## What is cross-platform

- `MotionTokens`, `MotionScheme`, `MotionScheme.expressive()` / `.standard()`, `MaterialTheme.motionScheme`, and the easing constants live in `androidx.compose.material3` **`commonMain`**. Available on Android, Desktop/JVM, iOS and Web since material3 **1.2.0**. No platform guards needed.
- The `*AsState` animation APIs, `animate*AsState`, `updateTransition`, `Animatable`, `spring(...)`, `keyframes {}` from `androidx.compose.animation.core` are multiplatform.
- `MaterialTheme`, `Shapes` / `RoundedCornerShape`, `ColorScheme`, `Typography` and their emphasized variants (on 1.5.0 pre-release) are in `commonMain` and work in shared UI.
- Adaptive navigation (`NavigationSuiteScaffold`, `WindowSizeClass`, list-detail scaffolds) is multiplatform-friendly.

## What needs a guard or Android source set

- **Dynamic color from wallpaper** — `dynamicLightColorScheme(context)` / `dynamicDarkColorScheme(context)` and `Build.VERSION.SDK_INT >= 33/31` are Android-only. In `commonMain`, inject a `ColorScheme` from an `expect` / platform view model, or just use `expressiveLightColorScheme()` / `expressiveDarkColorScheme()`.
- **Predictive back** — `PredictiveBackHandler` / `BackHandler` are Android-platform behavior (mandatory on Android 16, default on 15+). Put in `androidMain`.
- **`android.graphics.Path`** — `androidx.graphics.shapes:graphics-shapes` 1.1.0's `Morph.toPath()` returns an Android `Path`. Prefer material3's `toPath()` returning a Compose `Path` if you need portable morphing, or use the cheap `RoundedCornerShape(percent = ...)` morph. `MaterialShapes` from material3 are normalized to a 0..1 box in either case — scale before drawing.
- **AGSL / `RuntimeShader`** — Android 13+ only; gate on SDK 33 with an unmodified fallback.
- **Haptics** — `HapticFeedback` behavior differs by platform; use `LocalHapticFeedback` in `commonMain` and accept no-op on Desktop/iOS.
- **System insets / edge-to-edge** — mandatory on Android 16; handle via Compose insets in `commonMain` where available but verify on Desktop.

## Version decision table

| material3 version | What works |
|---|---|
| 1.2.0–1.4.0 stable | MotionScheme + spring tokens, `MaterialTheme`, standard M3 theming/shapes/typography/color. Expressive APIs are `internal` in 1.4.0 — do not write code against them. |
| 1.5.0-alpha23+ / rc01 (`compose-bom-alpha`) | Full M3E: `MaterialExpressiveTheme`, emphasized typography, increased shapes, wavy/loading indicators, button groups, flexible app bars, FAB menus, floating toolbars, `MaterialShapes`. Remaining `@OptIn(ExperimentalMaterial3ExpressiveApi::class)`: `LoadingIndicator` / `ContainedLoadingIndicator`, `MaterialShapes` / `Morph.toPath` / `RoundedPolygon.toShape`. |

## Project wiring

Check `libs.versions.toml`, `settings.gradle.kts` and the relevant module `build.gradle.kts` before assuming a version. This project already uses a version catalog and declares `[versions]` / `[libraries]` there; add the alpha BOM and `material3` alias there, then reference from `shared/build.gradle.kts` `commonMain`.

Do not put expressive APIs behind a feature flag unless asked — if the chosen material3 version is 1.4.0, implement the same intent with portable spring specs and `RoundedCornerShape`, and say which M3E APIs were unavailable.

## Sources

- MotionScheme API reference (Cmn = commonMain): https://developer.android.com/reference/kotlin/androidx/compose/material3/MotionScheme
- M3 motion overview (availability table): https://m3.material.io/styles/motion/overview
- Material3 motion token reference with CMP note: `material3-motion.md` in this folder
- Full Compose M3E component guide: `complete-guide.md` in this folder
