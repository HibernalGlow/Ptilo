package org.ptilo.infrastructure.config

import org.ptilo.core.domain.PtiloExtensionSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.PtiloWidgetBoardIds
import org.ptilo.core.domain.WidgetBoardLayout
import org.ptilo.core.domain.WidgetPlacement
import kotlin.test.Test
import kotlin.test.assertEquals

class WidgetBoardSettingsCodecTest {

    @Test
    fun roundTripsWidgetBoardsUnderPtiloExtensions() {
        val board = WidgetBoardLayout(
            items = listOf(
                WidgetPlacement("library", cols = 2, rows = 2, visible = true),
                WidgetPlacement("downloads", cols = 2, rows = 1, visible = true),
                WidgetPlacement("theme", cols = 1, rows = 1, visible = false)
            )
        )
        val original = PtiloSettings(
            ptiloExtensions = PtiloExtensionSettings(
                widgetBoards = mapOf(PtiloWidgetBoardIds.ME to board)
            )
        )

        val exported = ShaftSettingsCompat.exportToJson(original)
        val restored = ShaftSettingsCompat.importFromJson(exported).settings
        assertEquals(board, restored.ptiloExtensions.widgetBoards[PtiloWidgetBoardIds.ME])
    }

    @Test
    fun clampsOutOfRangeSpansAndDeduplicatesIds() {
        val raw = """
            {
              "ptiloExtensions": {
                "widgetBoards": {
                  "me": {
                    "items": [
                      {"id": "card", "cols": 99, "rows": 0, "visible": true},
                      {"id": "card", "cols": 1, "rows": 1, "visible": false}
                    ]
                  }
                }
              }
            }
        """.trimIndent()
        val restored = ShaftSettingsCompat.importFromJson(raw).settings
        val items = restored.ptiloExtensions.widgetBoards[PtiloWidgetBoardIds.ME]?.items.orEmpty()
        assertEquals(1, items.size)
        assertEquals(6, items[0].cols)
        assertEquals(1, items[0].rows)
    }
}
