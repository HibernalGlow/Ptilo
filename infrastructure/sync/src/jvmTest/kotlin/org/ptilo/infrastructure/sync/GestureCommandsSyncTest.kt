package org.ptilo.infrastructure.sync

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.ptilo.core.domain.CloudSyncSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.SyncConflictPolicy
import java.io.File
import java.nio.file.Files

class GestureCommandsSyncTest {

    private class MemorySettingsRepository(initial: PtiloSettings) : SettingsRepository {
        private var current: PtiloSettings = initial
        override fun load(): PtiloSettings = current
        override fun save(settings: PtiloSettings) {
            current = settings
        }
    }

    private class MemoryGestureBridge(var currentJson: String?) : GestureCommandsSyncBridge {
        override fun capture(): String? = currentJson
        override fun apply(rawJson: String) {
            currentJson = rawJson
        }
    }

    @Test
    fun mergeRespectsPolicyAndTimestampForGestureCommandsJson() {
        val local = PtiloSyncEnvelope(
            exportedAt = 100L,
            gestureCommandsJson = """{"enabled":true,"source":"local"}""",
        )
        val remote = PtiloSyncEnvelope(
            exportedAt = 200L,
            gestureCommandsJson = """{"enabled":true,"source":"remote"}""",
        )

        val newerWins = PtiloSyncMergeEngine.merge(local, remote, SyncConflictPolicy.MERGE_THREE_WAY, nowMs = 300L)
        assertEquals(remote.gestureCommandsJson, newerWins.gestureCommandsJson)

        val preferLocal = PtiloSyncMergeEngine.merge(local, remote, SyncConflictPolicy.PREFER_LOCAL, nowMs = 300L)
        assertEquals(local.gestureCommandsJson, preferLocal.gestureCommandsJson)

        val preferRemote = PtiloSyncMergeEngine.merge(local, remote, SyncConflictPolicy.PREFER_REMOTE, nowMs = 300L)
        assertEquals(remote.gestureCommandsJson, preferRemote.gestureCommandsJson)

        val fallbackWhenRemoteNull = PtiloSyncMergeEngine.merge(
            local,
            remote.copy(gestureCommandsJson = null),
            SyncConflictPolicy.MERGE_THREE_WAY,
            nowMs = 300L,
        )
        assertEquals(local.gestureCommandsJson, fallbackWhenRemoteNull.gestureCommandsJson)
    }

    @Test
    fun coordinatorIncludesAndRestoresGestureCommandsOnlyWhenSettingsSyncEnabled() {
        val expectedJson = """{"enabled":true,"activationPreset":"ALT_LEFT_DRAG"}"""
        val sourceBridge = MemoryGestureBridge(expectedJson)
        val enabledSettings = PtiloSettings(sync = CloudSyncSettings(syncIncludeSettings = true))
        val disabledSettings = PtiloSettings(sync = CloudSyncSettings(syncIncludeSettings = false))

        val sourceCoordinator = PtiloSyncCoordinator(
            settingsRepository = MemorySettingsRepository(enabledSettings),
            gestureCommandsSyncBridge = sourceBridge,
        )

        val includedEnv = sourceCoordinator.buildLocalEnvelope(enabledSettings)
        assertEquals(expectedJson, includedEnv.gestureCommandsJson)

        val excludedEnv = sourceCoordinator.buildLocalEnvelope(disabledSettings)
        assertNull(excludedEnv.gestureCommandsJson)

        val targetBridge = MemoryGestureBridge(null)
        val targetCoordinator = PtiloSyncCoordinator(
            settingsRepository = MemorySettingsRepository(enabledSettings),
            gestureCommandsSyncBridge = targetBridge,
        )

        targetCoordinator.applyEnvelopeToLocal(includedEnv, disabledSettings)
        assertNull(targetBridge.currentJson)

        targetCoordinator.applyEnvelopeToLocal(includedEnv, enabledSettings)
        assertEquals(expectedJson, targetBridge.currentJson)
    }

    @Test
    fun zipBackupAndRestoreRoundTripsGestureCommandsJson() = runBlocking {
        val expectedJson = """{"enabled":true,"customTemplates":[{"id":"custom.1"}]}"""
        val settings = PtiloSettings(sync = CloudSyncSettings(syncIncludeSettings = true, syncIncludeDownloadsInZip = false))
        val tempDir = Files.createTempDirectory("ptilo-gesture-zip-test").toFile()
        val zipFile = File(tempDir, "backup.zip")

        try {
            val exporter = PtiloSyncCoordinator(
                settingsRepository = MemorySettingsRepository(settings),
                gestureCommandsSyncBridge = MemoryGestureBridge(expectedJson),
            )
            exporter.exportZip(zipFile, settings).getOrThrow()

            val restoredBridge = MemoryGestureBridge(null)
            val importer = PtiloSyncCoordinator(
                settingsRepository = MemorySettingsRepository(settings),
                gestureCommandsSyncBridge = restoredBridge,
            )
            importer.importZip(zipFile, settings).getOrThrow()

            assertEquals(expectedJson, restoredBridge.currentJson)
        } finally {
            tempDir.deleteRecursively()
        }
    }
}
