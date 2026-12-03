package org.nsh07.pomodoro.ui.workspace

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.PtiloDetailSelectionState
import org.nsh07.pomodoro.ui.PtiloKeepAliveDetailSlot
import org.nsh07.pomodoro.ui.resolveKeepAliveArtworkTabs
import org.nsh07.pomodoro.ui.resolveKeepAliveSpecialDetails
import org.nsh07.pomodoro.ui.specialPanelDetailKey
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DetailTabKeepAliveTest {

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun artistWorkspaceArtworkTabsPreserveScrollAndAvoidReloadOnSwitchAndBack() = runComposeUiTest {
        val manager = WorkspaceManager()
        val artist = manager.openArtist(10L, "画师A")
        val workA = sampleIllust(101L, authorId = 10L)
        val relatedB = sampleIllust(202L, authorId = 20L)
        manager.openArtworkInWorkspace(artist.workspaceId, workA)

        val loadCounts = mutableMapOf<Long, Int>()
        val artistWorksLoadCounts = mutableMapOf<Long, Int>()
        val disposedIds = mutableListOf<Long>()
        val scrollStates = mutableMapOf<Long, androidx.compose.foundation.ScrollState>()
        val activeFlags = mutableMapOf<Long, Boolean>()

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                val ws = manager.activeWorkspace!!
                val tabs = resolveKeepAliveArtworkTabs(ws)
                val activeKey = ws.activeArtwork?.key
                Box(Modifier.size(300.dp, 240.dp)) {
                    tabs.forEach { tabItem ->
                        key(tabItem.key) {
                            val dto = tabItem.toIllustSummaryDto()
                            PtiloKeepAliveDetailSlot(
                                visible = tabItem.key == activeKey,
                                modifier = Modifier.fillMaxSize()
                            ) {
                                activeFlags[dto.id] = LocalWorkspaceActive.current
                                val scroll = rememberScrollState()
                                scrollStates[dto.id] = scroll
                                LaunchedEffect(dto.id) {
                                    loadCounts[dto.id] = (loadCounts[dto.id] ?: 0) + 1
                                }
                                LaunchedEffect(dto.authorId) {
                                    artistWorksLoadCounts[dto.id] = (artistWorksLoadCounts[dto.id] ?: 0) + 1
                                }
                                DisposableEffect(dto.id) {
                                    onDispose { disposedIds += dto.id }
                                }
                                Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                                    Box(Modifier.height(1200.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        waitForIdle()
        assertEquals(1, loadCounts[101L])
        assertEquals(1, artistWorksLoadCounts[101L])
        assertTrue(activeFlags[101L] == true)

        // 模拟用户在作品 A 详情页向下滚动
        runOnIdle { scrollStates[101L]!!.dispatchRawDelta(0f) }
        val targetScrollY = 260
        runOnIdle {
            kotlinx.coroutines.runBlocking { scrollStates[101L]!!.scrollTo(targetScrollY) }
        }
        waitForIdle()
        assertEquals(targetScrollY, scrollStates[101L]!!.value)

        // 点击相关推荐打开新标签页 B（不同画师）
        manager.openArtworkInWorkspace(artist.workspaceId, relatedB)
        waitForIdle()
        assertEquals(1, loadCounts[101L])
        assertEquals(1, artistWorksLoadCounts[101L])
        assertEquals(1, loadCounts[202L])
        assertEquals(1, artistWorksLoadCounts[202L])
        assertFalse(activeFlags[101L] == true)
        assertTrue(activeFlags[202L] == true)

        // 通过标签切换器切回原标签页 A：位置与已加载数据均不重载
        manager.openArtworkInWorkspace(artist.workspaceId, workA)
        waitForIdle()
        assertEquals(1, loadCounts[101L])
        assertEquals(1, artistWorksLoadCounts[101L])
        assertEquals(targetScrollY, scrollStates[101L]!!.value)
        assertTrue(activeFlags[101L] == true)
        assertFalse(activeFlags[202L] == true)
        assertTrue(disposedIds.isEmpty())

        // 切回 B 后按返回键关闭 B，回到 A：B 主动销毁，A 零重载且滚动位置保持
        manager.openArtworkInWorkspace(artist.workspaceId, relatedB)
        waitForIdle()
        assertEquals(1, loadCounts[202L])

        manager.navigateBackInWorkspace()
        waitForIdle()
        assertEquals(101L, manager.activeWorkspace?.activeWork?.id)
        assertEquals(1, loadCounts[101L])
        assertEquals(1, artistWorksLoadCounts[101L])
        assertEquals(targetScrollY, scrollStates[101L]!!.value)
        assertEquals(listOf(202L), disposedIds)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun specialPanelRelatedHistoryPreservesPreviousDetailWithoutReload() = runComposeUiTest {
        val manager = WorkspaceManager()
        val search = manager.openSpecialPanel(SpecialPanelKind.SEARCH)
        val workA = sampleIllust(301L, authorId = 30L)
        val workB = sampleIllust(302L, authorId = 31L)
        manager.openSpecialPanelWork(search.workspaceId, workA)

        val loadCounts = mutableMapOf<String, Int>()
        val disposedKeys = mutableListOf<String>()

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                val ws = manager.activeWorkspace!!
                val details = resolveKeepAliveSpecialDetails(ws)
                val activeKey = ws.specialPanelDetail?.let(::specialPanelDetailKey)
                Box(Modifier.size(300.dp, 240.dp)) {
                    details.forEach { detail ->
                        val k = specialPanelDetailKey(detail)
                        key(k) {
                            PtiloKeepAliveDetailSlot(visible = k == activeKey, modifier = Modifier.fillMaxSize()) {
                                LaunchedEffect(k) {
                                    loadCounts[k] = (loadCounts[k] ?: 0) + 1
                                }
                                DisposableEffect(k) {
                                    onDispose { disposedKeys += k }
                                }
                                Box(Modifier.fillMaxSize())
                            }
                        }
                    }
                }
            }
        }

        waitForIdle()
        val keyA = specialPanelDetailKey(SpecialPanelDetail.Illust(workA))
        val keyB = specialPanelDetailKey(SpecialPanelDetail.Illust(workB))
        assertEquals(1, loadCounts[keyA])

        manager.openSpecialPanelWork(search.workspaceId, workB, pushHistory = true)
        waitForIdle()
        assertEquals(1, loadCounts[keyA])
        assertEquals(1, loadCounts[keyB])

        manager.navigateBackInWorkspace()
        waitForIdle()
        assertEquals(workA.id, manager.activeWorkspace?.specialPanelWork?.id)
        assertEquals(1, loadCounts[keyA])
        assertEquals(listOf(keyB), disposedKeys)
    }

    @Test
    fun mainDetailSelectionStateExposesDeduplicatedLiveStack() {
        val state = PtiloDetailSelectionState()
        val workA = sampleIllust(501L, authorId = 50L)
        val workB = sampleIllust(502L, authorId = 51L)

        state.openIllust(workA)
        assertEquals(listOf(501L), state.liveArtworkStack.map { it.toIllustSummaryDto().id })

        state.pushRelatedIllust(workB)
        assertEquals(listOf(501L, 502L), state.liveArtworkStack.map { it.toIllustSummaryDto().id })

        assertTrue(state.navigateBack())
        assertEquals(listOf(501L), state.liveArtworkStack.map { it.toIllustSummaryDto().id })
        assertEquals(501L, state.selectedIllust?.id)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test
    fun keepAliveSlotPreservesBoxWithConstraintsExpandYAcrossRelatedPushAndBack() = runComposeUiTest {
        val selection = PtiloDetailSelectionState()
        val workA = sampleIllust(601L, authorId = 60L)
        val workB = sampleIllust(602L, authorId = 61L)
        selection.openIllust(workA)

        val expandStates = mutableMapOf<Long, Animatable<Float, *>>()
        val composeCounts = mutableMapOf<Long, Int>()

        setContent {
            TomatoTheme(darkTheme = false, dynamicColor = false) {
                val stack = selection.liveArtworkStack
                val activeKey = selection.selectedArtwork?.key
                Box(Modifier.size(360.dp, 640.dp)) {
                    stack.forEach { entry ->
                        key("main_illust_${entry.key}") {
                            val dto = entry.toIllustSummaryDto()
                            PtiloKeepAliveDetailSlot(visible = entry.key == activeKey, modifier = Modifier.fillMaxSize()) {
                                BoxWithConstraints(Modifier.fillMaxSize()) {
                                    val expandY = androidx.compose.runtime.remember(dto.id) {
                                        composeCounts[dto.id] = (composeCounts[dto.id] ?: 0) + 1
                                        Animatable(0f)
                                    }
                                    expandStates[dto.id] = expandY
                                    Box(Modifier.size(maxWidth, maxHeight))
                                }
                            }
                        }
                    }
                }
            }
        }

        waitForIdle()
        assertEquals(1, composeCounts[601L])
        runOnIdle { kotlinx.coroutines.runBlocking { expandStates[601L]!!.snapTo(1f) } }
        waitForIdle()
        assertEquals(1f, expandStates[601L]!!.value)

        selection.pushRelatedIllust(workB)
        waitForIdle()
        assertEquals(1, composeCounts[601L])
        assertEquals(1, composeCounts[602L])

        assertTrue(selection.navigateBack())
        waitForIdle()
        assertEquals(601L, selection.selectedIllust?.id)
        assertEquals(1, composeCounts[601L], "返回原详情页时 BoxWithConstraints 内部状态不得销毁重建")
        assertEquals(1f, expandStates[601L]!!.value, "返回原详情页时原图上滑折叠态应完整保持")
    }

    private fun sampleIllust(id: Long, authorId: Long) = IllustSummaryDto(
        id = id,
        title = "Work $id",
        authorId = authorId,
        authorName = "Artist $authorId",
        width = 800,
        height = 1200,
        pageCount = 1,
        totalBookmarks = 10,
        totalViews = 100,
        isBookmarked = false,
        isAi = false,
        isR18 = false,
        tags = emptyList(),
        previewUrl = "",
        pageUrls = emptyList()
    )
}
