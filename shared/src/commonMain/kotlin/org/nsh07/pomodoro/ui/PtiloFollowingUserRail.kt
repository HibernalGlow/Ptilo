package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.novelfeed.NovelNavigation
import org.nsh07.pomodoro.ui.widgets.DEFAULT_FOLLOWING_ARTISTS_WIDGET_PLACEMENTS
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetGrid
import org.nsh07.pomodoro.ui.widgets.buildFollowingArtistsWidgetDescriptors
import org.nsh07.pomodoro.ui.widgets.resolveWidgetBoard
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.PtiloWidgetBoardIds
import org.ptilo.core.domain.WidgetBoardLayout

internal val LocalOpenRecommendedArtistsBubble = staticCompositionLocalOf<((List<UserSummaryDto>, String?) -> Unit)?> { null }

/**
 * 动态页「推荐画师」小组件栏：
 * - 接入统一 `PtiloWidgetGrid` 体系，支持拖拽重排、长按/点“定制布局”调整宽高（1×1 / 2×1 / 3×1 / 4×1 / 2×2 / 4×2）；
 * - 搭配「画师调参」就地控制小组件，无需跳转设置页即可直接切换视图、预览作品数和自动刷新。
 */
@Composable
internal fun PtiloFollowingUserRail(
    navigation: NovelNavigation,
    settings: PtiloSettings,
    selectedId: Long?,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit
) {
    val accountId = navigation.accountId ?: return
    val state = rememberRecommendedArtistsState(accountId)
    val scope = rememberCoroutineScope()
    var retry by remember(accountId) { mutableStateOf(0) }
    var expanded by remember(accountId) { mutableStateOf(false) }
    var isEditing by remember(accountId) { mutableStateOf(false) }
    val previewCount = settings.ptiloExtensions.recommendedArtistPreviewCount.coerceIn(2, 12)

    val refreshOnEnter = settings.ptiloExtensions.refreshRecommendedArtistsOnFollowingEnter || retry > 0
    LaunchedEffect(accountId, retry, settings.ptiloExtensions.refreshRecommendedArtistsOnFollowingEnter) {
        PtiloRecommendedArtistsStore.enterFollowing(
            accountId,
            navigation.pixiv,
            refreshOnEnter = refreshOnEnter
        )
    }

    val users = state.users
    val error = state.error
    val openBubble = LocalOpenRecommendedArtistsBubble.current
    val updateSettings = LocalPtiloUpdateSettings.current

    fun openMoreView() {
        if (settings.navigation.specialPanelBubblesEnabled && settings.navigation.recommendedArtistsInBubble && openBubble != null) {
            openBubble(users, state.cursor)
        } else {
            expanded = true
        }
    }

    if (users.isNotEmpty() || error != null) {
        val savedBoard = settings.ptiloExtensions.widgetBoards[PtiloWidgetBoardIds.FOLLOWING_RECOMMENDED_ARTISTS]
        var placements by remember(savedBoard) {
            mutableStateOf(resolveWidgetBoard(savedBoard, DEFAULT_FOLLOWING_ARTISTS_WIDGET_PLACEMENTS))
        }

        val descriptors = remember(state, users, error, settings, previewCount) {
            buildFollowingArtistsWidgetDescriptors(
                state = state,
                settings = settings,
                onOpenArtist = { id, name -> navigation.author(id, name) },
                onOpenMore = ::openMoreView,
                onRetry = { if (!state.loading) retry++ },
                onSelectIllust = onSelectIllust,
                onUpdateSettings = { updated -> updateSettings?.invoke(updated) },
                onEnsureArtistWorks = { artistId, force ->
                    scope.launch {
                        PtiloRecommendedArtistsStore.ensureWorks(
                            accountId = accountId,
                            pixiv = navigation.pixiv,
                            artistId = artistId,
                            count = previewCount,
                            force = force
                        )
                    }
                }
            )
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val cols = when {
                maxWidth < 560.dp -> 2
                else -> 4
            }
            PtiloWidgetGrid(
                placements = placements,
                descriptors = descriptors,
                columns = cols,
                isEditing = isEditing,
                onEditingChange = { isEditing = it },
                onPlacementsChange = { next, persist ->
                    placements = next
                    if (persist && updateSettings != null) {
                        val nextBoards = settings.ptiloExtensions.widgetBoards +
                            (PtiloWidgetBoardIds.FOLLOWING_RECOMMENDED_ARTISTS to WidgetBoardLayout(next))
                        updateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(widgetBoards = nextBoards)))
                    }
                },
                onResetDefault = {
                    placements = DEFAULT_FOLLOWING_ARTISTS_WIDGET_PLACEMENTS
                    if (updateSettings != null) {
                        val nextBoards = settings.ptiloExtensions.widgetBoards +
                            (PtiloWidgetBoardIds.FOLLOWING_RECOMMENDED_ARTISTS to WidgetBoardLayout(DEFAULT_FOLLOWING_ARTISTS_WIDGET_PLACEMENTS))
                        updateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(widgetBoards = nextBoards)))
                    }
                },
                cellHeight = if (cols == 2) 140.dp else 144.dp,
                spacing = 10.dp,
                headerTitle = "推荐画师模块"
            )
        }
    }

    if (expanded && users.isNotEmpty()) {
        PtiloRecommendedArtistsDialog(
            pixiv = navigation.pixiv,
            settings = settings,
            seedUsers = users,
            seedCursor = state.cursor,
            selectedId = selectedId,
            onSelectIllust = onSelectIllust,
            onQuickDownload = onQuickDownload,
            onOpenArtist = { id, name ->
                expanded = false
                navigation.author(id, name)
            },
            onDismiss = { expanded = false }
        )
    }
}
