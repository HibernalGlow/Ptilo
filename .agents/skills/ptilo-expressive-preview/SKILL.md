---
name: ptilo-expressive-preview
description: Build or review Ptilo Compose Multiplatform UI with Material 3 Expressive, IDE previews without launching the app, and organized screenshots for README and release notes.
---

# Ptilo Expressive UI and preview

Apply to every Ptilo Compose UI change, including components, screens and dialogs. Read the repository AGENTS.md and `../material3-expressive-compose/SKILL.md` first; resolve version conflicts using the project's actual Gradle dependencies and compilation rather than applying an Android BOM to CMP blindly. Preserve Tomato theme, shared architecture and existing work.

## Implementation and review gate

- Use the existing Tomato/Material theme, semantic color roles, typography, shape and motion tokens and established expressive components. Expressive design should improve hierarchy and interaction, not turn every surface into a hero. Do not invent a parallel visual system or hard-code colors without a specific reason.
- Prefer commonMain when the API and target platforms support it. Keep platform-only code in its existing source set. Structure UI as a stateless, state-driven content function where practical; inject callbacks and sample data. Never invoke networking, authentication, persistence or device services merely to render a preview.
- For new or substantially changed visual components provide a deterministic `@Preview` where feasible, using the project's `androidx.compose.ui.tooling.preview.Preview`, `TomatoTheme` and fake data. Include light/dark and compact/expanded or long-text cases where relevant. Reuse previews rather than putting production mocks in the runtime flow. For dialogs or native-only behavior that the IDE cannot render, extract previewable content when reasonable; document any limitation.
- Verify semantics, meaningful labels, keyboard/focus and touch targets, contrast, text scaling, empty/loading/error states, supported window sizes, and reduced-motion expectations as relevant. Compose Preview checks appearance, not real navigation, persistence, network, accessibility services, or runtime behavior; test those separately when needed.
- Run relevant compilation and tests. Open the IDE Preview if available and report whether it actually rendered; compilation or source review is not proof of a rendered preview. If the build or IDE is unavailable, state the blocker without claiming completion of visual validation.

## Project-wide audit

For an app-wide review, inventory each navigation destination plus shared dialogs/sheets in Android and Desktop. Review shared theme and components first, then verify each affected screen with the same checklist. Record `screen / form factor / preview or runtime evidence / pass, gap or unverified`; treat missing evidence as unverified, not passing. Fix reusable primitives before adding local overrides. Use the existing Material 3 Expressive skill for component-specific rules; the workflow itself is not a certification of legacy screens.

## Screenshot workflow

Use `assets/screenshots/<feature>/<YYYY-MM-DD>/` for deliberately kept assets. Name files `<screen>--<state>--<platform>-<size>--<theme>--<locale>.<ext>` using lowercase ASCII and hyphens; append a version or `-2` if needed. Example: `network-settings--image-picker--android-phone--light--zh-cn.png`. Maintain a small `README.md` in each dated directory with capture date, source (IDE Preview or real/emulator build, including any stubs), version/revision if known, display/locale/theme, purpose and any limitations. Never claim a Preview capture is an actual device screenshot.

Keep screenshots unedited as source; place derived crops or README/release-ready images in a clearly named `derived/` directory. Do not overwrite previous releases. Review images for tokens, personal/account information, sensitive notifications and copyrighted artwork; use approved or synthetic content. Only publish/commit suitable images; README should reference curated stable paths and release notes should reference the appropriate dated capture. For README layout changes, compose these assets using `../beautify-github-readme/SKILL.md`. Automated screenshot-test baselines belong with the test suite, not in this editorial archive. Do not automate bulk image commits or destroy older assets.

Ptilo-specific example: `PtiloNetworkModeSettingsPreview.kt`. The IDE opens its preview without launching the application, provided the project builds and IDE Compose Preview is supported. For the recorded screenshot see `assets/screenshots/network/2026-11-21/README.md`.

## IDE setup

Open the CMP project in Android Studio or IntelliJ IDEA with the Kotlin Multiplatform plugin, sync Gradle, open the preview source and select the IDE Compose Preview. No emulator or application launch is needed. CMP's official guide (https://kotlinlang.org/docs/multiplatform/compose-previews.html) describes the `androidx.compose.ui.tooling.preview.Preview` dependency and Android target/tooling requirements; for `com.android.kotlin.multiplatform.library` it documents `androidRuntimeClasspath` for tooling. Ptilo already declares `org.jetbrains.compose.ui:ui-tooling` in `commonMain`; verify actual IDE behavior before changing dependencies, and use the project's resolved versions. IDE Preview is not a headless renderer or a guarantee that the surrounding shared workspace currently builds.
