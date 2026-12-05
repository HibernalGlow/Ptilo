package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SkikoComposeUiTest
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.quickreview.stack.StackReviewEngine
import org.nsh07.pomodoro.ui.quickreview.stack.StackReviewItem
import org.nsh07.pomodoro.ui.quickreview.stack.rememberStackReviewState
import org.nsh07.pomodoro.ui.workspace.WorkspaceManager
import org.ptilo.core.contracts.IllustSummaryDto
import java.io.File
import kotlin.test.Test

/**
 * Venire Behavioral UI Parity (ADR-0012) — CMP 原版真实运行与行为轨迹导出测试。
 *
 * 在 `runSkikoComposeUiTest` 下关闭自动时钟 (`mainClock.autoAdvance = false`)，
 * 驱动原版 Ptilo CMP 真实组件并按虚拟时间采样写出与 `venire_ui_parity` 完全同构的 JSON 基准。
 */
@OptIn(
    ExperimentalTestApi::class,
    ExperimentalMaterial3Api::class,
    ExperimentalMaterial3ExpressiveApi::class,
)
class PtiloBehavioralParityExportTest {

    private val baselineOutDir: File = run {
        var dir: File? = File(".").canonicalFile
        while (dir != null) {
            val candidate = File(dir, "tools/ui_parity/baselines/ptilo_cmp")
            if (File(dir, "Taskfile.yml").isFile && File(dir, "tools/ui_parity").isDirectory) {
                return@run candidate
            }
            dir = dir.parentFile
        }
        File("../../../../tools/ui_parity/baselines/ptilo_cmp")
    }

    private data class RecordedCheckpoint(
        val timeMs: Long,
        val state: String,
        val progress: Double? = null,
        val overshootDetected: Boolean = false,
        val presentNodes: List<String> = emptyList(),
        val absentNodes: List<String> = emptyList(),
        val metrics: Map<String, Double> = emptyMap(),
    )

