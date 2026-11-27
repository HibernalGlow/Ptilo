package org.ptilo.core.application

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.contracts.CommentPageDto
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustLikerDto
import org.ptilo.core.contracts.ReportSubmitResultDto
import org.ptilo.core.contracts.ReportTargetType
import org.ptilo.core.contracts.UserWorkTagDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PixivExtendedGateway
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SettingsRepository

class PixivExtendedUseCasesTest {

    private class FakeAccountRepo(private var active: AccountSession? = null) : AccountRepository {
        override fun getAllAccounts(): List<AccountSession> = listOfNotNull(active)
        override fun getActiveAccount(): AccountSession? = active
        override fun saveAndActivate(account: AccountSession) { active = account }
        override fun switchAccount(userId: Long): Boolean = active?.userId == userId
        override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) {}
        override fun removeAccount(userId: Long): Boolean = false
    }

    private class FakeSettingsRepo(private var settings: PtiloSettings = PtiloSettings()) : SettingsRepository {
        override fun load(): PtiloSettings = settings
        override fun save(settings: PtiloSettings) { this.settings = settings }
    }

    private val fakeGateway = object : PixivExtendedGateway {
        override suspend fun getUserWorkTags(settings: PtiloSettings, userId: Long, category: String) =
            listOf(UserWorkTagDto("オリジナル", "原创", count = 18))

        override suspend fun getIllustLikers(settings: PtiloSettings, illustId: Long, cursor: String?) =
            PagedItems(listOf(IllustLikerDto(101L, "LikerA", "liker_a")), nextCursor = null)

        override suspend fun getIllustCommentsV3(settings: PtiloSettings, illustId: Long, cursor: String?) =
            CommentPageDto(
                comments = listOf(IllustCommentDto(1L, "hello", "2026-11-26", 10L, "Bob", hasReplies = true))
            )

        override suspend fun postIllustCommentRich(
            settings: PtiloSettings,
            illustId: Long,
            comment: String,
            parentCommentId: Long?,
            stampId: Long?
        ) = IllustCommentDto(2L, comment, "2026-11-26", 42L, "Tester", parentCommentId = parentCommentId, stampId = stampId)

        override suspend fun postUserReport(settings: PtiloSettings, userId: Long, topicId: Int, description: String) =
            ReportSubmitResultDto(ReportTargetType.USER, userId, topicId, accepted = true, message = "ok")
    }

    @Test
    fun `getUserWorkTags and getIllustLikers succeed and validate invalid ids`() = runBlocking {
        val uc = PixivExtendedUseCases(fakeGateway, FakeAccountRepo(), FakeSettingsRepo())
        val bad = uc.getUserWorkTags(0L)
        assertFalse(bad.ok)
        assertEquals(ErrorCode.INVALID_ARGUMENT, bad.error?.code)

        val tags = uc.getUserWorkTags(99L)
        assertTrue(tags.ok)
        assertEquals("原创", tags.data?.first()?.displayName)

        val likers = uc.getIllustLikers(500L)
        assertTrue(likers.ok)
        assertEquals(101L, likers.data?.items?.first()?.userId)
    }

    @Test
    fun `postIllustCommentRich and submitUserReport require login`() = runBlocking {
        val loggedOut = PixivExtendedUseCases(fakeGateway, FakeAccountRepo(null), FakeSettingsRepo())
        assertEquals(ErrorCode.UNAUTHORIZED, loggedOut.postIllustCommentRich(1L, "hi").error?.code)
        assertEquals(ErrorCode.UNAUTHORIZED, loggedOut.submitUserReport(1L, 2, "spam").error?.code)

        val session = AccountSession(42L, "Tester", "tester", "", "tok", "ref", 0L, isPremium = false, isActive = true)
        val loggedIn = PixivExtendedUseCases(fakeGateway, FakeAccountRepo(session), FakeSettingsRepo())
        val posted = loggedIn.postIllustCommentRich(1L, "", parentCommentId = 10L, stampId = 301L)
        assertTrue(posted.ok)
        assertEquals(301L, posted.data?.stampId)

        val reported = loggedIn.submitUserReport(88L, 3, "abuse")
        assertTrue(reported.ok)
        assertTrue(reported.data?.accepted == true)
    }

    @Test
    fun `listDiscoverRankings filters R18 by default`() {
        val uc = PixivExtendedUseCases(fakeGateway, FakeAccountRepo(), FakeSettingsRepo())
        val sfw = uc.listDiscoverRankings(includeR18 = false)
        val all = uc.listDiscoverRankings(includeR18 = true)
        assertTrue(sfw.none { it.isR18 })
        assertTrue(all.size > sfw.size)
    }
}
