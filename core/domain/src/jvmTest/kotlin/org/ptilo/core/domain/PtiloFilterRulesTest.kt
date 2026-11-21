package org.ptilo.core.domain

import org.ptilo.core.domain.BookmarkSettings
import org.ptilo.core.domain.BrowsingSettings
import org.ptilo.core.domain.NovelReaderSettings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto

class PtiloFilterRulesTest {

    // ─────────────────────────────────────────────────────────────────────────
    // 1. 小说字数与标签长度过滤规则测试
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    fun testRejectsByTextLength() {
        // textLength <= 0 视为拿不到字数，一律放行
        assertFalse(PtiloNovelFilterRules.rejectsByTextLength(0, 1000, 5000))
        assertFalse(PtiloNovelFilterRules.rejectsByTextLength(-1, 1000, 5000))

        // 仅设 minLength
        assertTrue(PtiloNovelFilterRules.rejectsByTextLength(500, 1000, 0))
        assertFalse(PtiloNovelFilterRules.rejectsByTextLength(1000, 1000, 0))
        assertFalse(PtiloNovelFilterRules.rejectsByTextLength(1500, 1000, 0))

        // 仅设 maxLength
        assertTrue(PtiloNovelFilterRules.rejectsByTextLength(5001, 0, 5000))
        assertFalse(PtiloNovelFilterRules.rejectsByTextLength(5000, 0, 5000))
        assertFalse(PtiloNovelFilterRules.rejectsByTextLength(2000, 0, 5000))

        // 同时设 minLength 与 maxLength
        assertTrue(PtiloNovelFilterRules.rejectsByTextLength(500, 1000, 5000))
        assertTrue(PtiloNovelFilterRules.rejectsByTextLength(6000, 1000, 5000))
        assertFalse(PtiloNovelFilterRules.rejectsByTextLength(2500, 1000, 5000))

        // 阈值 <= 0 表示未启用
        assertFalse(PtiloNovelFilterRules.rejectsByTextLength(99999, 0, 0))
        assertFalse(PtiloNovelFilterRules.rejectsByTextLength(10, -5, -1))
    }

    @Test
    fun testTagNameTooLong() {
        // maxTagNameLength <= 0 表示未启用
        assertFalse(PtiloNovelFilterRules.tagNameTooLong("超长标签超长标签超长标签", 0))
        assertFalse(PtiloNovelFilterRules.tagNameTooLong("超长标签", -1))
        assertFalse(PtiloNovelFilterRules.tagNameTooLong(null, 10))

        // 正常标签
        assertFalse(PtiloNovelFilterRules.tagNameTooLong("东方Project", 10))
        // 超过上限的标签
        assertTrue(PtiloNovelFilterRules.tagNameTooLong("加微看全部未删减全集主页有惊喜", 10))
    }

