---
name: material3-expressive-compose
description: Material 3 Expressive (M3E) for Compose Multiplatform and Jetpack Compose - expressive theming, spring motion tokens, shape morphing, emphasized typography, dynamic color, and the 28 expressive components. Use when building or auditing expressive Compose UI in commonMain or Android code.
---

# Material 3 Expressive for Compose

Material 3 Expressive (M3E) is the 2025+ evolution of Material 3: physics-based **spring motion**, **morphable shapes**, **emphasized typography**, an expanded color palette, and ~28 new or enhanced components. This skill covers the `androidx.compose.material3` implementation and is written for **Compose Multiplatform (CMP)** shared code (`commonMain`) as well as Android-only Compose.

> Project note: this project is a Compose Multiplatform app. Prefer putting expressive UI in `commonMain` so Android and Desktop share it. Keep platform-specific gestures (e.g. predictive back) behind `expect/actual` or Android source sets.

## Version gate — READ FIRST (verified Nov 2026)

Getting this wrong means none of the APIs resolve. Do not guess.

- **`material3` 1.4.0 (stable BOM `2026.09.00`) exposes almost none of M3E.** `MaterialExpressiveTheme`, `expressiveLightColorScheme()`, `MotionScheme` / `MotionScheme.expressive()` / `MaterialTheme.motionScheme`, all `*Emphasized` typography, `Shapes.largeIncreased` / `extraLargeIncreased` / `extraExtraLarge`, flexible app bars and `VerticalSlider` are declared **`internal`** there. Only `WideNavigationRail` and `ShortNavigationBar` are public in 1.4.0.
- **Everything else requires a `material3` 1.5.0 pre-release** (currently `1.5.0-rc01`). In practice: use `compose-bom-alpha` (it resolves to the 1.5.0 RC) or none of the expressive components resolve. 1.5.0 is **not** on the stable BOM yet.
- **Opt-in:** `ExperimentalMaterial3ExpressiveApi` is itself `internal` in 1.4.0, so `@OptIn` cannot even be written there. From 1.5.0-alpha23 most expressive APIs graduated to stable; through `1.5.0-rc01` only `LoadingIndicator` / `ContainedLoadingIndicator` and `MaterialShapes` / `Morph.toPath` / `RoundedPolygon.toShape` still require `@OptIn(ExperimentalMaterial3ExpressiveApi::class)`.
- **Motion is the exception and is safe on stable:** `MotionTokens`, `MotionScheme` and the easing constants live in `material3`'s **`commonMain`** and have been available on all CMP targets (Android, Desktop, iOS, Web) since M3 1.2.0 — no platform guards. (See `references/material3-motion.md`.)
- `AppBarWithSearch` / deprecated `TopSearchBar` use `@OptIn(ExperimentalMaterial3Api::class)` instead — a different annotation. A redundant opt-in is harmless (just an "unnecessary @OptIn" warning).

**Before writing expressive code:** check `gradle/libs.versions.toml` / the module's `build.gradle.kts` for the actual material3 version. If it is 1.4.0 or unknown, say so and either bump to the alpha BOM or implement the design with portable spring specs (`spring(...)` from `androidx.compose.animation.core`) plus `RoundedCornerShape` instead of unavailable M3E APIs.

## Gradle setup (CMP)

```kotlin
// gradle/libs.versions.toml
[versions]
compose-bom-alpha = "2026.09.00-alpha"   // resolves to material3 1.5.0 RC; verify current
[libraries]
compose-bom-alpha = { module = "androidx.compose:compose-bom-alpha", version.ref = "compose-bom-alpha" }
material3 = { module = "androidx.compose.material3:material3" }
material3-adaptive-navigation-suite = { module = "androidx.compose.material3:material3-adaptive-navigation-suite" }
```

```kotlin
// shared/build.gradle.kts (commonMain)
val commonMain by getting {
    dependencies {
        implementation(platform(libs.compose.bom.alpha))
        implementation(libs.material3)
        implementation(libs.material3.adaptive.navigation.suite)
        implementation(libs.compose.animation)
        implementation(libs.compose.foundation)
    }
}
```

Keep `@OptIn` narrow (per-composable or per-file), not global.

## How to use this skill

1. **Classify the moment** — hero / key interaction (expressive) vs utilitarian chrome (standard). Expressive should be ~1–3% of the UI; overusing it feels chaotic.
2. **Pick the token, not a duration** — spatial for bounds/position/size/corners, effects for color/opacity. Use `MaterialTheme.motionScheme` tokens; hand-rolled `spring()` only when a token has the wrong character.
3. **Apply expressive surface treatment** — increased/full shapes, emphasized type, color roles, haptic feedback where appropriate.
4. **Verify** against the checklist at the end.

Trigger phrases: "make this button expressive", "add M3E motion", "modernize this to Material 3 Expressive", "audit my Compose UI against M3 Expressive", "use spring motion / shape morphing".

