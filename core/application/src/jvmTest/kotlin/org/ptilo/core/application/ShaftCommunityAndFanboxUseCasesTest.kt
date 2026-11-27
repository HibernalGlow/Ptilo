package org.ptilo.core.application

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.core.contracts.ArtlistCreateRequestDto
import org.ptilo.core.contracts.ArtlistDto
import org.ptilo.core.contracts.FanboxCreatorDto
import org.ptilo.core.contracts.FanboxPostDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.FanboxGateway
import org.ptilo.core.domain.PagedItems
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.ShaftCommunityGateway

class ShaftCommunityAndFanboxUseCasesTest {

    private class MemAccountRepo(private var active: AccountSession? = null) : AccountRepository {
        val saved = mutableListOf<AccountSession>()
        override fun getActiveAccount(): AccountSession? = active
        override fun getAllAccounts(): List<AccountSession> = saved.toList()
        override fun saveAndActivate(account: AccountSession) {
            saved.removeAll { it.userId == account.userId }
            saved.add(account)
            active = account
        }
        override fun switchAccount(userId: Long): Boolean {
            val found = saved.firstOrNull { it.userId == userId } ?: return false
            active = found
            return true
        }
        override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) = Unit
        override fun removeAccount(userId: Long): Boolean = saved.removeAll { it.userId == userId }
    }

    private class MemSettingsRepo(private var settings: PtiloSettings = PtiloSettings()) : SettingsRepository {
        override fun load(): PtiloSettings = settings
        override fun save(settings: PtiloSettings) { this.settings = settings }
    }

    @Test
    fun communityUseCasesValidateInputsAndPersistRestoredAccount() = runBlocking {
        val accountRepo = MemAccountRepo(
            AccountSession(100L, "Alice", "alice", "", "acc", "ref", 9999999999L, isActive = true)
        )
        val restoredSession = AccountSession(200L, "Bob", "bob", "", "acc2", "ref2", 9999999999L, isActive = true)
        val gateway = object : ShaftCommunityGateway {
            override suspend fun createArtlist(settings: PtiloSettings, request: ArtlistCreateRequestDto) =
                ArtlistDto(id = 1L, uid = 100L, name = request.name)

            override suspend fun restoreAccountFromEmail(settings: PtiloSettings, email: String, code: String) =
                Result.success(restoredSession)
        }
        val useCases = ShaftCommunityUseCases(gateway, accountRepo, MemSettingsRepo())

        assertFalse(useCases.createArtlist(ArtlistCreateRequestDto(name = "  ")).ok)
        val created = useCases.createArtlist(ArtlistCreateRequestDto(name = "MyList"))
        assertTrue(created.ok)
        assertEquals("MyList", created.data?.name)

        val restored = useCases.restoreAccountFromEmail("bob@example.com", "654321")
        assertTrue(restored.ok)
        assertEquals(200L, accountRepo.getActiveAccount()?.userId)
    }

    @Test
    fun fanboxUseCasesReturnCreatorAndHomePosts() = runBlocking {
        val gateway = object : FanboxGateway {
            override suspend fun getFanboxCreator(settings: PtiloSettings, creatorId: String) =
                FanboxCreatorDto(creatorId = creatorId, name = "Creator $creatorId")

            override suspend fun getFanboxHomePosts(settings: PtiloSettings, limit: Int, cursor: String?) =
                PagedItems(listOf(FanboxPostDto(id = "p1", title = "Post 1", creatorId = "c1")), nextCursor = "next")
        }
        val useCases = FanboxUseCases(gateway, MemSettingsRepo())
        assertFalse(useCases.getCreator(" ").ok)
        val creator = useCases.getCreator("alice")
        assertTrue(creator.ok)
        assertEquals("Creator alice", creator.data?.name)

        val posts = useCases.getHomePosts()
        assertTrue(posts.ok)
        assertEquals(1, posts.data?.items?.size)
        assertEquals("next", posts.data?.nextCursor)
    }
}