    @Test
    fun testJudgeNovelSpam() {
        val settings = PtiloSettings(
            novelReader = NovelReaderSettings(
                novelFilterMinTextLength = 1000,
                novelFilterMaxTextLength = 50000,
                novelFilterMaxTagNameLength = 15,
            ),
        )

        val normalNovel = PixivNovel(
            id = 1L,
            title = "正常小说作品",
            textLength = 5000,
            tags = listOf(PixivTag("原创"), PixivTag("奇幻"))
        )
        assertFalse(PtiloNovelFilterRules.judgeNovelSpam(normalNovel, settings))

        // 字数过短广告小说
        val shortSpamNovel = PixivNovel(
            id = 2L,
            title = "引流广告",
            textLength = 200,
            tags = listOf(PixivTag("小说"))
        )
        assertTrue(PtiloNovelFilterRules.judgeNovelSpam(shortSpamNovel, settings))

        // 字数过长超出上限
        val hugeNovel = PixivNovel(
            id = 3L,
            title = "超长小说",
            textLength = 100000,
            tags = listOf(PixivTag("长篇"))
        )
        assertTrue(PtiloNovelFilterRules.judgeNovelSpam(hugeNovel, settings))

        // 标签塞入引流长文案（> 15字）
        val longTagNovel = PixivNovel(
            id = 4L,
            title = "挂羊头卖狗肉",
            textLength = 3000,
            tags = listOf(PixivTag("正经小说"), PixivTag("加微信xxx免费领全套小说漫画资源福利"))
        )
        assertTrue(PtiloNovelFilterRules.judgeNovelSpam(longTagNovel, settings))

        // textLength = 0 放行
        val unknownLengthNovel = PixivNovel(
            id = 5L,
            title = "未知长度小说",
            textLength = 0,
            tags = listOf(PixivTag("正经小说"))
        )
        assertFalse(PtiloNovelFilterRules.judgeNovelSpam(unknownLengthNovel, settings))

        // 列表过滤
        val filteredList = PtiloNovelFilterRules.filterNovels(
            listOf(normalNovel, shortSpamNovel, hugeNovel, longTagNovel, unknownLengthNovel),
            settings
        )
        assertEquals(listOf(normalNovel, unknownLengthNovel), filteredList)
    }

