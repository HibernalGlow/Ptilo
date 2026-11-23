package org.ptilo.infrastructure.sync

import kotlinx.coroutines.runBlocking
import org.ptilo.core.domain.CloudSyncSettings
import org.ptilo.core.domain.PtiloExtensionSettings
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.PtiloWidgetBoardIds
import org.ptilo.core.domain.SettingsRepository
import org.ptilo.core.domain.SyncConflictPolicy
import org.ptilo.core.domain.WidgetBoardLayout
import org.ptilo.core.domain.WidgetPlacement
import org.ptilo.infrastructure.config.ShaftSettingsCompat
import org.ptilo.infrastructure.config.WidgetBoardJsonCodec
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WidgetBoardSyncTest {

    private class InMemorySettingsRepository(
        private var current: PtiloSettings
    ) : SettingsRepository {
        override fun load(): PtiloSettings = current
        override fun save(settings: PtiloSettings) {
            current = settings
        }
    }

    private fun board(vararg ids: String): WidgetBoardLayout =
        WidgetBoardLayout(ids.map { WidgetPlacement(id = it, cols = 2, rows = 1, visible = true) })

    @Test
    fun `three-way merge keeps edits to distinct widget boards without overwriting`() {
        val baseBoards = mapOf(
            PtiloWidgetBoardIds.ME to board("profile", "bookmarks"),
            PtiloWidgetBoardIds.DISCOVER to board("recommend", "ranking"),
            PtiloWidgetBoardIds.STATS to board("summary"),
            PtiloWidgetBoardIds.FOLLOWING_RECOMMENDED_ARTISTS to board("artist_rail")
        )
        val localMeEdited = board("bookmarks", "profile", "history")
        val remoteDiscoverEdited = board("ranking", "recommend", "r18")

        val base = PtiloSyncEnvelope(exportedAt = 1000L, widgetBoards = baseBoards)
        val local = PtiloSyncEnvelope(
            exportedAt = 2000L,
            widgetBoards = baseBoards + (PtiloWidgetBoardIds.ME to localMeEdited)
        )
        val remote = PtiloSyncEnvelope(
            exportedAt = 3000L,
            widgetBoards = baseBoards + (PtiloWidgetBoardIds.DISCOVER to remoteDiscoverEdited)
        )

        val merged = PtiloSyncMergeEngine.merge(
            local = local,
            remote = remote,
            policy = SyncConflictPolicy.MERGE_THREE_WAY,
            nowMs = 4000L,
            base = base
        )

        assertEquals(localMeEdited, merged.widgetBoards[PtiloWidgetBoardIds.ME])
        assertEquals(remoteDiscoverEdited, merged.widgetBoards[PtiloWidgetBoardIds.DISCOVER])
        assertEquals(baseBoards[PtiloWidgetBoardIds.STATS], merged.widgetBoards[PtiloWidgetBoardIds.STATS])
        assertEquals(
            baseBoards[PtiloWidgetBoardIds.FOLLOWING_RECOMMENDED_ARTISTS],
            merged.widgetBoards[PtiloWidgetBoardIds.FOLLOWING_RECOMMENDED_ARTISTS]
        )
    }

    @Test
    fun `three-way merge without base merges disjoint boards and resolves same-board conflict by policy or timestamp`() {
        val localStats = board("local_stats")
        val remoteStats = board("remote_stats")
        val localMe = board("local_me")
        val remoteArtists = board("remote_artists")

        val local = PtiloSyncEnvelope(
            exportedAt = 1000L,
            widgetBoards = mapOf(
                PtiloWidgetBoardIds.ME to localMe,
                PtiloWidgetBoardIds.STATS to localStats
            )
        )
        val remote = PtiloSyncEnvelope(
            exportedAt = 2000L,
            widgetBoards = mapOf(
                PtiloWidgetBoardIds.STATS to remoteStats,
                PtiloWidgetBoardIds.FOLLOWING_RECOMMENDED_ARTISTS to remoteArtists
            )
        )

        val mergedThreeWay = PtiloSyncMergeEngine.merge(local, remote, SyncConflictPolicy.MERGE_THREE_WAY, nowMs = 3000L)
        assertEquals(localMe, mergedThreeWay.widgetBoards[PtiloWidgetBoardIds.ME])
        assertEquals(remoteStats, mergedThreeWay.widgetBoards[PtiloWidgetBoardIds.STATS])
        assertEquals(remoteArtists, mergedThreeWay.widgetBoards[PtiloWidgetBoardIds.FOLLOWING_RECOMMENDED_ARTISTS])

        val preferLocal = PtiloSyncMergeEngine.merge(local, remote, SyncConflictPolicy.PREFER_LOCAL, nowMs = 3000L)
        assertEquals(local.widgetBoards, preferLocal.widgetBoards)

        val preferRemote = PtiloSyncMergeEngine.merge(local, remote, SyncConflictPolicy.PREFER_REMOTE, nowMs = 3000L)
        assertEquals(remote.widgetBoards, preferRemote.widgetBoards)
    }

    @Test
    fun `disabling syncIncludeWidgetLayouts isolates local boards from export and incoming settings`() {
        val localBoards = mapOf(PtiloWidgetBoardIds.ME to board("local_only"))
        val remoteBoards = mapOf(
            PtiloWidgetBoardIds.ME to board("remote_me"),
            PtiloWidgetBoardIds.DISCOVER to board("remote_discover")
        )

        val localSettings = PtiloSettings(
            sync = CloudSyncSettings(syncIncludeSettings = true, syncIncludeWidgetLayouts = false),
            ptiloExtensions = PtiloExtensionSettings(widgetBoards = localBoards)
        )
        val repo = InMemorySettingsRepository(localSettings)
        val coordinator = PtiloSyncCoordinator(settingsRepository = repo)

        // 1. 导出信封时，独立字段与 settingsJson 均不携带本机小组件排布
        val env = coordinator.buildLocalEnvelope(localSettings)
        assertTrue(env.widgetBoards.isEmpty())
        val exportedSettings = ShaftSettingsCompat.importFromJson(env.settingsJson!!).settings
        assertTrue(exportedSettings.ptiloExtensions.widgetBoards.isEmpty())
        assertFalse(exportedSettings.syncIncludeWidgetLayouts)

        // 2. 应用远端信封时，即便同步通用设置且远端同时携带 widgetBoards 与 settingsJson，仍保护本机布局不被覆盖
        val remoteSettings = PtiloSettings(
            sync = CloudSyncSettings(syncIncludeSettings = true, syncIncludeWidgetLayouts = true),
            ptiloExtensions = PtiloExtensionSettings(widgetBoards = remoteBoards)
        )
        val remoteEnvelope = PtiloSyncEnvelope(
            exportedAt = 5000L,
            settingsJson = ShaftSettingsCompat.exportToJson(remoteSettings),
            widgetBoards = remoteBoards
        )

        val applied = coordinator.applyEnvelopeToLocal(remoteEnvelope, localSettings)
        assertEquals(localBoards, applied.ptiloExtensions.widgetBoards)
        assertFalse(applied.syncIncludeWidgetLayouts)
    }

    @Test
    fun `zip backup and restore round trips widget boards and respects switch isolation`() = runBlocking {
        val boards = mapOf(
            PtiloWidgetBoardIds.ME to board("me_a", "me_b"),
            PtiloWidgetBoardIds.STATS to board("stats_a")
        )
        val sourceSettings = PtiloSettings(
            sync = CloudSyncSettings(syncIncludeSettings = true, syncIncludeWidgetLayouts = true),
            ptiloExtensions = PtiloExtensionSettings(widgetBoards = boards)
        )
        val tempDir = Files.createTempDirectory("ptilo-widget-zip-test").toFile()
        val zipFile = File(tempDir, "backup.zip")
        try {
            val exporter = PtiloSyncCoordinator(InMemorySettingsRepository(sourceSettings))
            val exportResult = exporter.exportZip(zipFile, sourceSettings)
            assertTrue(exportResult.isSuccess)

            // 开启开关时完整恢复小组件面板
            val targetEnabled = PtiloSettings(
                sync = CloudSyncSettings(syncIncludeSettings = true, syncIncludeWidgetLayouts = true)
            )
            val restoredEnabled = PtiloSyncCoordinator(InMemorySettingsRepository(targetEnabled))
                .importZip(zipFile, targetEnabled)
                .getOrThrow()
            assertEquals(boards, restoredEnabled.ptiloExtensions.widgetBoards)

            // 关闭开关时保留目标设备既有排布
            val preservedLocal = mapOf(PtiloWidgetBoardIds.DISCOVER to board("keep_me"))
            val targetDisabled = PtiloSettings(
                sync = CloudSyncSettings(syncIncludeSettings = true, syncIncludeWidgetLayouts = false),
                ptiloExtensions = PtiloExtensionSettings(widgetBoards = preservedLocal)
            )
            val restoredDisabled = PtiloSyncCoordinator(InMemorySettingsRepository(targetDisabled))
                .importZip(zipFile, targetDisabled)
                .getOrThrow()
            assertEquals(preservedLocal, restoredDisabled.ptiloExtensions.widgetBoards)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `standalone widget board json codec round trips and extracts from full settings json`() {
        val boards = mapOf(
            PtiloWidgetBoardIds.ME to WidgetBoardLayout(
                listOf(
                    WidgetPlacement(id = "profile", cols = 2, rows = 1, visible = true),
                    WidgetPlacement(id = "bookmarks", cols = 4, rows = 2, visible = false)
                )
            ),
            PtiloWidgetBoardIds.FOLLOWING_RECOMMENDED_ARTISTS to board("recommended_artists")
        )

        // 1. 独立 JSON 导出/恢复往返
        val standaloneJson = WidgetBoardJsonCodec.exportToJson(boards)
        val parsedStandalone = WidgetBoardJsonCodec.importFromJson(standaloneJson)
        assertEquals(boards, parsedStandalone)

        // 2. 兼容从完整 Ptilo 设置 JSON 中提取 widgetBoards
        val fullSettings = PtiloSettings(
            ptiloExtensions = PtiloExtensionSettings(widgetBoards = boards)
        )
        val fullJson = ShaftSettingsCompat.exportToJson(fullSettings)
        val extracted = WidgetBoardJsonCodec.importFromJson(fullJson)
        assertEquals(boards, extracted)

        // 3. 无效 JSON 返回 null
        assertNull(WidgetBoardJsonCodec.importFromJson("""{"unrelated": true}"""))
        assertNotNull(WidgetBoardJsonCodec.importFromJson("""{"me":{"items":[{"id":"x","cols":99,"rows":0}]}}"""))
    }
}
