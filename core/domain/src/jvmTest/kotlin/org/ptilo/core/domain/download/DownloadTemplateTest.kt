package org.ptilo.core.domain.download

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 校验从上游 Shaft 移植的下载命名模板引擎在 Ptilo 核心层的行为。
 */
class DownloadTemplateTest {

    private val author = Author(id = 42, name = "Artist")

    private fun meta(
        id: Long = 123,
        title: String = "MyTitle",
        page: Int? = 0,
        totalPages: Int = 1,
        flags: Set<Flag> = emptySet(),
        createdAt: Long = 0L,
        seriesTitle: String? = null,
    ) = ItemMeta(
        id = id,
        title = title,
        author = author,
        createdAt = createdAt,
        page = page,
        totalPages = totalPages,
        flags = flags,
        seriesTitle = seriesTitle,
    )

    @Test
    fun rendersIdTitleAndPage() {
        val tpl = Template.compile("{id}_{title}_p{page}")
        val out = tpl.render(meta(page = 0), "jpg", PageNumbering(indexFrom1 = true))
        assertEquals("123_MyTitle_p1", out.filename)
    }

    @Test
    fun pageIndexFromZeroWhenDisabled() {
        val tpl = Template.compile("{id}_p{page}")
        val out = tpl.render(meta(page = 0), "jpg", PageNumbering(indexFrom1 = false))
        assertEquals("123_p0", out.filename)
    }

    @Test
    fun conditionalBlockOmitsPageForSinglePageWork() {
        val tpl = Template.compile(DefaultTemplates.ILLUST)
        val single = tpl.render(meta(page = 0, totalPages = 1), "jpg", PageNumbering())
        assertEquals(listOf("ShaftImages", "MyTitle_123.jpg"), single.segments)

        val multi = tpl.render(meta(page = 1, totalPages = 3), "jpg", PageNumbering(indexFrom1 = true))
        assertEquals(listOf("ShaftImages", "MyTitle_123_p2.jpg"), multi.segments)
    }

    @Test
    fun padsPageNumberWhenEnabled() {
        val tpl = Template.compile(DefaultTemplates.ILLUST)
        val out = tpl.render(
            meta(page = 0, totalPages = 12),
            "jpg",
            PageNumbering(indexFrom1 = true, padded = true),
        )
        assertEquals("MyTitle_123_p01.jpg", out.filename)
    }

    @Test
    fun scrubsPathSeparatorsInTitle() {
        val tpl = Template.compile("{title}_{id}")
        val out = tpl.render(meta(title = "a/b\\c"), "jpg", PageNumbering())
        assertEquals("a_b_c_123", out.filename)
    }

    @Test
    fun sanitizesIllegalFilesystemCharacters() {
        val cleaned = FsSanitizer.clean(RelativePath.parse("dir/na:me?.jpg"))
        assertEquals("na_me_.jpg", cleaned.filename)
    }

    @Test
    fun safeRenderFallsBackToBucketDefaultOnBadTemplate() {
        val out = SafeTemplateRender.render(
            source = "{unknown_variable}",
            bucket = Bucket.Illust,
            meta = meta(title = "Hello", page = 0, totalPages = 1),
            ext = "jpg",
            numbering = PageNumbering(),
        )
        assertEquals("Hello_123.jpg", out.filename)
    }

    @Test
    fun resolvesPerBucketOverrides() {
        val config = DownloadConfig.defaultDefaults().let {
            DownloadConfig(defaults = it).withBucket(Bucket.Illust, BucketConfig(template = "Custom/{id}.{ext}"))
        }
        assertEquals("Custom/{id}.{ext}", config.resolve(Bucket.Illust).template)
        assertEquals(DefaultTemplates.ILLUST, config.resolve(Bucket.Ugoira).template)
    }

    @Test
    fun backupBucketForcesRenameAndDownloadsStorage() {
        val resolved = DownloadConfig().resolve(Bucket.Backup)
        assertEquals(OverwritePolicy.Rename, resolved.overwrite)
        assertEquals(DefaultTemplates.BACKUP, resolved.template)
    }

    @Test
    fun formatsCreatedTimestampInUtc() {
        val tpl = Template.compile("{created}")
        // 2026-11-20T08:00:00Z
        val out = tpl.render(meta(createdAt = 1_795_161_600_000L), "txt", PageNumbering())
        assertEquals("20261120_080000", out.filename)
    }

    @Test
    fun rendersShaftDatePatternWithAnOffset() {
        val tpl = Template.compile("{created:uuuuMMdd'T'HHmmssXXX}")
        val out = tpl.render(meta(createdAt = 1_795_161_600_000L), "txt")
        assertEquals("20261120T080000Z", out.filename)
    }

    @Test
    fun sanitizerKeepsExtensionAndWholeUnicodeCodePointsWithinBudget() {
        val name = "\uD83D\uDE80".repeat(60) + ".jpeg"
        val out = FsSanitizer.cleanSegment(name, preserveExtension = true)
        assertEquals("\uD83D\uDE80".repeat(48) + ".jpeg", out)
        assertTrue(out.encodeToByteArray().size <= FsSanitizer.MAX_SEGMENT_BYTES)
    }

    @Test
    fun emptyPathSegmentsAreCollapsed() {
        val tpl = Template.compile("dir/{series}/{id}")
        val out = tpl.render(meta(), "jpg", PageNumbering())
        assertTrue(out.segments.none { it.isEmpty() })
        assertEquals(listOf("dir", "123"), out.segments)
    }

    @Test
    fun namingAppendsExtensionWhenTemplateOmitsIt() {
        val out = DownloadNaming.renderIllustPath(
            template = "{id}_{title}_p{page}",
            id = 7,
            title = "T",
            pageIndex = 0,
            totalPages = 1,
            ext = "jpg",
        )
        assertEquals("7_T_p1.jpg", out)
    }

    @Test
    fun shaftPlannerChecksConflictsAfterApplyingLegacyExtensionAndNumbering() {
        val occupied = setOf("123_p00.jpg", "123_p00 (1).jpg")
        val path = planIllustDownloadPath(
            template = "{id}_p{page}",
            meta = meta(page = 0, totalPages = 3),
            extension = "jpg",
            numbering = PageNumbering(indexFrom1 = false, padded = true),
            overwrite = OverwritePolicy.Rename,
            exists = occupied::contains,
        )
        assertEquals(IllustDownloadPath("123_p00 (2).jpg", skip = false), path)
    }

    @Test
    fun namingKeepsExplicitExtAndSupportsShaftDefault() {
        val out = DownloadNaming.renderIllustPath(
            template = DefaultTemplates.ILLUST,
            id = 7,
            title = "T",
            pageIndex = 0,
            totalPages = 1,
            ext = "jpg",
        )
        assertEquals("ShaftImages/T_7.jpg", out)
    }

    @Test
    fun namingSupportsMultiPageConditional() {
        val out = DownloadNaming.renderIllustPath(
            template = DefaultTemplates.ILLUST,
            id = 7,
            title = "T",
            pageIndex = 1,
            totalPages = 3,
            ext = "jpg",
        )
        assertEquals("ShaftImages/T_7_p2.jpg", out)
    }
}
