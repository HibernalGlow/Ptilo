# Gesture Engine (Reusable KMP / Compose Multiplatform)

A zero-dependency, host-agnostic unistroke **Gesture Command Engine** designed for **Kotlin Multiplatform** and **Compose Multiplatform** (Android, Desktop macOS/Windows/Linux, and other CMP targets).

## Modules

- `:gesture-engine:core` — Pure Kotlin `commonMain` (only `kotlinx-serialization-json` for portable JSON persistence):
  - **Hybrid Recognizer (`HybridGestureRecognizer`)**: Combines Ramer-Douglas-Peucker 8-direction chain extraction (for crisp straight/angular gestures & live HUD preview) with orientation-sensitive / invariant **Protractor** closed-form cosine similarity.
  - **Per-Template Orientation Sensitivity**: Distinguishes `>`, `<`, `^`, `V`, `←`, `→`, `↑`, `↓`, `○` (CW) and `↺` (CCW) without rotation collisions, while tolerating natural human tilt (`±22°–30°`).
  - **Closure Guardrails & Reject Threshold**: Prevents open arcs from matching circles and rejects accidental micro-jitters.
  - **Scoped Command Registry (`GestureCommandEngine`)**: Scope-priority binding resolution (`reader` -> `global`), custom template recording, and JSON import/export (`GestureEngineCodec`).

- `:gesture-engine:compose` — Reusable Compose Multiplatform UI & input layer:
  - **`GestureCommandHost`**: Drop-in wrapper with conflict-free cross-platform triggers (`SecondaryMouseDrag`, `AltPrimaryDrag`, `LongPressThenDrag`, `PrimaryDrag`), smooth quadratic Bézier trail overlay, and live Material 3 HUD pill.
  - **`GestureRecorderPad`**: Drop-in Settings testing & custom gesture recording pad.

## Quick Start in Any CMP Project

```kotlin
val engine = remember {
    GestureCommandEngine(
        initialConfig = GestureEngineConfig(
            bindings = listOf(
                GestureCommandBinding(
                    id = "circle_bookmark",
                    gestureId = BuiltInGestureTemplates.ID_CIRCLE_CW,
                    actionId = "bookmark",
                    label = "Bookmark",
                ),
                GestureCommandBinding(
                    id = "chevron_top",
                    gestureId = BuiltInGestureTemplates.ID_CHEVRON_RIGHT,
                    actionId = "scroll_to_top",
                    label = "Back to Top",
                ),
            ),
        ),
        onDispatchAction = { actionId, _ ->
            // Forward to your app's command/action dispatcher
            true
        },
    )
}

GestureCommandHost(
    engine = engine,
    activeScopes = listOf("gallery"),
    activationMode = GestureActivationMode.CrossPlatformDefault,
) {
    YourScreenContent()
}
```
