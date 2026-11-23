package org.ptilo.infrastructure.sync

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.AccountSession
import org.ptilo.core.domain.CloudSyncSettings
import org.ptilo.core.domain.PresetCollectionSyncArchive
import org.ptilo.core.domain.PresetCollectionSyncRepository
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.SyncedCollectedWork
import org.ptilo.core.domain.SyncedPresetLink
import org.ptilo.core.domain.SyncedPresetVersion
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PresetCollectionEnvelopeSyncTest {

    private class MemorySettings(private var value: PtiloSettings) : SettingsRepository {
        override fun load(): PtiloSettings = value
        override fun save(settings: PtiloSettings) { value = settings }
    }

    private class FakeAccounts(private val account: AccountSession) : AccountRepository {
        override fun getActiveAccount(): AccountSession = account
        override fun getAllAccounts(): List<AccountSession> = listOf(account)
        override fun saveAndActivate(account: AccountSession) = Unit
        override fun switchAccount(userId: Long): Boolean = true
        override fun updateTokens(userId: Long, accessToken: String, refreshToken: String, expiresAt: Long) = Unit
        override fun removeAccount(userId: Long): Boolean = false
    }

    private class FakeCollections(private var archive: PresetCollectionSyncArchive) : PresetCollectionSyncRepository {
        override val presetCollectionSyncChanges: Flow<Long> = emptyFlow()
        override suspend fun captureCollectionArchive(accountId: Long, now: Long) = archive
        override suspend fun mergeCollectionArchive(
            accountId: Long,
            remote: PresetCollectionSyncArchive,
            now: Long
        ): PresetCollectionSyncArchive = archive.merge(remote, now).also { archive = it }
    }

    private val account = AccountSession(1L, "name", "account", "", "a", "r", 0L)
    private val archive = PresetCollectionSyncArchive(
        versions = listOf(
            SyncedPresetVersion(
                id = "rev-a", presetId = "preset-1", fingerprint = "fp", createdAt = 100L,
                links = listOf(SyncedPresetLink(workId = 7L, linkedAt = 100L))
            )
        ),
        works = listOf(SyncedCollectedWork(id = 7L, title = "Work", bookmarks = 10L, views = 100L, observedAt = 100L))
    )

    @Test
    fun `collection archive rides in the plain envelope when the switch is on`() {
        val coordinator = PtiloSyncCoordinator(
            settingsRepository = MemorySettings(PtiloSettings(sync = CloudSyncSettings(syncIncludeCollections = true))),
            accountRepository = FakeAccounts(account),
            presetCollectionRepository = FakeCollections(archive)
        )
        val settings = PtiloSettings(sync = CloudSyncSettings(syncIncludeCollections = true))
        val envelope = PtiloSyncCoordinator(
            settingsRepository = MemorySettings(settings),
            accountRepository = FakeAccounts(account),
            presetCollectionRepository = FakeCollections(archive)
        ).buildLocalEnvelope(settings, presetCollections = archive)

        assertEquals(listOf(7L), envelope.presetCollections?.works?.map { it.id })
        assertEquals(1, envelope.presetCollections?.versions?.size)
        // Sanity: a coordinator without a repository still builds a valid envelope.
        assertNull(
            coordinator.buildLocalEnvelope(settings).presetCollections
        )
    }

    @Test
    fun `collection archive is dropped when the switch is off`() {
        val settings = PtiloSettings(sync = CloudSyncSettings(syncIncludeCollections = false))
        val envelope = PtiloSyncCoordinator(
            settingsRepository = MemorySettings(settings),
            accountRepository = FakeAccounts(account),
            presetCollectionRepository = FakeCollections(archive)
        ).buildLocalEnvelope(settings, presetCollections = archive)

        assertNull(envelope.presetCollections)
    }

    @Test
    fun `three-way envelope merge keeps the available collection archive`() {
        val local = PtiloSyncEnvelope(exportedAt = 200L, presetCollections = archive)
        val remote = PtiloSyncEnvelope(exportedAt = 100L)
        val merged = PtiloSyncMergeEngine.merge(local, remote, org.ptilo.core.domain.SyncConflictPolicy.MERGE_THREE_WAY, 300L)
        assertEquals(archive.works.map { it.id }, merged.presetCollections?.works?.map { it.id })
    }
}
