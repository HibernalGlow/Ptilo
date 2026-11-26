package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.ExpressiveShapeRole
import org.nsh07.pomodoro.ui.FeedLayoutDestination
import org.nsh07.pomodoro.ui.FeedViewportCapture
import org.nsh07.pomodoro.ui.LocalExpressiveShapeProvider
import org.nsh07.pomodoro.ui.LocalFeedViewportCapture
import org.nsh07.pomodoro.ui.LocalPtiloUpdateFeedLayout
import org.nsh07.pomodoro.ui.PtiloExpressiveIconAction
import org.nsh07.pomodoro.ui.PtiloFeedLayoutSwitch
import org.nsh07.pomodoro.ui.PtiloScrollAwayHeader
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.novelfeed.FeedSnapshot
import org.nsh07.pomodoro.ui.novelfeed.NovelFeedEntry
import org.nsh07.pomodoro.ui.novelfeed.PtiloMediaLens
import org.nsh07.pomodoro.ui.novelfeed.PtiloUnifiedFeedLayout
import org.nsh07.pomodoro.ui.quickreview.stack.QuickReviewStackView
import org.nsh07.pomodoro.ui.rememberRoleMorphShape
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.play
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.detail_dock_bottom
import tomato.shared.generated.resources.detail_dock_center
import tomato.shared.generated.resources.view_day

internal const val QUICK_REVIEW_RESTART_MESSAGE = "应用组件版本不一致。请完全退出 Ptilo，再重新启动。"

internal data class QuickReviewPageState(
    val batch: QuickReviewBatchSnapshot? = null,
    val status: QuickReviewReadState = QuickReviewReadState.UNREAD,
    val reviewedCount: Int = 0,
    val busy: Boolean = false,
    val canUndo: Boolean = false,
    val error: String? = null,
    val requiresRestart: Boolean = false,
    val preferences: QuickReviewPreferences = QuickReviewPreferences(),
    val statuses: Map<Long, QuickReviewReadState> = emptyMap(),
    val canGoPreviousBatch: Boolean = false,
    val canGoNextSavedBatch: Boolean = false,
    val batchIndex: Int = 0,
    val batchHistoryCount: Int = 0,
    val sourceLabel: String? = null
)

internal sealed interface QuickReviewCommand {
    data class SaveViewport(val index: Int, val offset: Int) : QuickReviewCommand
    data class SelectWork(val index: Int) : QuickReviewCommand
    data class SelectPage(val index: Int) : QuickReviewCommand
    data class SavePreferences(val preferences: QuickReviewPreferences) : QuickReviewCommand
    data class ResetRead(val scope: QuickReviewResetScope) : QuickReviewCommand
}

internal enum class QuickReviewAction : QuickReviewCommand {
    Start, Previous, Next, PreviousBatch, NextBatch, CompleteBatch, Open, Read, Skip, Undo, Clear, LoadImages
}

