package org.ptilo.infrastructure.network.shaft

import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.contracts.PinnedContentDto
import org.ptilo.core.contracts.SynonymGroupDto
import org.ptilo.core.contracts.SynonymTagDto
import org.ptilo.core.contracts.SynonymTargetDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.PtiloSettings
import java.nio.file.Files

class ShaftCommunityAndFanboxAdapterTest {

    private class FakeAccountRepo(private var active: AccountSession) : AccountRepository {
        private val items = mutableListOf(active)
        override fun getActiveAccount(): AccountSession? = active
        override fun getAllAccounts(): List<AccountSession> = items.toList()
        override fun saveAndActivate(account: AccountSession) {
            items.removeAll { it.userId == account.userId }
            items.add(account)
            active = account
        }
        override fun switchAccount(userId: Long): Boolean {
            val found = items.firstOrNull { it.userId == userId } ?: return false
            active = found
            return true
        }
        override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) = Unit
        override fun removeAccount(userId: Long): Boolean = items.removeAll { it.userId == userId }
    }

    private fun sampleSession() = AccountSession(
        userId = 9001L,
        userName = "Ptilopsis",
        userAccount = "ptilo_user",
        avatarUrl = "https://example.invalid/a.jpg",
        accessToken = "tok_access_1",
        refreshToken = "tok_refresh_1",
        expiresAt = System.currentTimeMillis() + 3_600_000L,
        isPremium = true,
        isActive = true
    )

    @Test
    fun communityAdapterHandlesArtlistsCorpusNana7miReferralPlazaChatAndBackup() = runBlocking {
        val tmp = Files.createTempDirectory("ptilo_comm_test").toFile()
        val server = MockWebServer()
        server.start()
        try {
            val base = server.url("/").toString()
            val repo = FakeAccountRepo(sampleSession())
            val adapter = ShaftCommunityAdapter(
                accountRepository = repo,
                localStoreDir = tmp,
                defaultBaseUrl = base,
                defaultEventsBaseUrl = base
            )
            val settings = PtiloSettings()

            // 1. Artlists
            server.enqueue(
                MockResponse().setBody(
                    """{"items":[{"id":10,"uid":9001,"name":"Favs","description":"Desc","ownerName":"Ptilopsis","workCount":3,"saveCount":5,"saved":true}],"nextBefore":9}"""
                )
            )
            val artlists = adapter.getArtlists(settings)
            assertEquals(1, artlists.items.size)
            assertEquals("Favs", artlists.items.first().name)
            assertEquals(9L, artlists.nextBefore)

            // 2. Corpus tags
            server.enqueue(MockResponse().setBody("""{"tags":[{"name":"オリジナル","count":120,"preview":["https://example.invalid/1.jpg"]}]}"""))
            val corpusTags = adapter.getCorpusTags(settings)
            assertEquals("オリジナル", corpusTags.first().name)
            assertEquals(120, corpusTags.first().count)

            // 3. Nana7mi usage (quota + translate quota)
            server.enqueue(
                MockResponse().setBody(
                    """{"uid":9001,"serverTime":1700000000000,"plan":{"key":"pro","label":"Pro","multiplier":5},"quotas":[{"key":"session","scope":"uid_5h","windowHours":5,"used":1.2,"max":50,"remaining":48.8}]}"""
                )
            )
            server.enqueue(
                MockResponse().setBody(
                    """{"uid":9001,"enabled":true,"quotas":[{"key":"session","scope":"tr_5h","windowHours":5,"used":200,"max":10000,"remaining":9800}]}"""
                )
            )
            val usage = adapter.getNana7miUsage(settings, 9001L)
            assertEquals("pro", usage.planKey)
            assertTrue(usage.translateEnabled)
            assertEquals(1, usage.quotas.size)

            // 4. Referral state
            server.enqueue(
                MockResponse().setBody(
                    """{"uid":9001,"enabled":true,"code":"ABC12345","effective":2,"tasks":[{"key":"invite","status":"ready","progress":2,"target":2,"plan":"pro","days":7}],"rewards":[{"id":77,"task":"invite","plan":"pro","days":7}]}"""
                )
            )
            val referral = adapter.getReferralPlan(settings)
            assertTrue(referral.enabled)
            assertEquals("ABC12345", referral.code)
            assertEquals(1, referral.cards.size)

            // 5. Plaza feed
            server.enqueue(
                MockResponse().setBody(
                    """{"items":[{"id":301,"uid":9001,"displayName":"Ptilopsis","title":"Hello","text":"World","createdAt":1000,"likeCount":4,"replyCount":1,"liked":false,"images":[]}],"nextBefore":300}"""
                )
            )
            val plaza = adapter.getPlazaPosts(settings)
            assertEquals("Hello", plaza.items.first().title)
            assertEquals("300", plaza.nextCursor)

            // 6. Chat messages
            server.enqueue(
                MockResponse().setBody(
                    """{"room":"global","limit":50,"items":[{"id":55,"uid":9001,"client_msg_id":"c1","display_name":"Ptilopsis","text":"Hi","ts":2000}]}"""
                )
            )
            val msgs = adapter.getChatMessages(settings, "global")
            assertEquals("Hi", msgs.first().text)

            // 7. Email restore
            server.enqueue(
                MockResponse().setBody(
                    """{"uid":9001,"updatedAt":5000,"account":{"access_token":"new_acc","refresh_token":"new_ref","expires_in":3600,"user":{"id":9001,"name":"Ptilopsis","account":"ptilo_user","is_premium":true}}}"""
                )
            )
            val restored = adapter.restoreAccountFromEmail(settings, "a@b.com", "123456").getOrThrow()
            assertEquals("new_acc", restored.accessToken)
            assertTrue(restored.isPremium)

            // 8. Local Synonyms (with upstream SynonymMatcher) & Pinned Content
            adapter.syncSynonyms(
                settings,
                listOf(
                    SynonymGroupDto(
                        target = SynonymTargetDto(id = 1L, name = "ブルーアーカイブ"),
                        synonyms = listOf(SynonymTagDto(id = 1L, targetId = 1L, name = "蔚蓝档案"))
                    )
                )
            )
            val matched = adapter.searchSynonyms(settings, "蔚蓝档案")
            assertEquals(1, matched.size)
            assertEquals("ブルーアーカイブ", matched.first().target.name)

            adapter.savePinnedContent(settings, PinnedContentDto(kind = "tag", id = "t1", title = "风景"))
            assertEquals(1, adapter.getPinnedContent(settings, "tag").size)
            assertTrue(adapter.removePinnedContent(settings, "tag", "t1"))
            assertTrue(adapter.getPinnedContent(settings, "tag").isEmpty())

            // 9. AES-256-GCM Device Transfer round-trip & wrong-code rejection
            val code = adapter.createDeviceTransferCode(settings, 9001L)
            assertEquals(8, code.length)
            val payload = adapter.exportDeviceTransferPayload(settings, 9001L, code)
            val imported = adapter.importDeviceTransferPayload(settings, code, payload).getOrThrow()
            assertEquals(9001L, imported.userId)
            assertEquals("tok_refresh_1", imported.refreshToken)
            assertFalse(adapter.importDeviceTransferPayload(settings, "WRONG999", payload).isSuccess)
        } finally {
            server.shutdown()
            tmp.deleteRecursively()
        }
    }

    @Test
    fun fanboxAdapterParsesHomePostsDetailCommentsPlansAndSendsOriginHeader() = runBlocking {
        val server = MockWebServer()
        server.start()
        try {
            val adapter = ShaftFanboxAdapter(
                cookieProvider = { "FANBOXSESSID=test_cookie" },
                baseUrl = server.url("/").toString(),
                originHeader = "https://example.invalid"
            )
            val settings = PtiloSettings()

            server.enqueue(
                MockResponse().setBody(
                    """{"body":{"items":[{"id":"p1","title":"Sketch","creatorId":"alice","feeRequired":500,"likeCount":12,"commentCount":2,"isRestricted":false,"hasAdultContent":false,"cover":{"type":"cover_image","url":"https://example.invalid/c.jpg"},"user":{"userId":"10","name":"Alice","iconUrl":"https://example.invalid/i.jpg"}}],"nextUrl":"https://example.invalid/next?maxId=1"}}"""
                )
            )
            val home = adapter.getFanboxHomePosts(settings, limit = 10)
            assertEquals(1, home.items.size)
            assertEquals("Sketch", home.items.first().title)
            val req = server.takeRequest()
            assertEquals("https://example.invalid", req.getHeader("Origin"))
            assertEquals("FANBOXSESSID=test_cookie", req.getHeader("Cookie"))

            server.enqueue(
                MockResponse().setBody(
                    """{"body":{"post":{"id":"p1","title":"Sketch","creatorId":"alice","type":"article","body":{"blocks":[{"type":"p","text":"Hello"},{"type":"image","imageId":"img1"}],"imageMap":{"img1":{"id":"img1","originalUrl":"https://example.invalid/orig.png","thumbnailUrl":"https://example.invalid/thumb.png"}}}}}}"""
                )
            )
            val detail = adapter.getFanboxPostDetail(settings, "p1")
            assertNotNull(detail)
            assertEquals(2, detail!!.blocks.size)
            assertEquals("https://example.invalid/orig.png", detail.blocks[1].imageUrl)

            server.enqueue(
                MockResponse().setBody(
                    """{"body":{"plans":[{"id":"pl1","title":"Coffee","fee":500,"description":"Support","creatorId":"alice","hasAdultContent":false}]}}"""
                )
            )
            val plans = adapter.getFanboxCreatorPlans(settings, "alice")
            assertEquals(1, plans.size)
            assertEquals(500, plans.first().fee)
        } finally {
            server.shutdown()
        }
    }
}