## 1. Theming

`MaterialExpressiveTheme` replaces `MaterialTheme` and wires expressive defaults for color, motion, shapes, and typography.

```kotlin
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun AppTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colorScheme = if (darkTheme) expressiveDarkColorScheme() else expressiveLightColorScheme()
    MaterialExpressiveTheme(
        colorScheme = colorScheme,
        motionScheme = MotionScheme.expressive(), // recommended default
        shapes = Shapes(
            small = RoundedCornerShape(8.dp),
            medium = RoundedCornerShape(16.dp),
            large = RoundedCornerShape(24.dp),
            extraLarge = RoundedCornerShape(32.dp),
            largeIncreased = RoundedCornerShape(28.dp),
            extraLargeIncreased = RoundedCornerShape(36.dp),
        ),
        content = content,
    )
}
```

Inside the theme read values via `MaterialTheme.colorScheme`, `MaterialTheme.typography`, `MaterialTheme.shapes`, `MaterialTheme.motionScheme`. For dynamic color on Android 12+ use `dynamicLightColorScheme(context)` / `dynamicDarkColorScheme(context)`; guard with `Build.VERSION.SDK_INT` in the Android source set, not in `commonMain`.

## 2. Motion

Spring physics replaces duration + easing. A spring is defined by **stiffness** (how fast) and **dampingRatio** (how fast the bounce dies; `1.0` = no overshoot).

**Six tokens from `MaterialTheme.motionScheme`:**

| Family | Fast | Default | Slow |
|---|---|---|---|
| **Spatial** (position, size, corners, rotation — may overshoot) | `fastSpatialSpec()` | `defaultSpatialSpec()` | `slowSpatialSpec()` |
| **Effects** (color, alpha — no overshoot) | `fastEffectsSpec()` | `defaultEffectsSpec()` | `slowEffectsSpec()` |

| Use | Token |
|---|---|
| Small components: switches, buttons, tooltips | fast |
| Navigation, expanding panels, sheets | default |
| Full-screen / hero transitions | slow |

```kotlin
@Composable
fun AnimatedCard(visible: Boolean) {
    val motion = MaterialTheme.motionScheme
    val offsetY by animateFloatAsState(
        targetValue = if (visible) 0f else 100f,
        animationSpec = motion.defaultSpatialSpec(),
        label = "offsetY",
    )
    val alpha by animateFloatAsState(
        targetValue = if (visible) 1f else 0f,
        animationSpec = motion.fastEffectsSpec(),
        label = "alpha",
    )
    Card(Modifier.offset(y = offsetY.dp).alpha(alpha)) { /* ... */ }
}
```

Spring constants (`androidx.compose.animation.core`) when you must hand-tune:

| Damping | Value | Stiffness | Value |
|---|---|---|---|
| `DampingRatioHighBouncy` | `0.2f` | `StiffnessHigh` | `10000f` |
| `DampingRatioMediumBouncy` | `0.5f` | `StiffnessMedium` | `1500f` |
| `DampingRatioLowBouncy` | `0.75f` | `StiffnessMediumLow` | `400f` |
| `DampingRatioNoBouncy` | `1.0f` | `StiffnessLow` | `200f` |

Note: **LowBouncy (0.75) is the *least* bouncy** preset. Prefer tokens; never put `FastOutSlowInEasing` on an M3E surface. `PredictiveBackHandler` is Android-16 behavior — keep it out of `commonMain`. See `references/material3-motion.md` for the full token table, `AnimatedVisibility` / `updateTransition` / shared-element usage, and review flags.

## 3. Shapes

M3E adds increased-corner tokens (`smallIncreased` 10dp, `mediumIncreased` 16dp, `largeIncreased` 24dp, `extraLargeIncreased` 32dp) and `full` (pill/circle, 50%). Use `MaterialTheme.shapes.largeIncreased` on cards, `full` on chips/FABs. Fully round primary actions (`StadiumBorder`-like) rather than small 4dp corners.

**Morphing caveats (important):**
- `MaterialShapes.Circle`, `Cookie4Sided`, `Sunny`, `Heart`, ... live in **material3** and are still `@ExperimentalMaterial3ExpressiveApi` in 1.5.0 pre-releases; absent from 1.4.0.
- `androidx.graphics.shapes:graphics-shapes` (stable 1.1.0) has `RoundedPolygon` / `Morph`; its `Morph.toPath(progress)` returns an **`android.graphics.Path`** (Android-only). material3's own `toPath` returns a **Compose `Path`** (portable). Do **not** write `.asAndroidPath().asComposePath()` — with the graphics-shapes import that does not compile.
- `MaterialShapes` are normalized into a **0..1 box**: scale the resulting path to the draw size before putting it in a `GenericShape`, otherwise you get a ~1px shape in the corner. The AOSP `-1..1` scaling recipe applies only to hand-built `RoundedPolygon`, not `MaterialShapes`.
- Cheaper cross-platform morph that works on stable: animate `RoundedCornerShape(percent = ...)` with `motion.defaultSpatialSpec()` (e.g. 16 → 50 for rounded-rect → pill).

