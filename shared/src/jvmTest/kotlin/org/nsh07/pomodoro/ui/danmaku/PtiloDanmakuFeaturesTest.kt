package org.nsh07.pomodoro.ui.danmaku

import kotlinx.coroutines.runBlocking
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.domain.DanmakuCustomRegion
import org.ptilo.core.domain.DanmakuDisplayArea
import org.ptilo.core.domain.DanmakuSettings
import org.ptilo.core.domain.DanmakuSourceType
import org.ptilo.core.domain.PtiloSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloDanmakuFeaturesTest {

    private fun comment(id: Long, text: String) = IllustCommentDto(
        id = id,
        comment = text,
        date = "2026-11-24",
        userId = id,
        userName = "User$id",
    )

    @Test
    fun customMultiBlockRegionsScheduleIntoDrawnBounds() {
        val region1 = DanmakuCustomRegion(left = 0.05f, top = 0.05f, right = 0.45f, bottom = 0.35f)
        val region2 = DanmakuCustomRegion(left = 0.55f, top = 0.60f, right = 0.95f, bottom = 0.95f)
        val settings = DanmakuSettings(
            displayArea = DanmakuDisplayArea.CUSTOM,
            customRegions = listOf(region1, region2),
        )
        assertEquals("自定义 2 块区域", settings.resolvedAreaSummary())
        assertEquals(2, settings.resolvedAreaRegions().size)

        val scheduler = DanmakuScheduler()
        scheduler.updateViewport(widthPx = 1000f, heightPx = 600f, density = 1f)
        scheduler.updateSettings(settings)

        val items = (1L..6L).map { idx ->
            DanmakuItem(
                id = "c:$idx",
                sourceType = DanmakuSourceType.COMMENTS,
                payload = DanmakuPayload.Comment(idx, "U$idx", null, "弹幕测试 $idx"),
            )
        }
        scheduler.setSourceItems(DanmakuSourceType.COMMENTS, items)

        repeat(15) {
            scheduler.advanceFrame(300_000_000L)
        }
        val active = scheduler.activeItems
        assertTrue(active.isNotEmpty(), "Expected active danmaku in custom regions")
        assertTrue(
            active.all { entry ->
                val centerYNorm = (entry.yOffsetPx + entry.heightPx * 0.5f) / 600f
                val inRegion1 = centerYNorm in 0.05f..0.35f && entry.regionLeftPx == 50f && entry.regionRightPx == 450f
                val inRegion2 = centerYNorm in 0.60f..0.95f && entry.regionLeftPx == 550f && entry.regionRightPx == 950f
                inRegion1 || inRegion2
            },
            "All active danmaku must stay inside drawn custom blocks",
        )
    }

    @Test
    fun spamAndEmptyFiltersAreControlledByTwoIndependentSwitches() {
        val sampleComments = listOf(
            comment(1L, "光影太绝了！"),
            comment(2L, "加V信abcdefg看福利"),
            comment(3L, "https://52m.site 资源"),
            comment(4L, ""),
            comment(5L, "[图片]"),
            comment(6L, "![sticker](https://example.com/a.png)"),
            comment(7L, "(smile)"),
            comment(8L, "🎨✨"),
        )

        val bothOn = filterCommentsForDanmaku(sampleComments, filterEmpty = true, filterSpam = true)
        assertEquals(listOf(1L), bothOn.map { it.id })

        val onlySpamOn = filterCommentsForDanmaku(sampleComments, filterEmpty = false, filterSpam = true)
        assertEquals(listOf(1L, 4L, 5L, 6L, 7L, 8L), onlySpamOn.map { it.id })

        val onlyEmptyOn = filterCommentsForDanmaku(sampleComments, filterEmpty = true, filterSpam = false)
        assertEquals(listOf(1L, 2L, 3L), onlyEmptyOn.map { it.id })

        val bothOff = filterCommentsForDanmaku(sampleComments, filterEmpty = false, filterSpam = false)
        assertEquals(8, bothOff.size)
    }

    @Test
    fun languageDetectionSkipsChineseAndTranslatesForeignComments() = runBlocking {
        assertFalse(needsTranslationForTarget("光影太好看了！", "zh-CN"))
        assertFalse(needsTranslationForTarget("2026年最喜欢的一张", "zh-CN"))
        assertTrue(needsTranslationForTarget("とても素敵なイラストです！", "zh-CN"))
        assertTrue(needsTranslationForTarget("Amazing lighting and colors!", "zh-CN"))
        assertTrue(needsTranslationForTarget("멋진 그림이에요!", "zh-CN"))

        val translatedCalls = mutableListOf<List<String>>()
        val controller = PtiloDanmakuController(
            initialSettings = DanmakuSettings(autoTranslateComments = true),
            initialPtiloSettings = PtiloSettings(),
            translateFn = { texts, _ ->
                translatedCalls.add(texts)
                Result.success(texts.map { "译:$it" })
            },
            onActionCallback = {},
        )
        controller.scheduler.updateViewport(1000f, 600f, 1f)
        controller.updateComments(
            listOf(
                comment(1L, "构图好棒"),
                comment(2L, "とても綺麗です"),
                comment(3L, "Lovely style"),
            )
        )

        controller.translatePendingCommentsIfNeeded()

        assertEquals(1, translatedCalls.size)
        assertEquals(listOf("とても綺麗です", "Lovely style"), translatedCalls.first())

        // Advance frames and confirm translated comment text appears on screen
        repeat(6) {
            controller.stepFrame(300_000_000L)
        }
        val renderedTexts = controller.activeItems
            .mapNotNull { (it.item.payload as? DanmakuPayload.Comment)?.text }
        assertTrue(renderedTexts.contains("构图好棒"))
        assertTrue(renderedTexts.contains("译:とても綺麗です"))
        assertTrue(renderedTexts.contains("译:Lovely style"))
    }
}
