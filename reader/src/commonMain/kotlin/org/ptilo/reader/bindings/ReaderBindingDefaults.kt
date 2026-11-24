package org.ptilo.reader.bindings

/*
 * Kototoro / Operation bindings 注释停用，目前暂时用不上。
 */
/*

import org.ptilo.core.inputbindings.OperationBindings
import org.ptilo.core.inputbindings.context.ContextDefinition
import org.ptilo.core.inputbindings.model.InputBindingsConfig

/** Context priorities ported from Rossi `vocabulary.rs`. */
object ReaderContexts {
    const val GLOBAL = "global"
    const val READER = "reader"
    const val PANEL = "panel"
    const val SHELL = "shell"

    val definitions: List<ContextDefinition> = listOf(
        ContextDefinition(GLOBAL, 0, global = true),
        ContextDefinition(READER, 100),
        ContextDefinition(PANEL, 200),
        ContextDefinition(SHELL, 250, isolatesGlobal = true),
    )
}

/**
 * Reader-only default bindings — the relevant subset of Rossi `neo_defaults.json` (37 rows),
 * keeping the exact action IDs and device geometry. Video rows are intentionally excluded.
 * Preset variants: default, right-hand, left-hand (tap cells flip for left-handed use).
 */
object ReaderBindingDefaults {

    private fun wheelOrKeyRows() = """
        {"id":"page-left-global-key","action":"reader.page-left","context":"global","enabled":true,
          "input":{"device":"keyboard","code":"KeyA"}},
        {"id":"page-left-reader-arrow","action":"reader.page-left","context":"reader","enabled":true,
          "input":{"device":"keyboard","code":"ArrowLeft"}},
        {"id":"page-left-global-wheel","action":"reader.next-page","context":"global","enabled":true,
          "input":{"device":"wheel","direction":"down"}},
        {"id":"page-right-global-key","action":"reader.page-right","context":"global","enabled":true,
          "input":{"device":"keyboard","code":"KeyD"}},
        {"id":"page-right-reader-arrow","action":"reader.page-right","context":"reader","enabled":true,
          "input":{"device":"keyboard","code":"ArrowRight"}},
        {"id":"page-prev-global-wheel","action":"reader.previous-page","context":"global","enabled":true,
          "input":{"device":"wheel","direction":"up"}},
        {"id":"next-book-down","action":"reader.next-book","context":"global","enabled":true,
          "input":{"device":"keyboard","code":"ArrowDown"}},
        {"id":"prev-book-up","action":"reader.previous-book","context":"global","enabled":true,
          "input":{"device":"keyboard","code":"ArrowUp"}},
        {"id":"next-book-tap","action":"reader.next-book","context":"global","enabled":true,
          "input":{"device":"mouse","area":"bottom-center","button":0,"action":"click"}},
        {"id":"prev-book-tap","action":"reader.previous-book","context":"global","enabled":true,
          "input":{"device":"mouse","area":"top-center","button":0,"action":"click"}},
        {"id":"zoom-in","action":"reader.zoom-in","context":"reader","enabled":true,
          "input":{"device":"keyboard","code":"Equal"}},
        {"id":"zoom-out","action":"reader.zoom-out","context":"reader","enabled":true,
          "input":{"device":"keyboard","code":"Minus"}},
        {"id":"reset-view","action":"reader.reset-view","context":"reader","enabled":true,
          "input":{"device":"keyboard","code":"Digit0"}},
        {"id":"fullscreen","action":"reader.fullscreen","context":"global","enabled":true,
          "input":{"device":"keyboard","code":"F11"}},
        {"id":"toggle-direction","action":"reader.toggle-reading-direction","context":"global","enabled":true,
          "input":{"device":"keyboard","code":"KeyR"}},
        {"id":"toggle-controls-center","action":"reader.toggle-controls","context":"reader","enabled":true,
          "input":{"device":"mouse","area":"middle-center","button":0,"action":"click"}},
        {"id":"open-radial-press","action":"radial.open-default","context":"reader","enabled":true,
          "input":{"device":"mouse","button":2,"action":"press"}},
        {"id":"open-radial-enter","action":"radial.open-default","context":"reader","enabled":true,
          "input":{"device":"keyboard","code":"Enter"}},
        {"id":"confirm-radial","action":"radial.confirm","context":"reader","enabled":true,
          "input":{"device":"keyboard","code":"Space"}}
    """.trimIndent()

    /**
     * Tap-grid rows. Spatial actions: advance/back cells flip between right- and left-hand.
     * Ported from Rossi `preset.rs::tap_preset_bindings()`.
     */
    private fun tapRows(rightHanded: Boolean): String {
        val advanceArea = if (rightHanded) "middle-right" else "middle-left"
        val backArea = if (rightHanded) "middle-left" else "middle-right"
        return """
            {"id":"tap-advance","action":"reader.page-right","context":"global","enabled":true,
              "input":{"device":"mouse","area":"$advanceArea","button":0,"action":"click"}},
            {"id":"tap-back","action":"reader.page-left","context":"global","enabled":true,
              "input":{"device":"mouse","area":"$backArea","button":0,"action":"click"}}
        """.trimIndent()
    }

    /** Default and two tap presets. Direction is resolved at dispatch time, not baked into rows. */
    fun config(preset: ReaderBindingPreset = ReaderBindingPreset.Default): InputBindingsConfig {
        val rows = wheelOrKeyRows() + "," + tapRows(preset != ReaderBindingPreset.LeftHanded)
        val doc = """
            {"format":"operation-bindings","format_version":2,
             "contexts":[{"id":"global","priority":0,"global":true},{"id":"reader","priority":100}],
             "bindings":[$rows]}
        """.trimIndent()
        return OperationBindings.decode(doc).also(OperationBindings::validate)
    }
}

enum class ReaderBindingPreset { Default, RightHanded, LeftHanded }

*/
