package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WorkspaceRetentionTest {

    private val relaxedMemory = WorkspaceMemorySnapshot(
        usedBytes = 100L * 1024 * 1024,
        maxBytes = 512L * 1024 * 1024
    )

    @Test
    fun keepsUpToSixWorkspacesLiveUnderNormalMemory() {
        val manager = WorkspaceManager(memorySnapshotProvider = { relaxedMemory })
        val created = (1L..6L).map { manager.openArtist(it, "画师 $it") }

        assertEquals(6, manager.liveWorkspaceCount())
        assertTrue(created.all { id -> !manager.workspaces.first { it.workspaceId == id.workspaceId }.dormant })

        val seventh = manager.openArtist(7L, "画师 7")
        assertEquals(6, manager.liveWorkspaceCount())
        assertTrue(manager.workspaces.first { it.workspaceId == created.first().workspaceId }.dormant)
        assertFalse(manager.workspaces.first { it.workspaceId == seventh.workspaceId }.dormant)
    }

    @Test
    fun openingInBackgroundKeepsCurrentFocusAndStaysLive() {
        val manager = WorkspaceManager(memorySnapshotProvider = { relaxedMemory })
        val first = manager.openArtist(1L, "前台画师")
        val bg = manager.openArtist(2L, "后台画师", focus = false)

        assertEquals(first.workspaceId, manager.selectedWorkspaceId)
        assertTrue(manager.isWorkspaceFocused)
        assertFalse(manager.workspaces.first { it.workspaceId == bg.workspaceId }.dormant)
        assertEquals(2, manager.liveWorkspaceCount())
    }

    @Test
    fun recyclesOldestIdleWorkspaceWhenRetainedCacheExceedsBudget() {
        val mb = 1024L * 1024L
        val manager = WorkspaceManager(
            retentionConfig = WorkspaceRetentionConfig(
                maxLiveWorkspaces = 6,
                maxRetainedCacheBytes = 40L * mb
            ),
            memorySnapshotProvider = { relaxedMemory }
        )
        val first = manager.openArtist(1L, "最旧画师")
        val second = manager.openArtist(2L, "次旧画师")
        val active = manager.openArtist(3L, "当前画师")

        manager.reportWorkspaceUsage(first.workspaceId, estimatedBytes = 18L * mb, isLoading = false)
        manager.reportWorkspaceUsage(second.workspaceId, estimatedBytes = 18L * mb, isLoading = false)
        manager.reportWorkspaceUsage(active.workspaceId, estimatedBytes = 18L * mb, isLoading = false)

        // 3 * 18 MiB = 54 MiB > 40 MiB -> oldest idle (first) recycled, leaving 36 MiB <= 40 MiB.
        assertTrue(manager.workspaces.first { it.workspaceId == first.workspaceId }.dormant)
        assertFalse(manager.workspaces.first { it.workspaceId == second.workspaceId }.dormant)
        assertFalse(manager.workspaces.first { it.workspaceId == active.workspaceId }.dormant)
    }

    @Test
    fun protectsBackgroundLoadingWorkspaceOverIdleCandidateDuringSoftEviction() {
        val mb = 1024L * 1024L
        val manager = WorkspaceManager(
            retentionConfig = WorkspaceRetentionConfig(
                maxLiveWorkspaces = 3,
                maxRetainedCacheBytes = 64L * mb
            ),
            memorySnapshotProvider = { relaxedMemory }
        )
        val loadingOldest = manager.openArtist(1L, "后台加载中画师")
        manager.reportWorkspaceUsage(loadingOldest.workspaceId, estimatedBytes = 4L * mb, isLoading = true)
        val idleSecond = manager.openArtist(2L, "空闲画师")
        manager.reportWorkspaceUsage(idleSecond.workspaceId, estimatedBytes = 4L * mb, isLoading = false)
        val third = manager.openArtist(3L, "第三画师")
        manager.reportWorkspaceUsage(third.workspaceId, estimatedBytes = 4L * mb, isLoading = false)

        // Opening 4th exceeds maxLiveWorkspaces = 3 -> idleSecond is evicted before loadingOldest.
        manager.openArtist(4L, "当前画师")

        assertFalse(manager.workspaces.first { it.workspaceId == loadingOldest.workspaceId }.dormant)
        assertTrue(manager.workspaces.first { it.workspaceId == idleSecond.workspaceId }.dormant)
    }

    @Test
    fun highAndCriticalMemoryPressureTrimBackgroundWorkspacesButKeepActive() {
        var currentMemory = relaxedMemory
        val manager = WorkspaceManager(
            retentionConfig = WorkspaceRetentionConfig(
                maxLiveWorkspaces = 6,
                highMemoryUsageRatio = 0.80f,
                highMemoryTargetLiveCount = 3,
                criticalMemoryUsageRatio = 0.90f,
                criticalMemoryTargetLiveCount = 1
            ),
            memorySnapshotProvider = { currentMemory }
        )
        val all = (1L..5L).map { manager.openArtist(it, "画师 $it") }
        val activeId = all.last().workspaceId
        assertEquals(5, manager.liveWorkspaceCount())

        // High memory (84%) trims 5 -> 3 live workspaces.
        currentMemory = WorkspaceMemorySnapshot(usedBytes = 840L, maxBytes = 1000L)
        val trimmedHigh = manager.trimUnderMemoryPressure()
        assertEquals(2, trimmedHigh)
        assertEquals(3, manager.liveWorkspaceCount())
        assertTrue(manager.workspaces.first { it.workspaceId == all[0].workspaceId }.dormant)
        assertTrue(manager.workspaces.first { it.workspaceId == all[1].workspaceId }.dormant)
        assertFalse(manager.workspaces.first { it.workspaceId == activeId }.dormant)

        // Critical memory (93%) trims 3 -> 1, keeping only active workspace.
        currentMemory = WorkspaceMemorySnapshot(usedBytes = 930L, maxBytes = 1000L)
        val trimmedCritical = manager.trimUnderMemoryPressure()
        assertEquals(2, trimmedCritical)
        assertEquals(1, manager.liveWorkspaceCount())
        assertFalse(manager.workspaces.first { it.workspaceId == activeId }.dormant)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun keepAliveSlotAllowsBackgroundLoadingAndPreservesStateAcrossSwitchesUntilRecycled() = runComposeUiTest {
        val manager = WorkspaceManager(memorySnapshotProvider = { relaxedMemory })
        val first = manager.openArtist(1L, "画师 A")
        val gate = CompletableDeferred<String>()
        var loadStarts = 0
        var disposed = false

        setContent {
            Box(Modifier.size(300.dp, 200.dp)) {
                val live = manager.workspaces.filterNot { it.dormant }
                live.forEach { ws ->
                    key(ws.workspaceId) {
                        val visible = manager.isWorkspaceFocused && manager.selectedWorkspaceId == ws.workspaceId
                        PtiloKeepAliveWorkspaceSlot(visible = visible) {
                            if (ws.workspaceId == first.workspaceId) {
                                var cachedText by remember { mutableStateOf("loading-A") }
                                LaunchedEffect(Unit) {
                                    loadStarts++
                                    cachedText = gate.await()
                                }
                                DisposableEffect(Unit) {
                                    onDispose { disposed = true }
                                }
                                Text(cachedText)
                            } else {
                                Text("foreground-${ws.artistName}")
                            }
                        }
                    }
                }
            }
        }

        waitForIdle()
        onNodeWithText("loading-A").assertIsDisplayed()
        assertEquals(1, loadStarts)

        // Switch away to Bubble B while Bubble A is still loading.
        val second = manager.openArtist(2L, "画师 B")
        waitForIdle()
        onNodeWithText("foreground-画师 B").assertIsDisplayed()
        assertFalse(disposed)

        // Complete Bubble A's async load while it is in the background.
        gate.complete("cached-A-ready")
        waitForIdle()
        assertFalse(disposed)

        // Switch back to Bubble A: cached result appears immediately without reloading.
        manager.selectWorkspace(first.workspaceId)
        waitForIdle()
        onNodeWithText("cached-A-ready").assertIsDisplayed()
        assertEquals(1, loadStarts)

        // Switch to Bubble B and trigger critical memory eviction -> Bubble A is recycled & disposed.
        manager.selectWorkspace(second.workspaceId)
        manager.trimUnderMemoryPressure(WorkspaceMemorySnapshot(usedBytes = 950L, maxBytes = 1000L))
        waitForIdle()
        assertTrue(manager.workspaces.first { it.workspaceId == first.workspaceId }.dormant)
        assertTrue(disposed)
    }
}