## 4. Typography

Use emphasized variants to create hierarchy: `displayLargeEmphasized`, `headlineLargeEmphasized`, `titleLargeEmphasized`, `bodyLargeEmphasized`, `labelLargeEmphasized`, etc. They use heavier weights / variable-font optical sizing. Typography should be expressive in headline/hero roles, restrained in dense body text. On Android the default body font is Roboto Flex; Material Symbols (variable axes: weight, fill, grade, optical size) are the icon source — not FontAwesome/Lucide or SF Symbols.

## 5. Color

Use `expressiveLightColorScheme()` / `expressiveDarkColorScheme()` (or `dynamic*ColorScheme()` on Android 12+). Expressive leans on tonal surface shifts and container roles — prefer `surfaceContainer*` / `tonalElevation` on `Surface` over `Modifier.shadow()`. Use `tertiary` / container roles deliberately for accent. Verify contrast in both light and dark.

## 6. Expressive components (~28)

Full signatures and examples are in `references/complete-guide.md`. Quick index:

- **Buttons & selection:** `ButtonGroup`, `SplitButtonLayout`, `ToggleButton` / `FilledToggleButton` / `OutlinedToggleButton` / `ElevatedToggleButton` / `TonalToggleButton`, sized FABs (`Small`/`Medium`/`LargeExtendedFloatingActionButton`), `ToggleFloatingActionButton`, `FloatingActionButtonMenu` + `FloatingActionButtonMenuItem`.
- **App bars & toolbars:** `MediumFlexibleTopAppBar`, `LargeFlexibleTopAppBar`, `TwoRowsTopAppBar`, `FlexibleBottomAppBar`, `HorizontalFloatingToolbar`, `VerticalFloatingToolbar`.
- **Progress & loading:** `LinearWavyProgressIndicator`, `CircularWavyProgressIndicator`, `LoadingIndicator`, `ContainedLoadingIndicator` (cycles through M3E shapes).
- **Menus & inputs:** `DropdownMenuGroup`, `DropdownMenuPopup`, `ExpandedDockedSearchBarWithGap`, `VerticalSlider`.
- **Theme/navigation:** `MaterialExpressiveTheme`, `WideNavigationRail`, `ShortNavigationBar`, `NavigationSuiteScaffold` (auto-swaps bar/rail/drawer by `WindowSizeClass`).

## 7. Review flags / anti-slop

Flag these during implementation or review:

- `FastOutSlowInEasing`, `tween(...)` or fixed durations on M3E surfaces where a motion token exists.
- Static `Modifier.shadow(elevation = 8.dp)` instead of tonal elevation.
- Oversized corners on *every* element — expressive budget is ~1–3% of UI.
- Material 3 (2023) baseline presented as "expressive".
- Custom back stacks that ignore predictive back on Android 16.
- Opaque status bar color (banned on Android 16); edge-to-edge + insets are mandatory.
- `MaterialShapes` path used without scaling from 0..1, or the wrong `Morph`/`Path` import.
- Decorative motion that hides progress, state or navigation changes.
- Inter / SF Pro on Android instead of Roboto Flex / Google Sans; outlined-only icons instead of variable Material Symbols.
- Hamburger drawer when a NavigationBar (3–5 items) or NavigationRail fits.

## 8. Verification checklist

When finishing an M3E task, report:

- [ ] **Motion** — spatial/effects token chosen per property; springs, no static easing on M3E surfaces.
- [ ] **Shape** — increased/full shapes or a correct morph; paths scaled correctly.
- [ ] **Type** — emphasized style used for the hero/heading role only.
- [ ] **Color** — expressive/dynamic scheme, tonal elevation, contrast verified light + dark.
- [ ] **Component** — correct expressive component from the index (not a hand-rolled imitation).
- [ ] **Access** — ≥48dp touch targets, semantics/labels, reduced-motion respected.
- [ ] **CMP** — code lives in `commonMain` where portable; platform-only APIs guarded; material3 version matches the gate above.

## References

- `references/complete-guide.md` — full Compose M3E guide: all 28 components, accessibility, performance, common mistakes.
- `references/material3-motion.md` — CMP motion compatibility, full spring/duration/easing token tables, animation API patterns, review flags.
- `references/compose-multiplatform.md` — CMP-specific compatibility, source-set boundaries, and version-catalog notes.
- Official: https://m3.material.io/styles/motion/overview · https://developer.android.com/reference/kotlin/androidx/compose/material3/MotionScheme