    @Test
    fun testJudgeNovelDtoSpam() {
        val settings = PtiloSettings(
            novelReader = NovelReaderSettings(
                novelFilterMinTextLength = 800,
                novelFilterMaxTextLength = 20000,
                novelFilterMaxTagNameLength = 12,
            ),
        )

        val validDto = NovelSummaryDto(
            id = 10L,
            title = "合法小说",
            authorId = 100L,
            authorName = "作者A",
            textLength = 1500,
            totalBookmarks = 10,
            isBookmarked = false,
            tags = listOf("短篇", "治愈")
        )
        val spamDto = NovelSummaryDto(
            id = 11L,
            title = "广告",
            authorId = 101L,
            authorName = "广告号",
            textLength = 50,
            totalBookmarks = 0,
            isBookmarked = false,
            tags = listOf("关注主页看更多精彩内容福利哦")
        )

        assertFalse(PtiloNovelFilterRules.judgeNovelSpam(validDto, settings))
        assertTrue(PtiloNovelFilterRules.judgeNovelSpam(spamDto, settings))
        assertEquals(listOf(validDto), PtiloNovelFilterRules.filterNovelDtos(listOf(validDto, spamDto), settings))
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 2. 评论过滤规则测试 (Shaft 域名/正则/多条件规则 + 纯表情 + 刷屏重复)
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    fun testCommentFilterDisabledByDefault() {
        val disabledSettings = PtiloSettings(bookmarks = BookmarkSettings(filterComment = false))
        val spamComment = "加微看福利VX: abcdef123"

        // 未开启 filterComment 设置时，一律不拦截
        assertFalse(
            PtiloCommentFilterRules.shouldFilterComment(
                commentText = spamComment,
                settings = disabledSettings,
                filterEmojiOnly = true,
                filterRepetitive = true
            )
        )
    }

    @Test
    fun testCommentSpamRuleDomainMatch() {
        val enabledSettings = PtiloSettings(bookmarks = BookmarkSettings(filterComment = true))

        // 规则 0: 域名过滤（52m.site, discord.gg, 7mm.live 等）
        assertTrue(PtiloCommentFilterRules.judgeText("福利地址：http://52m.site/download"))
        assertTrue(PtiloCommentFilterRules.judgeText("https://sub.52m.site?ref=123"))
        assertTrue(PtiloCommentFilterRules.judgeText("点击加入 discord.gg/abcdef"))
        assertTrue(PtiloCommentFilterRules.judgeText("免费资源访问 7mm.live 观看"))

        assertTrue(
            PtiloCommentFilterRules.shouldFilterComment(
                commentText = "点击查看更多: http://52m.tech",
                settings = enabledSettings
            )
        )
    }

    @Test
    fun testCommentSpamRuleRegexAndListAllMatch() {
        val enabledSettings = PtiloSettings(bookmarks = BookmarkSettings(filterComment = true))

        // 规则 1: 单条正则匹配 (Telegram 频道, 约炮关键字, 刷单等)
        assertTrue(PtiloCommentFilterRules.judgeText("联系我们 t.me/free_resources"))
        assertTrue(PtiloCommentFilterRules.judgeText("同城上门服务电话1234567"))
        assertTrue(PtiloCommentFilterRules.judgeText("加Q群: 9876543 获取福利"))
        assertTrue(PtiloCommentFilterRules.judgeText("兼职代刷单日结加qq 123456"))

        // 规则 2: 多条件匹配 (微信+账号, 企鹅+号码, 资源+主页引导)
        assertTrue(PtiloCommentFilterRules.judgeText("加微信 vx: super_vip_666 领取"))
        assertTrue(PtiloCommentFilterRules.judgeText("加V: user123456"))
        assertTrue(PtiloCommentFilterRules.judgeText("企鹅联系 123456789"))
        assertTrue(PtiloCommentFilterRules.judgeText("海量福利片源，请看主页简介！"))

        // 正常评论不该被误伤
        assertFalse(PtiloCommentFilterRules.judgeText("画得太好了！光影处理很绝"))
        assertFalse(PtiloCommentFilterRules.judgeText("Great artwork! I really love the colors and composition."))
        assertFalse(PtiloCommentFilterRules.judgeText("好期待下一话的剧情更新！"))

        assertFalse(
            PtiloCommentFilterRules.shouldFilterComment(
                commentText = "画师大大加油，非常喜欢这个角色！",
                settings = enabledSettings
            )
        )
    }

    @Test
    fun testEmojiOnlyCommentFiltering() {
        val enabledSettings = PtiloSettings(bookmarks = BookmarkSettings(filterComment = true))

        // 纯 Unicode 表情
        assertTrue(PtiloCommentFilterRules.isEmojiOnlyComment("😀😍🎉👍"))
        assertTrue(PtiloCommentFilterRules.isEmojiOnlyComment("❤️❤️❤️"))
        assertTrue(PtiloCommentFilterRules.isEmojiOnlyComment("  👏 👏 👏  "))

        // Pixiv 贴纸格式 (smile), (heart)
        assertTrue(PtiloCommentFilterRules.isEmojiOnlyComment("(smile)(heart)"))
        assertTrue(PtiloCommentFilterRules.isEmojiOnlyComment("(heart)  (love)  "))

        // 纯标点符号
        assertTrue(PtiloCommentFilterRules.isEmojiOnlyComment("......"))
        assertTrue(PtiloCommentFilterRules.isEmojiOnlyComment("！？！？"))

        // 含有真实文字内容的评论绝不误伤
        assertFalse(PtiloCommentFilterRules.isEmojiOnlyComment("好看！❤️❤️❤️"))
        assertFalse(PtiloCommentFilterRules.isEmojiOnlyComment("(heart) 太喜欢了"))
        assertFalse(PtiloCommentFilterRules.isEmojiOnlyComment("Awesome art! 🎉"))

        // shouldFilterComment 开启 filterEmojiOnly
        assertTrue(
            PtiloCommentFilterRules.shouldFilterComment(
                commentText = "❤️❤️❤️",
                settings = enabledSettings,
                filterEmojiOnly = true
            )
        )
        assertFalse(
            PtiloCommentFilterRules.shouldFilterComment(
                commentText = "❤️❤️❤️",
                settings = enabledSettings,
                filterEmojiOnly = false
            )
        )
    }

    @Test
    fun testRepetitiveCommentFiltering() {
        val enabledSettings = PtiloSettings(bookmarks = BookmarkSettings(filterComment = true))

        // 字符连续重复 8 次以上
        assertTrue(PtiloCommentFilterRules.isRepetitiveComment("aaaaaaaaaa"))
        assertTrue(PtiloCommentFilterRules.isRepetitiveComment("草草草草草草草草草"))
        assertTrue(PtiloCommentFilterRules.isRepetitiveComment("!!!!!!!!!!!!!!!!"))

        // 刷屏低多样性字符 (长度 >= 15 且种类占比 < 0.2)
        assertTrue(PtiloCommentFilterRules.isRepetitiveComment("牛哇牛哇牛哇牛哇牛哇牛哇牛哇牛哇"))
        assertTrue(PtiloCommentFilterRules.isRepetitiveComment("哈哈哈哈哈哈哈哈哈哈哈哈哈哈哈哈"))

        // 正常长文案绝不误伤
        assertFalse(PtiloCommentFilterRules.isRepetitiveComment("这次的背景和光影细节真的让人眼前一亮，非常期待下一作！"))

        assertTrue(
            PtiloCommentFilterRules.shouldFilterComment(
                commentText = "6666666666",
                settings = enabledSettings,
                filterRepetitive = true
            )
        )
    }

    @Test
    fun testFilterCommentsBatch() {
        val enabledSettings = PtiloSettings(bookmarks = BookmarkSettings(filterComment = true))
        val comments = listOf(
            IllustCommentDto(id = 1L, comment = "太好看了！", date = "2026-11-20", userId = 10L, userName = "U1"),
            IllustCommentDto(id = 2L, comment = "福利网址 7mm.live 查看", date = "2026-11-20", userId = 11L, userName = "U2"),
            IllustCommentDto(id = 3L, comment = "❤️❤️❤️", date = "2026-11-20", userId = 12L, userName = "U3"),
            IllustCommentDto(id = 4L, comment = "加微信看原图 vx: badspam123", date = "2026-11-20", userId = 13L, userName = "U4"),
            IllustCommentDto(id = 5L, comment = "爱了爱了，期待更新 (heart)", date = "2026-11-20", userId = 14L, userName = "U5")
        )

        val filtered = PtiloCommentFilterRules.filterComments(
            comments = comments,
            settings = enabledSettings,
            filterEmojiOnly = true,
            filterRepetitive = true
        )
        // 只有 #1 和 #5 放行
        assertEquals(2, filtered.size)
        assertEquals(1L, filtered[0].id)
        assertEquals(5L, filtered[1].id)
    }

    // ─────────────────────────────────────────────────────────────────────────
    // 3. AI 插画与小说规则测试 (deleteAIIllust, aiBlockStrength, aiTag, 豁免作者)
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    fun testBuiltinAndCustomAiTags() {
        // 内置标签精确小写匹配
        assertTrue(PtiloAiTagRules.isBuiltinTag("ai生成"))
        assertTrue(PtiloAiTagRules.isBuiltinTag("  NovelAI  "))
        assertTrue(PtiloAiTagRules.isBuiltinTag("STABLEDIFFUSION"))
        assertFalse(PtiloAiTagRules.isBuiltinTag("aikatsu")) // 误伤避免

        // 自定义标签
        val customTags = listOf("midjourney", "flux")
        assertTrue(PtiloAiTagRules.isAiTag("Midjourney", customTags = customTags))
        assertTrue(PtiloAiTagRules.isAiTag("flux", customTags = customTags))
        assertFalse(PtiloAiTagRules.isAiTag("dall-e", customTags = customTags))

        // 禁用内置标签
        val disabledTags = listOf("novelai")
        assertFalse(PtiloAiTagRules.isAiTag("novelai", disabledTags = disabledTags))
        assertTrue(PtiloAiTagRules.isAiTag("stablediffusion", disabledTags = disabledTags))

        // hasEnabledRule
        assertTrue(PtiloAiTagRules.hasEnabledRule())
        // 全部内置禁用且无自定义
        val allBuiltinDisabled = PtiloAiTagRules.builtinTags
        assertFalse(PtiloAiTagRules.hasEnabledRule(disabledTags = allBuiltinDisabled))
        // 全部内置禁用但有自定义
        assertTrue(PtiloAiTagRules.hasEnabledRule(disabledTags = allBuiltinDisabled, customTags = listOf("flux")))
    }

    @Test
    fun testIsAiWorkDetection() {
        // 官方标记直接命中
        val officialAiIllust = PixivIllust(id = 1L, illustAiType = 2, tags = listOf(PixivTag("原创")))
        assertTrue(PtiloAiTagRules.isAiWork(officialAiIllust, PtiloSettings()))

        // 官方未标记，但标签命中内置 AI 标签
        val taggedAiIllust = PixivIllust(id = 2L, illustAiType = 0, tags = listOf(PixivTag("风景"), PixivTag("ai生成")))
        assertTrue(PtiloAiTagRules.isAiWork(taggedAiIllust, PtiloSettings()))

        // 官方未标记，标签命中用户自定义 AI 标签
        val customTaggedIllust = PixivIllust(id = 3L, illustAiType = 0, tags = listOf(PixivTag("flux")))
        val customSettings = PtiloSettings(browsing = BrowsingSettings(aiTagUserTags = listOf("flux")))
        assertTrue(PtiloAiTagRules.isAiWork(customTaggedIllust, customSettings))

        // 纯人类作品
        val humanIllust = PixivIllust(id = 4L, illustAiType = 1, tags = listOf(PixivTag("手绘"), PixivTag("原创")))
        assertFalse(PtiloAiTagRules.isAiWork(humanIllust, customSettings))

        // 小说标签 AI 判定
        val aiNovel = PixivNovel(id = 5L, tags = listOf(PixivTag("NovelAI")))
        assertTrue(PtiloAiTagRules.isAiWork(aiNovel, PtiloSettings()))
    }

    @Test
    fun testAiAuthorExemptionRules() {
        // 白名单豁免
        assertTrue(
            PtiloAiTagRules.isAiExemptAuthor(
                userId = 100L,
                exemptAuthorIds = listOf(100L, 200L),
                disabledAuthorIds = emptyList()
            )
        )

        // 临时停用的作者不享受豁免
        assertFalse(
            PtiloAiTagRules.isAiExemptAuthor(
                userId = 200L,
                exemptAuthorIds = listOf(100L, 200L),
                disabledAuthorIds = listOf(200L)
            )
        )

        // 自动豁免关注作者 (aiBlockExemptFollowedAuthors)
        assertTrue(
            PtiloAiTagRules.isAiExemptAuthor(
                userId = 300L,
                isFollowed = true,
                exemptFollowedAuthors = true
            )
        )
        // 关注了但关闭了自动豁免设置
        assertFalse(
            PtiloAiTagRules.isAiExemptAuthor(
                userId = 300L,
                isFollowed = true,
                exemptFollowedAuthors = false
            )
        )
        // 开启了自动豁免设置但未关注该作者
        assertFalse(
            PtiloAiTagRules.isAiExemptAuthor(
                userId = 400L,
                isFollowed = false,
                exemptFollowedAuthors = true
            )
        )
    }

    @Test
    fun testDeleteAiIllustToggleAndBlockStrength() {
        val exemptFollowedSettings = PtiloSettings(
            browsing = BrowsingSettings(
                deleteAIIllust = true,
                aiBlockStrength = PtiloAiTagRules.AI_BLOCK_STRENGTH_HIDE,
                aiBlockExemptFollowedAuthors = true,
            ),
        )
        val aiIllust = PixivIllust(
            id = 10L,
            illustAiType = 2,
            user = PixivUser(id = 500L, isFollowed = false)
        )

        // deleteAIIllust = true, strength = 0 (HIDE) -> 剔除
        assertEquals(
            PtiloAiTagRules.AiFilterAction.HIDE,
            PtiloAiTagRules.evaluateIllustAi(aiIllust, exemptFollowedSettings)
        )
        assertTrue(PtiloAiTagRules.shouldFilterIllustByAi(aiIllust, exemptFollowedSettings))

        // deleteAIIllust = false -> 放行
        val offSettings = exemptFollowedSettings.copy(browsing = exemptFollowedSettings.browsing.copy(deleteAIIllust = false))
        assertEquals(
            PtiloAiTagRules.AiFilterAction.NONE,
            PtiloAiTagRules.evaluateIllustAi(aiIllust, offSettings)
        )
        assertFalse(PtiloAiTagRules.shouldFilterIllustByAi(aiIllust, offSettings))

        // aiBlockStrength = 1 (BLUR) -> 模糊打码保留在列表中，不被完全过滤
        val blurSettings = exemptFollowedSettings.copy(
            browsing = exemptFollowedSettings.browsing.copy(aiBlockStrength = PtiloAiTagRules.AI_BLOCK_STRENGTH_BLUR),
        )
        assertEquals(
            PtiloAiTagRules.AiFilterAction.BLUR,
            PtiloAiTagRules.evaluateIllustAi(aiIllust, blurSettings)
        )
        // 强度为模糊时不从列表剔除（shouldFilterIllustByAi 返回 false）
        assertFalse(PtiloAiTagRules.shouldFilterIllustByAi(aiIllust, blurSettings))
        // 但底层的 shouldBlurAi 判定为 true
        assertTrue(
            PtiloAiTagRules.shouldBlurAi(
                excludeAi = true,
                isAiWork = true,
                isExemptAuthor = false,
                aiBlockStrength = PtiloAiTagRules.AI_BLOCK_STRENGTH_BLUR
            )
        )
        assertFalse(
            PtiloAiTagRules.shouldHideAi(
                excludeAi = true,
                isAiWork = true,
                isExemptAuthor = false,
                aiBlockStrength = PtiloAiTagRules.AI_BLOCK_STRENGTH_BLUR
            )
        )

        // 关注作者被自动豁免 -> 放行
        val followedAiIllust = aiIllust.copy(user = PixivUser(id = 501L, isFollowed = true))
        assertEquals(
            PtiloAiTagRules.AiFilterAction.NONE,
            PtiloAiTagRules.evaluateIllustAi(followedAiIllust, exemptFollowedSettings)
        )
        assertFalse(PtiloAiTagRules.shouldFilterIllustByAi(followedAiIllust, exemptFollowedSettings))
    }

    @Test
    fun testNovelAiFilterEvaluation() {
        val settings = PtiloSettings(
            browsing = BrowsingSettings(
                deleteAIIllust = true,
                aiBlockStrength = PtiloAiTagRules.AI_BLOCK_STRENGTH_HIDE,
                aiBlockExemptAuthorIds = listOf(777L),
            ),
        )

        val aiNovel = PixivNovel(
            id = 20L,
            user = PixivUser(id = 888L),
            tags = listOf(PixivTag("AI生成作品"))
        )
        assertTrue(PtiloAiTagRules.shouldFilterNovelByAi(aiNovel, settings))

        // 白名单作者豁免
        val exemptNovel = PixivNovel(
            id = 21L,
            user = PixivUser(id = 777L),
            tags = listOf(PixivTag("AI生成作品"))
        )
        assertFalse(PtiloAiTagRules.shouldFilterNovelByAi(exemptNovel, settings))

        // DTO 评估
        val aiDto = NovelSummaryDto(
            id = 22L,
            title = "AI小剧场",
            authorId = 888L,
            authorName = "作者B",
            textLength = 2000,
            totalBookmarks = 5,
            isBookmarked = false,
            tags = listOf("novelai")
        )
        assertTrue(PtiloAiTagRules.shouldFilterNovelDtoByAi(aiDto, settings))
    }
}