/**
 * Material 3 Expressive 低摩擦快速回顾页：
 * - 直接复用全站瀑布流 / 社交信息流（[PtiloUnifiedFeedLayout]）展示插画与小说；
 * - 顶栏采用 Expressive 品牌徽章 + 进度胶囊 + 回顾设置与右上角最右侧工作区气泡入口，并随内容滚动自动隐藏；
 * - 批次切换与收起/关闭等高频操作统一收拢在底部悬浮胶囊中。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun QuickReviewPage(
    state: QuickReviewPageState,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    selectedIllustId: Long?,
    bottomPadding: Dp,
    hasAccount: Boolean,
    accountId: Long?,
    onAction: (QuickReviewCommand) -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onOpenNovel: (NovelSummaryDto) -> Unit,
    onOpenAuthor: ((Long, String) -> Unit)? = null,
    onSearchTag: ((String) -> Unit)? = null,
    onMinimize: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
    isBubble: Boolean = false,
    onTogglePresentation: ((Pair<Int, Int>?) -> Unit)? = null,
    topBarTrailingSlot: (@Composable () -> Unit)? = null,
    bottomBarTrailingSlot: (@Composable () -> Unit)? = null,
    onUpdateSettings: (PtiloSettings) -> Unit = {}
) {
    var showOptions by rememberSaveable { mutableStateOf(false) }
    if (showOptions && org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive.current) {
        val updateFeedLayout = LocalPtiloUpdateFeedLayout.current
        QuickReviewOptionsPanel(
            state.preferences, hasAccount, state.batch != null, state.busy,
            onDismiss = { showOptions = false },
            onSave = { showOptions = false; onAction(QuickReviewCommand.SavePreferences(it)) },
            onReset = { showOptions = false; onAction(QuickReviewCommand.ResetRead(it)) },
            feedLayout = FeedLayoutDestination.QUICK_REVIEW.mode(settings),
            onFeedLayoutChange = { mode -> updateFeedLayout?.invoke(FeedLayoutDestination.QUICK_REVIEW, mode) },
            useStackMode = settings.ptiloExtensions.quickReviewUseStackMode,
            onUseStackModeChange = { enabled ->
                onUpdateSettings(
                    settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(quickReviewUseStackMode = enabled))
                )
            },
            autoAdvance = settings.ptiloExtensions.completeBatchAdvances,
            fixedSourceLabel = state.sourceLabel,
            onAutoAdvanceChange = { enabled ->
                onUpdateSettings(
                    settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(completeBatchAdvances = enabled))
                )
            }
        )
    }
    val batch = state.batch
    var confirmClear by rememberSaveable(batch?.id) { mutableStateOf(false) }
    val enabled = !state.busy && !state.requiresRestart
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val horizontalPad = when (windowTier) {
        PtiloWindowTier.PHONE -> 12.dp
        PtiloWindowTier.TABLET -> 18.dp
        PtiloWindowTier.DESKTOP -> 24.dp
    }
    val gridMinDp = when (windowTier) {
        PtiloWindowTier.PHONE -> settings.cardMinWidthDp.coerceIn(135, 165).dp
        PtiloWindowTier.TABLET -> settings.cardMinWidthDp.coerceIn(150, 200).dp
        PtiloWindowTier.DESKTOP -> settings.cardMinWidthDp.coerceIn(140, 320).dp
    }
    val spacing = when (windowTier) {
        PtiloWindowTier.PHONE -> 8.dp
        PtiloWindowTier.TABLET -> 10.dp
        PtiloWindowTier.DESKTOP -> 12.dp
    }

    val activeBatch = batch?.takeIf { it.totalItemCount > 0 }
    val viewportCapture = remember(activeBatch?.id) { FeedViewportCapture() }
    val reviewLens = when (activeBatch?.media) {
        QuickReviewMedia.ILLUSTRATIONS -> PtiloMediaLens.PICTURES
        QuickReviewMedia.NOVELS -> PtiloMediaLens.NOVELS
        else -> PtiloMediaLens.ALL
    }
    val novelSnapshot = remember(activeBatch?.novels) {
        FeedSnapshot(items = activeBatch?.novels?.map { NovelFeedEntry(it) }.orEmpty())
    }
    val showBottomBar = activeBatch != null || onMinimize != null || onClose != null || bottomBarTrailingSlot != null
    val feedBottomPadding = if (showBottomBar) bottomPadding + 88.dp else bottomPadding + 16.dp

    Box(modifier = Modifier.fillMaxSize()) {
        PtiloScrollAwayHeader(
            enabled = true,
            resetKey = activeBatch?.id,
            modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
            header = {
                QuickReviewExpressiveHeader(
                    state = state,
                    activeBatch = activeBatch,
                    settings = settings,
                    hasAccount = hasAccount,
                    isPhone = isPhone,
                    enabled = enabled,
                    onOpenSettings = { showOptions = true },
                    isBubble = isBubble,
                    onTogglePresentation = onTogglePresentation?.let { toggle ->
                        { toggle(viewportCapture.read?.invoke()) }
                    },
                    onToggleStackMode = {
                        onUpdateSettings(
                            settings.copy(
                                ptiloExtensions = settings.ptiloExtensions.copy(
                                    quickReviewUseStackMode = !settings.ptiloExtensions.quickReviewUseStackMode
                                )
                            )
                        )
                    },
                    topBarTrailingSlot = topBarTrailingSlot
                )
            },
            content = {
                val useStackMode = settings.ptiloExtensions.quickReviewUseStackMode &&
                    activeBatch != null &&
                    activeBatch.works.isNotEmpty() &&
                    activeBatch.media != QuickReviewMedia.NOVELS
                if (activeBatch != null) {
                    CompositionLocalProvider(LocalFeedViewportCapture provides viewportCapture) {
                        androidx.compose.runtime.key(activeBatch.id) {
                            FollowingImageMarks(accountId, activeBatch.works) {
                                if (useStackMode) {
                                    QuickReviewStackView(
                                        works = activeBatch.works,
                                        settings = settings,
                                        bottomPadding = feedBottomPadding,
                                        onSelectIllust = onSelectIllust,
                                        onQuickDownload = onQuickDownload,
                                        onOpenAuthor = onOpenAuthor,
                                        onCurrentIndexChanged = { idx ->
                                            onAction(QuickReviewCommand.SaveViewport(idx, 0))
                                        },
                                        modifier = Modifier.fillMaxSize().testTag("quick_review_feed")
                                    )
                                } else {
                                    PtiloUnifiedFeedLayout(
                                        lens = reviewLens,
                                        illustItems = activeBatch.works,
                                        novelSnapshot = novelSnapshot,
                                        settings = settings,
                                        layoutMode = settings.ptiloExtensions.quickReviewFeedLayout,
                                        selectedIllustId = selectedIllustId,
                                        bottomPadding = feedBottomPadding,
                                        minCardWidth = gridMinDp,
                                        spacing = spacing,
                                        onSelectIllust = onSelectIllust,
                                        onQuickDownload = onQuickDownload,
                                        onOpenNovel = onOpenNovel,
                                        onOpenAuthor = onOpenAuthor,
                                        onSearchTag = onSearchTag,
                                        initialViewport = activeBatch.scrollIndex to activeBatch.scrollOffset,
                                        onViewportChange = { index, offset -> onAction(QuickReviewCommand.SaveViewport(index, offset)) },
                                        modifier = Modifier.fillMaxSize().testTag("quick_review_feed")
                                    )
                                }
                            }
                        }
                    }
                } else {
                    QuickReviewStart(
                        state = state,
                        source = if (hasAccount) state.preferences.source else QuickReviewSource.HISTORY,
                        compact = isPhone,
                        bottomPadding = feedBottomPadding,
                        enabled = enabled,
                        onStart = { onAction(QuickReviewAction.Start) },
                        onPreviousBatch = { onAction(QuickReviewAction.PreviousBatch) },
                        onSettings = { showOptions = true }
                    )
                }
            }
        )

        if (showBottomBar) {
            QuickReviewBottomBar(
                hasActiveBatch = activeBatch != null,
                enabled = enabled,
                canGoPreviousBatch = state.canGoPreviousBatch,
                canGoNextSavedBatch = state.canGoNextSavedBatch,
                onPreviousBatch = { onAction(QuickReviewAction.PreviousBatch) },
                onNextBatch = { onAction(QuickReviewAction.NextBatch) },
                onCompleteBatch = { onAction(QuickReviewAction.CompleteBatch) },
                onEndBatch = { confirmClear = true },
                onMinimize = onMinimize,
                onClose = onClose,
                trailingBubbleSlot = bottomBarTrailingSlot,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = bottomPadding + 16.dp)
                    .zIndex(14f)
            )
        }
    }

    if (confirmClear && org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive.current) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("结束当前批次？") },
            text = { Text("会退出当前批次视图，已读记录与历史批次仍会保留。") },
            confirmButton = {
                TextButton(enabled = enabled, onClick = {
                    confirmClear = false
                    onAction(QuickReviewAction.Clear)
                }) { Text("结束批次") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } }
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun QuickReviewExpressiveHeader(
    state: QuickReviewPageState,
    activeBatch: QuickReviewBatchSnapshot?,
    settings: PtiloSettings,
    hasAccount: Boolean,
    isPhone: Boolean,
    enabled: Boolean,
    onOpenSettings: (() -> Unit)?,
    isBubble: Boolean,
    onTogglePresentation: (() -> Unit)?,
    onToggleStackMode: (() -> Unit)? = null,
    topBarTrailingSlot: (@Composable () -> Unit)?
) {
    val provider = LocalExpressiveShapeProvider.current
    val appFonts = LocalAppFonts.current
    val badgeShape = if (provider.settings.shapeApplyBadges) {
        rememberRoleMorphShape(
            role = ExpressiveShapeRole.FEATURE_BADGE,
            groupKey = "quick_review_header_badge",
            index = 0
        )
    } else {
        RoundedCornerShape(12.dp)
    }

    val totalCount = activeBatch?.totalItemCount ?: 0
    val progress = (state.reviewedCount.toFloat() / totalCount.coerceAtLeast(1)).coerceIn(0f, 1f)
    val batchTag = if (activeBatch != null && state.batchHistoryCount > 1 && state.batchIndex > 0) {
        "批次 ${state.batchIndex}/${state.batchHistoryCount}"
    } else null
    val subtitle = state.sourceLabel ?: if (activeBatch != null) {
        listOfNotNull(batchTag, activeBatch.source?.label)
            .joinToString(" · ")
            .ifBlank { activeBatch.media.label }
    } else {
        val source = if (hasAccount) state.preferences.source else QuickReviewSource.HISTORY
        "${state.preferences.media.label} · ${state.sourceLabel ?: source.label}"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 8.dp)
            .testTag("quick_review_header"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        state.error?.let { error ->
            Surface(shape = shapes.large, color = colorScheme.errorContainer) {
                Text(
                    text = error,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp)
                        .semantics { liveRegion = LiveRegionMode.Polite },
                    style = typography.bodyMedium,
                    color = colorScheme.onErrorContainer
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(if (isPhone) 36.dp else 38.dp)
                        .clip(badgeShape)
                        .background(colorScheme.primaryContainer)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.play),
                        contentDescription = null,
                        tint = colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(1.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "快速回顾",
                            style = (if (isPhone) typography.titleMediumEmphasized else typography.titleLargeEmphasized)
                                .copy(fontFamily = appFonts.topBarTitle),
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() }
                        )
                        if (activeBatch != null) {
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer
                            ) {
                                Text(
                                    text = "${state.reviewedCount}/$totalCount",
                                    style = typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = subtitle,
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (state.busy) {
                LoadingIndicator(Modifier.size(20.dp))
            }
            if (activeBatch != null && activeBatch.media != QuickReviewMedia.NOVELS) {
                if (!settings.ptiloExtensions.quickReviewUseStackMode) {
                    PtiloFeedLayoutSwitch(FeedLayoutDestination.QUICK_REVIEW, settings, showLabel = false)
                }
                if (onToggleStackMode != null) {
                    val stackActive = settings.ptiloExtensions.quickReviewUseStackMode
                    PtiloExpressiveIconAction(
                        icon = Res.drawable.view_day,
                        contentDescription = if (stackActive) "切回列表回顾" else "切换卡片栈回顾",
                        tooltipText = if (stackActive) "当前：卡片栈 · 点击切回列表" else "切换为卡片栈回顾",
                        onClick = onToggleStackMode,
                        selected = stackActive,
                        selectedContainerColor = colorScheme.tertiaryContainer,
                        selectedContentColor = colorScheme.onTertiaryContainer,
                        size = 44.dp,
                        iconSize = 18.dp,
                        morphGroupKey = "quick_review_stack_toggle",
                        modifier = Modifier.testTag("quick_review_stack_toggle")
                    )
                }
            }
            if (onOpenSettings != null) {
                PtiloExpressiveIconAction(
                    icon = Res.drawable.settings,
                    contentDescription = "回顾设置",
                    tooltipText = "回顾设置",
                    onClick = onOpenSettings,
                    enabled = enabled,
                    size = 48.dp,
                    iconSize = 18.dp,
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurfaceVariant,
                    morphGroupKey = "quick_review_header_settings",
                    modifier = Modifier.testTag("quick_review_settings")
                )
            }
            if (onTogglePresentation != null) {
                val actionLabel = if (isBubble) "原地打开回顾" else "在气泡打开回顾"
                PtiloExpressiveIconAction(
                    icon = if (isBubble) Res.drawable.detail_dock_center else Res.drawable.detail_dock_bottom,
                    contentDescription = actionLabel,
                    tooltipText = actionLabel,
                    onClick = onTogglePresentation,
                    enabled = true,
                    size = 48.dp,
                    iconSize = 20.dp,
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurfaceVariant,
                    morphGroupKey = "quick_review_header_presentation",
                    modifier = Modifier.testTag("quick_review_presentation_toggle")
                )
            }
            topBarTrailingSlot?.invoke()
        }

        if (activeBatch != null) {
            LinearWavyProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
private fun QuickReviewStart(
    state: QuickReviewPageState,
    source: QuickReviewSource,
    compact: Boolean,
    bottomPadding: Dp,
    enabled: Boolean,
    onStart: () -> Unit,
    onPreviousBatch: () -> Unit,
    onSettings: () -> Unit
) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = bottomPadding + 16.dp)) {
        Surface(shape = shapes.extraLarge, color = colorScheme.surfaceContainerLow) {
            Column(
                Modifier.fillMaxWidth().padding(if (compact) 20.dp else 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("开始一批快速回顾", Modifier.semantics { heading() }, style = typography.headlineSmallEmphasized)
                Text(
                    "${state.preferences.media.label} · ${state.sourceLabel ?: source.label} · ${state.preferences.batchSize.takeIf { it > 0 }?.let { "最多 $it 件" } ?: "不限数量"}",
                    style = typography.bodyLarge,
                    color = colorScheme.onSurface
                )
                Text(
                    if (state.sourceLabel == null) "点「回顾设置」可调整内容类型、来源与每批作品数。"
                    else "此回顾沿用当前浏览来源；可在「回顾设置」调整每批数量和已读过滤。",
                    style = typography.bodyMedium,
                    color = colorScheme.onSurfaceVariant
                )
                if (state.busy) {
                    Box(contentAlignment = Alignment.CenterStart) { LoadingIndicator() }
                } else if (enabled) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = onStart, shape = CircleShape, modifier = Modifier.heightIn(min = 46.dp)) {
                            Text(if (state.error == null) "开始回顾" else "重试")
                        }
                        FilledTonalButton(onClick = onSettings, shape = CircleShape, modifier = Modifier.heightIn(min = 46.dp)) {
                            Icon(painterResource(Res.drawable.settings), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("回顾设置")
                        }
                        if (state.canGoPreviousBatch) {
                            OutlinedButton(onClick = onPreviousBatch, shape = CircleShape, modifier = Modifier.heightIn(min = 46.dp)) {
                                Text("回到上一批")
                            }
                        }
                    }
                }
            }
        }
    }
}

internal val QuickReviewReadState.label: String
    get() = when (this) {
        QuickReviewReadState.UNREAD -> "未读"
        QuickReviewReadState.VIEWED -> "部分已读"
        QuickReviewReadState.READ -> "已读"
        QuickReviewReadState.SKIPPED -> "已跳过"
    }