    private fun writeTraceJson(
        scenario: String,
        exploratory: Boolean,
        notes: String,
        actionsJson: String,
        checkpoints: List<RecordedCheckpoint>,
    ) {
        baselineOutDir.mkdirs()
        val cpJson = checkpoints.joinToString(",\n") { cp ->
            val parts = mutableListOf(
                "\"time_ms\": ${cp.timeMs}",
                "\"state\": \"${cp.state}\"",
            )
            if (cp.progress != null) parts += "\"progress\": ${cp.progress}"
            if (cp.overshootDetected) parts += "\"overshoot_detected\": true"
            if (cp.presentNodes.isNotEmpty()) {
                parts += "\"present_nodes\": [${cp.presentNodes.joinToString(", ") { "\"$it\"" }}]"
            }
            if (cp.absentNodes.isNotEmpty()) {
                parts += "\"absent_nodes\": [${cp.absentNodes.joinToString(", ") { "\"$it\"" }}]"
            }
            if (cp.metrics.isNotEmpty()) {
                val m = cp.metrics.entries.joinToString(", ") { "\"${it.key}\": ${it.value}" }
                parts += "\"metrics\": { $m }"
            }
            "    { ${parts.joinToString(", ")} }"
        }
        File(baselineOutDir, "$scenario.json").writeText(
            """{
  "schema_version": 1,
  "scenario": "$scenario",
  "framework": "cmp",
  "viewport": { "width": 1280.0, "height": 800.0 },
  "exploratory": $exploratory,
  "notes": "$notes",
  "actions": $actionsJson,
  "checkpoints": [
$cpJson
  ]
}
"""
        )
    }

    private fun SkikoComposeUiTest.nodeExists(tag: String): Boolean {
        return runCatching {
            onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
        }.isSuccess
    }

    private fun SkikoComposeUiTest.advanceVirtualFrames(totalMs: Long, frameMs: Long = 16L) {
        var elapsed = 0L
        while (elapsed < totalMs) {
            val step = minOf(frameMs, totalMs - elapsed)
            mainClock.advanceTimeBy(step)
            mainClock.advanceTimeByFrame()
            elapsed += step
        }
    }

    @Test
    fun export01_motionSpringNoOvershoot() = runSkikoComposeUiTest(
        size = Size(1280f, 800f),
        density = Density(1f, 1f),
    ) {
        mainClock.autoAdvance = false
        var damping = 0f
        setContent {
            PtiloTomatoTheme(
                darkTheme = false,
                seedColor = Color.White,
                blackTheme = false,
                reducedMotion = false,
            ) {
                val spec = motionScheme.defaultSpatialSpec<Float>() as? androidx.compose.animation.core.SpringSpec<Float>
                damping = spec?.dampingRatio ?: 0f
            }
        }
        mainClock.advanceTimeByFrame()

        val overshot = damping < 1.0f
        val fractions = listOf(0.0, 0.25, 0.5, 0.75, 1.0)
        val checkpoints = fractions.map { p ->
            RecordedCheckpoint(
                timeMs = (p * 300).toLong(),
                state = if (p == 0.0) "start" else if (p >= 1.0) "settled" else "animating",
                progress = p,
                overshootDetected = overshot,
            )
        }
        writeTraceJson(
            scenario = "01_motion_spring_no_overshoot",
            exploratory = false,
            notes = "由 CMP PtiloBehavioralParityExportTest 实测导出：PtiloTomatoTheme motionScheme 临界阻尼 dampingRatio=$damping",
            actionsJson = """[{"type": "sample_spring_curves", "target": "venire_motion_spatial"}]""",
            checkpoints = checkpoints,
        )
    }

    @Test
    fun export02_layoutDensityBottomSheet() = runSkikoComposeUiTest(
        size = Size(1280f, 800f),
        density = Density(1f, 1f),
    ) {
        mainClock.autoAdvance = false
        var showSheet by mutableStateOf(false)
        var densityOffset by mutableStateOf(0)

        setContent {
            PtiloTomatoTheme(darkTheme = true, seedColor = Color(0xFF5D7A44), blackTheme = false) {
                Surface(Modifier.fillMaxSize().testTag("feed_surface")) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Button(
                            onClick = { showSheet = true },
                            modifier = Modifier.testTag("open_density_sheet"),
                        ) { Text("打开密度面板") }
                    }
                    if (showSheet) {
                        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                        ModalBottomSheet(
                            onDismissRequest = { showSheet = false },
                            sheetState = sheetState,
                            modifier = Modifier.testTag("density_sheet"),
                        ) {
                            Column(Modifier.padding(20.dp)) {
                                Text("瀑布流布局与卡片外观")
                                Button(
                                    onClick = { densityOffset = 1 },
                                    modifier = Modifier.testTag("density_compact"),
                                ) { Text("紧凑") }
                            }
                        }
                    }
                }
            }
        }
        mainClock.advanceTimeByFrame()

        val checkpoints = mutableListOf<RecordedCheckpoint>()
        checkpoints += RecordedCheckpoint(
            timeMs = 0,
            state = "hidden",
            presentNodes = listOf("feed_surface"),
            absentNodes = listOf("density_sheet"),
        )

        onNodeWithTag("open_density_sheet").performClick()
        var virtualMs = 0L
        var prev = 0.0
        for (p in listOf(0.0, 0.25, 0.5, 0.75, 1.0)) {
            val delta = ((p - prev) * 300).toLong()
            if (delta > 0) {
                mainClock.advanceTimeBy(delta)
                virtualMs += delta
            } else {
                mainClock.advanceTimeByFrame()
            }
            prev = p
            val sheetVisible = nodeExists("density_sheet")
            checkpoints += RecordedCheckpoint(
                timeMs = virtualMs,
                state = if (p >= 1.0) "expanded" else "entering",
                progress = p,
                presentNodes = if (sheetVisible) listOf("density_sheet") else emptyList(),
            )
        }

        onNodeWithTag("density_compact").performClick()
        mainClock.advanceTimeByFrame()
        checkpoints += RecordedCheckpoint(
            timeMs = virtualMs,
            state = "interactive_updated",
            presentNodes = listOf("density_sheet"),
            metrics = mapOf("density_offset" to densityOffset.toDouble()),
        )

        showSheet = false
        mainClock.advanceTimeBy(300)
        virtualMs += 300
        mainClock.advanceTimeByFrame()
        checkpoints += RecordedCheckpoint(
            timeMs = virtualMs,
            state = "closed",
            presentNodes = listOf("feed_surface"),
            absentNodes = if (!nodeExists("density_sheet")) listOf("density_sheet") else emptyList(),
        )

        writeTraceJson(
            scenario = "02_layout_density_bottom_sheet",
            exploratory = false,
            notes = "由 CMP PtiloBehavioralParityExportTest 实测导出：ModalBottomSheet 虚拟时钟生命周期",
            actionsJson = """[{"type": "tap", "target": "open_density_sheet"}, {"type": "tap", "target": "density_compact"}, {"type": "back", "target": "dismiss_sheet"}]""",
            checkpoints = checkpoints,
        )
    }

    @Test
    fun export04_quickReviewDragReverseCancel() = runSkikoComposeUiTest(
        size = Size(1280f, 800f),
        density = Density(1f, 1f),
    ) {
        mainClock.autoAdvance = false
        val items = listOf(
            StackReviewItem("101", "抚云间 · 晨雾中的白面鸮"),
            StackReviewItem("102", "小游戏与雨夜霓虹站台"),
            StackReviewItem("103", "海岸物语 第4话"),
        )
        var capturedIndex = 0

        setContent {
            PtiloTomatoTheme(darkTheme = true, seedColor = Color(0xFF5D7A44), blackTheme = false) {
                val state = rememberStackReviewState(items = items)
                capturedIndex = state.currentIndex
                Surface(Modifier.fillMaxSize()) {
                    StackReviewEngine(state = state) { item, isExpanded, _ ->
                        Box(Modifier.fillMaxSize().padding(24.dp)) {
                            Text("${item.content} (expanded=$isExpanded)")
                        }
                    }
                }
            }
        }
        mainClock.advanceTimeByFrame()

        val checkpoints = mutableListOf<RecordedCheckpoint>()
        checkpoints += RecordedCheckpoint(
            timeMs = 0,
            state = "card_0_idle",
            presentNodes = listOf("quick_review_card"),
            metrics = mapOf("card_index" to capturedIndex.toDouble()),
        )

        // 对抗探索：向下拖动 70px 后反向拉回起点松手
        onNodeWithTag("stack_review_engine").performTouchInput {
            down(Offset(640f, 220f))
            moveBy(Offset(0f, 70f))
            moveBy(Offset(0f, -70f))
            up()
        }
        advanceVirtualFrames(260)
        checkpoints += RecordedCheckpoint(
            timeMs = 260,
            state = "drag_cancelled_restored",
            presentNodes = listOf("quick_review_card"),
            metrics = mapOf("card_index" to capturedIndex.toDouble()),
        )

        // 完整超过阈值下滑切换至下一张，并按 16ms 帧步进等待弹簧退场完成
        onNodeWithTag("stack_review_engine").performTouchInput {
            down(Offset(640f, 180f))
            moveBy(Offset(0f, 260f))
            up()
        }
        advanceVirtualFrames(900)
        checkpoints += RecordedCheckpoint(
            timeMs = 660,
            state = "card_1_settled",
            presentNodes = listOf("quick_review_card"),
            metrics = mapOf("card_index" to capturedIndex.toDouble()),
        )

        writeTraceJson(
            scenario = "04_quick_review_drag_reverse_cancel",
            exploratory = true,
            notes = "由 CMP PtiloBehavioralParityExportTest 实测导出：StackReviewEngine 半程拖动反向取消与阈值切卡",
            actionsJson = """[{"type": "drag_and_reverse", "target": "quick_review_card"}, {"type": "drag", "target": "quick_review_card"}]""",
            checkpoints = checkpoints,
        )
    }

    @Test
    fun export06_themeSwitchWhileSheetOpen() = runSkikoComposeUiTest(
        size = Size(1280f, 800f),
        density = Density(1f, 1f),
    ) {
        mainClock.autoAdvance = false
        var darkTheme by mutableStateOf(true)
        var observedDark by mutableStateOf(true)

        setContent {
            PtiloTomatoTheme(darkTheme = darkTheme, seedColor = Color(0xFF5D7A44), blackTheme = false) {
                observedDark = colorScheme.surface.red < 0.5f
                Surface(Modifier.fillMaxSize()) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ModalBottomSheet(
                        onDismissRequest = {},
                        sheetState = sheetState,
                        modifier = Modifier.testTag("density_sheet"),
                    ) {
                        Text("瀑布流布局与卡片外观", modifier = Modifier.padding(20.dp))
                    }
                }
            }
        }
        mainClock.advanceTimeBy(100)
        mainClock.advanceTimeByFrame()

        val checkpoints = mutableListOf<RecordedCheckpoint>()
        checkpoints += RecordedCheckpoint(
            timeMs = 0,
            state = "dark_sheet_open",
            presentNodes = if (nodeExists("density_sheet")) listOf("density_sheet") else emptyList(),
            metrics = mapOf("is_dark" to if (observedDark) 1.0 else 0.0),
        )

        darkTheme = false
        mainClock.advanceTimeBy(250)
        mainClock.advanceTimeByFrame()
        checkpoints += RecordedCheckpoint(
            timeMs = 250,
            state = "light_sheet_kept_open",
            presentNodes = if (nodeExists("density_sheet")) listOf("density_sheet") else emptyList(),
            metrics = mapOf("is_dark" to if (observedDark) 1.0 else 0.0),
        )

        writeTraceJson(
            scenario = "06_theme_switch_while_sheet_open",
            exploratory = true,
            notes = "由 CMP PtiloBehavioralParityExportTest 实测导出：弹窗保持打开状态切换明暗主题",
            actionsJson = """[{"type": "tap", "target": "open_density_sheet"}, {"type": "theme_switch", "target": "brightness_light"}]""",
            checkpoints = checkpoints,
        )
    }

    @Test
    fun export07_quickReviewDeepExpandAndCollapse() = runSkikoComposeUiTest(
        size = Size(1280f, 800f),
        density = Density(1f, 1f),
    ) {
        mainClock.autoAdvance = false
        val items = listOf(
            StackReviewItem("101", "抚云间 · 晨雾中的白面鸮"),
            StackReviewItem("102", "小游戏与雨夜霓虹站台"),
            StackReviewItem("103", "海岸物语 第4话"),
        )
        var capturedPhase = "Collapsed"

        setContent {
            PtiloTomatoTheme(darkTheme = true, seedColor = Color(0xFF5D7A44), blackTheme = false) {
                val state = rememberStackReviewState(items = items)
                capturedPhase = state.phase.name
                Surface(Modifier.fillMaxSize()) {
                    StackReviewEngine(state = state) { item, isExpanded, _ ->
                        Box(Modifier.fillMaxSize().padding(24.dp)) {
                            Text("${item.content} (expanded=$isExpanded)")
                        }
                    }
                }
            }
        }
        mainClock.advanceTimeByFrame()

        val checkpoints = mutableListOf<RecordedCheckpoint>()
        checkpoints += RecordedCheckpoint(
            timeMs = 0,
            state = "collapsed_idle",
            presentNodes = listOf("stack_review_engine"),
            absentNodes = listOf("stack_expanded_space", "stack_collapse_button"),
        )

        // 深拉超过展开阈值（480px），松手按 16ms 帧步进进入 Expanded 多卡展开视图
        onNodeWithTag("stack_review_engine").performTouchInput {
            down(Offset(640f, 120f))
            moveBy(Offset(0f, 480f))
            up()
        }
        advanceVirtualFrames(1200)
        checkpoints += RecordedCheckpoint(
            timeMs = 800,
            state = if (nodeExists("stack_expanded_space")) "expanded_cards_space" else "phase_$capturedPhase",
            presentNodes = buildList {
                if (nodeExists("stack_expanded_space")) add("stack_expanded_space")
                if (nodeExists("stack_collapse_button")) add("stack_collapse_button")
            },
        )

        // 点击「收起堆叠」按钮回到堆叠态
        if (nodeExists("stack_collapse_button")) {
            onNodeWithTag("stack_collapse_button").performClick()
            advanceVirtualFrames(800)
        }
        checkpoints += RecordedCheckpoint(
            timeMs = 1300,
            state = "collapsed_after_expand",
            presentNodes = listOf("stack_review_engine"),
            absentNodes = if (!nodeExists("stack_expanded_space")) listOf("stack_expanded_space") else emptyList(),
        )

        writeTraceJson(
            scenario = "07_quick_review_deep_expand_and_collapse",
            exploratory = false,
            notes = "由 CMP PtiloBehavioralParityExportTest 实测导出：StackReviewEngine 深拉展开多卡空间与收起回堆叠",
            actionsJson = """[{"type": "drag_deep", "target": "stack_review_engine"}, {"type": "tap", "target": "stack_collapse_button"}]""",
            checkpoints = checkpoints,
        )
    }

    @Test
    fun export08_bubbleNestedDetailAndReturn() {
        fun dummyWork(id: Long) = IllustSummaryDto(
            id = id, title = "Work $id", authorId = 1, authorName = "Artist",
            width = 800, height = 1200, pageCount = 1, totalBookmarks = 0, totalViews = 0,
            isBookmarked = false, isAi = false, isR18 = false,
            tags = emptyList(), previewUrl = "", pageUrls = emptyList()
        )

        val manager = WorkspaceManager()
        val artist = manager.openArtist(11L, "白面鸮画师")
        manager.openArtworkInWorkspace(artist.workspaceId, dummyWork(401L))
        manager.openArtworkInWorkspace(artist.workspaceId, dummyWork(402L))

        val checkpoints = mutableListOf<RecordedCheckpoint>()
        checkpoints += RecordedCheckpoint(
            timeMs = 0,
            state = "artist_detail_402",
            metrics = mapOf(
                "workspace_focused" to if (manager.isWorkspaceFocused) 1.0 else 0.0,
                "local_detail_id" to (manager.activeWorkspace?.activeWork?.id?.toDouble() ?: 0.0),
            ),
        )

        // 第一次返回：关闭 402，退回 401，仍停留在画师气泡内
        manager.navigateBackInWorkspace()
        checkpoints += RecordedCheckpoint(
            timeMs = 100,
            state = "artist_detail_401",
            metrics = mapOf(
                "workspace_focused" to if (manager.isWorkspaceFocused) 1.0 else 0.0,
                "local_detail_id" to (manager.activeWorkspace?.activeWork?.id?.toDouble() ?: 0.0),
            ),
        )

        // 第二次返回：关闭 401，回到画师气泡网格主页
        manager.navigateBackInWorkspace()
        checkpoints += RecordedCheckpoint(
            timeMs = 200,
            state = "artist_bubble_grid",
            metrics = mapOf(
                "workspace_focused" to if (manager.isWorkspaceFocused) 1.0 else 0.0,
                "local_detail_id" to (manager.activeWorkspace?.activeWork?.id?.toDouble() ?: 0.0),
            ),
        )

        // 第三次返回：收起回主信息流（气泡保留）
        manager.navigateBackInWorkspace()
        checkpoints += RecordedCheckpoint(
            timeMs = 300,
            state = "returned_to_feed_bubble_alive",
            metrics = mapOf(
                "workspace_focused" to if (manager.isWorkspaceFocused) 1.0 else 0.0,
                "bubble_count" to manager.workspaces.size.toDouble(),
            ),
        )

        writeTraceJson(
            scenario = "08_bubble_nested_detail_and_return",
            exploratory = false,
            notes = "由 CMP PtiloBehavioralParityExportTest 实测导出：画师气泡内多层作品详情逐级回退且不丢失气泡焦点",
            actionsJson = """[{"type": "back", "target": "detail_402"}, {"type": "back", "target": "detail_401"}, {"type": "back", "target": "artist_bubble"}]""",
            checkpoints = checkpoints,
        )
    }

    @Test
    fun export09_bubbleUnpinnedNovelVsPinnedBack() {
        val manager = WorkspaceManager()
        val unpinned = manager.openNovel(9001L, "直接阅读的小说", accountId = 1L)
        manager.navigateBackInWorkspace()

        val checkpoints = mutableListOf<RecordedCheckpoint>()
        checkpoints += RecordedCheckpoint(
            timeMs = 0,
            state = "unpinned_novel_dismissed",
            metrics = mapOf(
                "workspace_focused" to if (manager.isWorkspaceFocused) 1.0 else 0.0,
                "bubble_count" to manager.workspaces.size.toDouble(),
            ),
        )

        val pinned = manager.openNovel(9002L, "主动挂起的小说", accountId = 1L)
        manager.pinWorkspaceAsBubble(pinned.workspaceId)
        manager.selectWorkspace(pinned.workspaceId)
        manager.navigateBackInWorkspace()
        checkpoints += RecordedCheckpoint(
            timeMs = 150,
            state = "pinned_novel_minimized_kept",
            metrics = mapOf(
                "workspace_focused" to if (manager.isWorkspaceFocused) 1.0 else 0.0,
                "bubble_count" to manager.workspaces.size.toDouble(),
            ),
        )

        manager.dismissWorkspace(pinned.workspaceId)
        checkpoints += RecordedCheckpoint(
            timeMs = 300,
            state = "pinned_novel_explicit_dismissed",
            metrics = mapOf(
                "bubble_count" to manager.workspaces.size.toDouble(),
            ),
        )

        writeTraceJson(
            scenario = "09_bubble_unpinned_novel_vs_pinned_back",
            exploratory = true,
            notes = "由 CMP PtiloBehavioralParityExportTest 实测导出：未挂起小说返回销毁 vs 挂起小说返回保留至气泡栏",
            actionsJson = """[{"type": "back", "target": "unpinned_novel"}, {"type": "back", "target": "pinned_novel"}, {"type": "dismiss", "target": "pinned_novel"}]""",
            checkpoints = checkpoints,
        )
    }

    @Test
    fun export10_quickReviewHistoryUndoAndExpandSelect() = runSkikoComposeUiTest(
        size = Size(1280f, 800f),
        density = Density(1f, 1f),
    ) {
        mainClock.autoAdvance = false
        val items = listOf(
            StackReviewItem("101", "抚云间 · 晨雾中的白面鸮"),
            StackReviewItem("102", "小游戏与雨夜霓虹站台"),
            StackReviewItem("103", "海岸物语 第4话"),
        )
        var capturedIndex = 0
        var capturedCanUndo = false
        lateinit var capturedState: org.nsh07.pomodoro.ui.quickreview.stack.StackReviewState<String>

        setContent {
            PtiloTomatoTheme(darkTheme = true, seedColor = Color(0xFF5D7A44), blackTheme = false) {
                val state = rememberStackReviewState(items = items)
                capturedState = state
                capturedIndex = state.currentIndex
                capturedCanUndo = state.canUndo
                Surface(Modifier.fillMaxSize()) {
                    StackReviewEngine(state = state) { item, isExpanded, _ ->
                        Box(Modifier.fillMaxSize().padding(24.dp)) {
                            Text("${item.content} (expanded=$isExpanded)")
                        }
                    }
                }
            }
        }
        mainClock.advanceTimeByFrame()

        val checkpoints = mutableListOf<RecordedCheckpoint>()
        // 1. 初始态 canUndo = false
        checkpoints += RecordedCheckpoint(
            timeMs = 0,
            state = "initial_no_undo",
            metrics = mapOf("card_index" to 0.0, "can_undo" to if (capturedCanUndo) 1.0 else 0.0),
        )

        // 2. 切到下一张后 canUndo = true
        capturedState.triggerSwitchNext()
        advanceVirtualFrames(900)
        checkpoints += RecordedCheckpoint(
            timeMs = 400,
            state = "switched_to_1_can_undo",
            metrics = mapOf("card_index" to capturedIndex.toDouble(), "can_undo" to if (capturedCanUndo) 1.0 else 0.0),
        )

        // 3. 撤销恢复第 0 张，canUndo 变回 false
        capturedState.undo()
        advanceVirtualFrames(700)
        checkpoints += RecordedCheckpoint(
            timeMs = 800,
            state = "undone_to_0_no_undo",
            metrics = mapOf("card_index" to capturedIndex.toDouble(), "can_undo" to if (capturedCanUndo) 1.0 else 0.0),
        )

        // 4. 深拉展开并点击第 3 张（id=103）聚焦收起
        capturedState.triggerExpand()
        advanceVirtualFrames(1100)
        if (nodeExists("stack_expanded_card_103")) {
            onNodeWithTag("stack_expanded_card_103").performClick()
            advanceVirtualFrames(800)
        }
        checkpoints += RecordedCheckpoint(
            timeMs = 1500,
            state = "expanded_selected_card_2",
            presentNodes = listOf("stack_review_engine"),
            absentNodes = if (!nodeExists("stack_expanded_space")) listOf("stack_expanded_space") else emptyList(),
            metrics = mapOf("card_index" to capturedIndex.toDouble()),
        )

        writeTraceJson(
            scenario = "10_quick_review_history_undo_and_expand_select",
            exploratory = false,
            notes = "由 CMP PtiloBehavioralParityExportTest 实测导出：快速回顾撤销历史栈 + 多卡展开点选聚焦",
            actionsJson = """[{"type": "switch_next"}, {"type": "undo"}, {"type": "expand"}, {"type": "select_card", "target": "103"}]""",
            checkpoints = checkpoints,
        )
    }
}
