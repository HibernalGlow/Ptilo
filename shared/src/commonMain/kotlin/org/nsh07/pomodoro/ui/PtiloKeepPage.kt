package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.recall.PtiloRecallEntryAction
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.FeedProgressRepository
import org.ptilo.core.domain.FeedProgressStreamKey
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.recall.RecallSessionRequest
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.archive_filled
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.refresh

enum class KeepSortOrder(val label: String) {
    RECENT("最新留存"),
    OLDEST("最早留存")
}

/**
 * 本地「留存（Keep）」独立列表页面：
 * - 复用现有作品网格（PtiloIllustFeedLayout）、Artwork Card、分页与详情导航
 * - 支持按加入时间排序与一键取消留存
 * - 完全独立于 Pixiv 官方收藏与稍后再看
 */
@Composable
fun PtiloKeepPage(
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    bottomPadding: Dp,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    modifier: Modifier = Modifier
) {
    val navigation = LocalNovelNavigation.current
    val entries by PtiloKeepStore.entries.collectAsState()
    val resolvedMap by PtiloKeepStore.resolvedArtworks.collectAsState()
    val accountRepository: AccountRepository = koinInject()
    val feedProgressRepository: FeedProgressRepository = koinInject()
    val accountId = accountRepository.getActiveAccount()?.userId ?: 0L
    var sortOrder by remember { mutableStateOf(KeepSortOrder.RECENT) }

    LaunchedEffect(entries) {
        PtiloKeepStore.ensureResolved(entries.map { it.artworkId })
    }

    val orderedEntries = remember(entries, sortOrder) {
        when (sortOrder) {
            KeepSortOrder.RECENT -> entries.sortedByDescending { it.createdAt }
            KeepSortOrder.OLDEST -> entries.sortedBy { it.createdAt }
        }
    }

    val displayItems = remember(orderedEntries, resolvedMap) {
        orderedEntries.map { entry ->
            resolvedMap[entry.artworkId] ?: IllustSummaryDto(
                id = entry.artworkId,
                title = "作品 #${entry.artworkId}",
                authorId = 0L,
                authorName = "本地留存",
                width = 0,
                height = 0,
                pageCount = 1,
                totalBookmarks = 0,
                totalViews = 0,
                isBookmarked = false,
                isAi = false,
                isR18 = false,
                tags = emptyList(),
                previewUrl = ""
            )
        }
    }

    val streamKey = remember(sortOrder) { FeedProgressStreamKey.keep(sortOrder.name.lowercase()) }
    val progressController = rememberPtiloFeedProgressController(
        streamKey = streamKey,
        items = displayItems,
        repository = feedProgressRepository,
        accountId = accountId,
        settings = settings
    )

    PtiloKeepPageContent(
        items = displayItems,
        sortOrder = sortOrder,
        selectedId = selectedId,
        settings = settings,
        windowTier = windowTier,
        bottomPadding = bottomPadding,
        onChangeSort = { order ->
            sortOrder = order
            PtiloKeepStore.reload(ascending = order == KeepSortOrder.OLDEST)
        },
        onRefresh = { PtiloKeepStore.reload(ascending = sortOrder == KeepSortOrder.OLDEST) },
        onRemoveKeep = { artworkId -> PtiloKeepStore.remove(artworkId) },
        onSelectIllust = onSelectIllust,
        onQuickDownload = onQuickDownload,
        modifier = modifier,
        progressController = progressController,
        recallRequest = navigation?.let {
            ptiloRecallRequest(PtiloRecallSourceIds.KEEP_WORKS, it.accountId,
                "ascending" to (sortOrder == KeepSortOrder.OLDEST).toString())
        },
        onRecall = navigation?.let { it::openRecall }
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloKeepPageContent(
    items: List<IllustSummaryDto>,
    sortOrder: KeepSortOrder,
    selectedId: Long?,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    bottomPadding: Dp,
    onChangeSort: (KeepSortOrder) -> Unit,
    onRefresh: () -> Unit,
    onRemoveKeep: (Long) -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    modifier: Modifier = Modifier,
    progressController: PtiloFeedProgressController? = null,
    recallRequest: RecallSessionRequest? = null,
    onRecall: ((RecallSessionRequest) -> Unit)? = null
) {
    val horizontalPad = when (windowTier) {
        PtiloWindowTier.PHONE -> 12.dp
        PtiloWindowTier.TABLET -> 18.dp
        PtiloWindowTier.DESKTOP -> 24.dp
    }
    val spacing = when (windowTier) {
        PtiloWindowTier.PHONE -> 8.dp
        PtiloWindowTier.TABLET -> 10.dp
        PtiloWindowTier.DESKTOP -> 12.dp
    }
    val gridMinDp = when (windowTier) {
        PtiloWindowTier.PHONE -> settings.cardMinWidthDp.coerceIn(135, 165).dp
        PtiloWindowTier.TABLET -> settings.cardMinWidthDp.coerceIn(150, 200).dp
        PtiloWindowTier.DESKTOP -> settings.cardMinWidthDp.coerceIn(140, 320).dp
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PtiloTomatoSectionTitle(
                    title = "本地留存",
                    style = typography.headlineMediumEmphasized,
                    accentRole = ExpressiveShapeRole.HERO_DECOR,
                    accentGroupKey = "keep_page_title",
                    accentIndex = 2,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = CircleShape,
                    color = colorScheme.secondaryContainer
                ) {
                    Text(
                        text = "${items.size}",
                        style = typography.labelSmall,
                        color = colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (items.isNotEmpty() && windowTier != PtiloWindowTier.PHONE) {
                    PtiloKeepSortButtons(sortOrder, onChangeSort)
                }
                if (items.isNotEmpty() && onRecall != null && recallRequest != null) {
                    PtiloRecallEntryAction(
                        recallRequest,
                        onOpen = onRecall,
                        contentDescription = "回顾本地留存"
                    )
                }
                PtiloFeedLayoutSwitch(FeedLayoutDestination.BOOKMARKS, settings)
                PtiloExpressiveIconAction(
                    icon = Res.drawable.refresh,
                    contentDescription = "刷新留存列表",
                    onClick = onRefresh,
                    size = 38.dp,
                    iconSize = 18.dp,
                    morphGroupKey = "keep_refresh",
                    morphIndex = 0
                )
            }
        }

        if (items.isNotEmpty() && windowTier == PtiloWindowTier.PHONE) {
            PtiloKeepSortButtons(sortOrder, onChangeSort)
        }

        if (items.isEmpty()) {
            ExpressiveEmptyCard(
                title = "暂无本地留存的作品",
                subtitle = "在作品详情中点击「留存」即可保存在本地个人库，完全独立于 Pixiv 官方收藏与稍后再看。",
                actionLabel = null,
                onAction = {}
            )
        } else {
            PtiloIllustFeedLayout(
                items = items,
                settings = settings,
                layoutMode = settings.libraryFeedLayout,
                selectedId = selectedId,
                bottomPadding = bottomPadding,
                minCardWidth = gridMinDp,
                spacing = spacing,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload,
                progressController = progressController,
                itemContent = { illust, card ->
                    Box {
                        PtiloMutedCardContainer(illust = illust) { card() }
                        Surface(
                            onClick = { onRemoveKeep(illust.id) },
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.56f),
                            contentColor = Color.White,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(8.dp)
                                .size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    painterResource(Res.drawable.clear),
                                    contentDescription = "取消留存",
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }
                    }
                }
            )
        }
    }
}

@Composable
private fun PtiloKeepSortButtons(selected: KeepSortOrder, onSelect: (KeepSortOrder) -> Unit) {
    PtiloConnectedTabGroup(
        items = KeepSortOrder.entries,
        selectedItem = selected,
        label = { it.label },
        onSelect = onSelect
    )
}

@Preview
@Composable
private fun PtiloKeepPageEmptyPreview() {
    TomatoTheme(darkTheme = false) {
        Surface {
            PtiloKeepPageContent(
                items = emptyList(),
                sortOrder = KeepSortOrder.RECENT,
                selectedId = null,
                settings = PtiloSettings(),
                windowTier = PtiloWindowTier.DESKTOP,
                bottomPadding = 16.dp,
                onChangeSort = {},
                onRefresh = {},
                onRemoveKeep = {},
                onSelectIllust = {},
                onQuickDownload = {}
            )
        }
    }
}

@Preview(widthDp = 360, heightDp = 680)
@Composable
private fun PtiloKeepPagePopulatedDarkPreview() {
    val sample = listOf(
        IllustSummaryDto(
            id = 10001L,
            title = "晨光下的白面鸮",
            authorId = 2001L,
            authorName = "画师示例",
            width = 1200,
            height = 1600,
            pageCount = 1,
            totalBookmarks = 1280,
            totalViews = 9800,
            isBookmarked = false,
            isAi = false,
            isR18 = false,
            tags = listOf("明日方舟"),
            previewUrl = ""
        )
    )
    TomatoTheme(darkTheme = true) {
        Surface {
            PtiloKeepPageContent(
                items = sample,
                sortOrder = KeepSortOrder.RECENT,
                selectedId = null,
                settings = PtiloSettings(),
                windowTier = PtiloWindowTier.PHONE,
                bottomPadding = 16.dp,
                onChangeSort = {},
                onRefresh = {},
                onRemoveKeep = {},
                onSelectIllust = {},
                onQuickDownload = {},
                recallRequest = ptiloRecallRequest(PtiloRecallSourceIds.KEEP_WORKS, 1L),
                onRecall = {}
            )
        }
    }
}
