package org.nsh07.pomodoro.ui

import kotlinx.coroutines.runBlocking
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.TranslateDisplayStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PtiloTextTranslationTest {
    private fun sampleIllust() = IllustSummaryDto(
        id = 42L,
        title = "作品タイトル",
        authorId = 7L,
        authorName = "画师名",
        width = 800,
        height = 1200,
        pageCount = 1,
        totalBookmarks = 10,
        totalViews = 100,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = listOf("オリジナル"),
        previewUrl = "https://example.invalid/preview.jpg",
    )

    @Test
    fun sanitizeCollapsesLineBreaksButKeepsCjk() {
        assertEquals("风景 插画", sanitizeTranslationLine("风景\n插画"))
        assertEquals("a b", sanitizeTranslationLine("a\r\nb"))
        assertEquals("オリジナル", sanitizeTranslationLine("  オリジナル  "))
        assertEquals("", sanitizeTranslationLine(" \n "))
    }

    @Test
    fun batchDropsBlanksDeduplicatesAndRemembersEveryKey() {
        val batch = prepareTranslationBatch(
            listOf(
                TranslatableField("a", "same"),
                TranslatableField("b", "  "),
                TranslatableField("c", "same"),
                TranslatableField("d", "other\nline"),
            )
        )
        assertEquals(listOf("same", "other line"), batch.fields.map { it.text })
        assertEquals(mapOf("a" to 0, "c" to 0, "d" to 1), batch.keyToIndex)
    }

    @Test
    fun resultsFanOutToSharedKeysAndTolerateMissingOrExtraLines() {
        val batch = prepareTranslationBatch(
            listOf(TranslatableField("a", "x"), TranslatableField("b", "y"), TranslatableField("c", "x"))
        )
        val mapped = mapTranslationResults(batch, listOf("译 x", "译 y", "extra", "extra2"))
        assertEquals(mapOf("a" to "译 x", "b" to "译 y", "c" to "译 x"), mapped)

        val partial = mapTranslationResults(batch, listOf("译 x\n下一行"))
        assertEquals(mapOf("a" to "译 x 下一行", "c" to "译 x 下一行"), partial)
    }

    @Test
    fun buildInspectorFieldsCoversAllFieldsAndKeepsServerTagTranslations() {
        val fields = buildInspectorFields(
            illust = sampleIllust(),
            tags = listOf(WorkTagDto("オリジナル"), WorkTagDto("風景", "风景")),
            comments = listOf(IllustCommentDto(1L, "コメント", "", 7L, "ユーザー")),
            caption = "説明文",
        )
        assertEquals("illust:42:title", fields[0].key)
        assertEquals("作品タイトル", fields[0].text)
        assertEquals("artist:7:name", fields[1].key)
        assertEquals("illust:42:caption", fields[2].key)
        assertEquals("tag:オリジナル", fields[3].key)
        assertEquals(6, fields.size) // title, author, caption, untranslated tag, comment body, comment user
        assertEquals("comment:1:body", fields[4].key)
    }

    @Test
    fun stateGoesThroughTranslatingAndRestoresOriginals() = runBlocking {
        val state = PtiloTextTranslationState()
        assertEquals(TranslationDisplayState.Hidden, state.state)

        val final = state.translate(
            listOf(TranslatableField("title", "こんにちは")),
            targetLang = "zh-CN",
        ) { texts ->
            assertEquals(listOf("こんにちは"), texts)
            Result.success(listOf("你好"))
        }
        assertEquals(TranslationDisplayState.Translated, final)
        assertEquals("你好", state.translated("title", "こんにちは"))
        assertEquals("zh-CN", state.targetLang)

        state.restore()
        assertEquals(TranslationDisplayState.Hidden, state.state)
        assertEquals("こんにちは", state.translated("title", "こんにちは"))
        assertTrue(state.translations.isEmpty())
    }

    @Test
    fun failureKeepsOriginalsAndExposesMessageForRetry() = runBlocking {
        val state = PtiloTextTranslationState()
        val final = state.translate(
            listOf(TranslatableField("k", "原文")),
            targetLang = "zh-CN",
        ) { Result.failure(IllegalStateException("网络异常")) }
        assertEquals(TranslationDisplayState.Failed, final)
        assertEquals("网络异常", state.error)
        assertEquals("原文", state.translated("k", "原文"))
    }

    @Test
    fun emptyBatchNeverCallsTheBackend() = runBlocking {
        val state = PtiloTextTranslationState()
        var backendCalls = 0
        val final = state.translate(
            listOf(TranslatableField("k", "  \n  ")),
            targetLang = "zh-CN",
        ) {
            backendCalls++
            Result.success(emptyList())
        }
        assertEquals(TranslationDisplayState.Hidden, final)
        assertFalse(backendCalls > 0)
    }

    @Test
    fun displayCopiesOnlyChangeTranslatedFields() = runBlocking {
        val state = PtiloTextTranslationState()
        state.translate(buildInspectorFields(sampleIllust(), listOf(WorkTagDto("オリジナル")), emptyList(), "説明文"), "zh-CN") {
            Result.success(listOf("译标题", "译作者", "译说明", "译标签"))
        }
        val display = sampleIllust().withTranslatedText(state)
        assertEquals("译标题", display.title)
        assertEquals("译作者", display.authorName)
        assertEquals(42L, display.id)
        assertEquals(7L, display.authorId)

        val tag = WorkTagDto("オリジナル").withTranslatedText(state)
        assertEquals("译标签", tag.displayName)
        assertEquals("オリジナル", tag.name) // search key stays original

        val serverTag = WorkTagDto("風景", "风景").withTranslatedText(state)
        assertEquals("风景", serverTag.displayName)

        val bilingualIllust = sampleIllust().withTranslatedText(state, TranslateDisplayStyle.BILINGUAL)
        assertEquals("作品タイトル\n译标题", bilingualIllust.title)
        assertEquals("画师名 · 译作者", bilingualIllust.authorName)

        val bilingualTag = WorkTagDto("オリジナル").withTranslatedText(state, TranslateDisplayStyle.BILINGUAL)
        assertEquals("オリジナル · 译标签", bilingualTag.displayName)
        assertEquals("オリジナル", bilingualTag.name)

        val bilingualServerTag = WorkTagDto("風景", "风景").withTranslatedText(state, TranslateDisplayStyle.BILINGUAL)
        assertEquals("風景 · 风景", bilingualServerTag.displayName)
    }
}
