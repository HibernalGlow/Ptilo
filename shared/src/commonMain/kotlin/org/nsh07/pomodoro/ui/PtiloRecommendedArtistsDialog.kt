package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.nsh07.pomodoro.ui.recall.PtiloRecallEntryAction
import org.nsh07.pomodoro.ui.recall.PtiloRecallSourceIds
import org.nsh07.pomodoro.ui.recall.ptiloRecallRequest
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear

/**
 * 推荐画师「更多」视图：把横向头像栏展开为可滚动的画师分组列表。
 * 每位画师展示 [PtiloSettings.recommendedArtistPreviewCount] 张作品，并复用全站的
 * 瀑布流 / 社交信息流布局切换，避免新增一套并行的卡片样式。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloRecommendedArtistsDialog(
    pixiv: PixivUseCases,
    settings: PtiloSettings,
    seedUsers: List<UserSummaryDto>,
    seedCursor: String?,
    selectedId: Long?,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onOpenRecall: ((RecallSessionRequest) -> Unit)? = null,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.widthIn(max = 1180.dp).fillMaxWidth(0.94f).fillMaxHeight(0.92f)
        ) {
            PtiloRecommendedArtistsContent(
                pixiv = pixiv,
                settings = settings,
                seedUsers = seedUsers,
                seedCursor = seedCursor,
                selectedId = selectedId,
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload,
                onOpenArtist = onOpenArtist,
                onOpenRecall = onOpenRecall,
                onDismiss = onDismiss
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloRecommendedArtistsContent(
    pixiv: PixivUseCases,
    settings: PtiloSettings,
    seedUsers: List<UserSummaryDto>,
    seedCursor: String?,
    selectedId: Long?,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onOpenArtist: (Long, String) -> Unit,
    onOpenRecall: ((RecallSessionRequest) -> Unit)? = null,
    onMinimize: (() -> Unit)? = null,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val accountId = pixiv.accountRepository.getActiveAccount()?.userId
    // Copy the initial shelf for this presentation; later refresh/paging stays in its owner.
    val store = remember(accountId) {
        RecommendedArtistsStore(
            PtiloRecommendedArtistsStore.state.value.forWorkspace(accountId, seedUsers, seedCursor),
            persistHistory = false
        )
    }
    val state = rememberRecommendedArtistsState(accountId, store)
    val previewCount = settings.ptiloExtensions.recommendedArtistPreviewCount.coerceIn(1, 12)
    val layoutMode = settings.ptiloExtensions.recommendedArtistsFeedLayout

    LaunchedEffect(accountId, seedUsers, seedCursor) {
        if (accountId == null) return@LaunchedEffect
        store.seed(accountId, seedUsers, seedCursor)
        store.ensureLoaded(accountId, pixiv)
    }

    val users = state.users
    val sections = users.map { artist ->
        val loaded = state.works[artist.id]
        RecommendedArtistSection(
            artist = artist,
            works = loaded.orEmpty().take(previewCount),
            loading = loaded == null && artist.id !in state.failedArtists,
            failed = artist.id in state.failedArtists
        )
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 16.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("推荐画师", style = typography.titleLargeEmphasized, color = colorScheme.onSurface)
                Text(
                    text = "每位画师展示 $previewCount 张作品 · 共 ${users.size} 位",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
            PtiloFeedLayoutSwitch(FeedLayoutDestination.RECOMMENDED_ARTISTS, settings)
            if (accountId != null && onOpenRecall != null) {
                PtiloRecallEntryAction(
                    request = ptiloRecallRequest(PtiloRecallSourceIds.RECOMMENDED_ARTISTS, accountId, "contentType" to "artist"),
                    onOpen = onOpenRecall,
                    contentDescription = "回顾推荐画师",
                    tooltipText = "回顾推荐画师",
                    size = 40.dp,
                    morphGroupKey = "recommended_artists_actions",
                    morphIndex = 0
                )
            }
            if (onMinimize != null) {
                Spacer(Modifier.width(8.dp))
                FilledTonalIconButton(onClick = onMinimize, shapes = IconButtonDefaults.shapes()) {
                    Icon(painterResource(Res.drawable.arrow_down), contentDescription = "收起为特殊界面气泡")
                }
            }
            Spacer(Modifier.width(8.dp))
            FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                Icon(painterResource(Res.drawable.clear), contentDescription = "关闭推荐画师")
            }
        }
        if (sections.isEmpty()) {
            ExpressiveEmptyCard(
                title = "暂无推荐画师",
                subtitle = "刷新动态页后，Pixiv 会重新推荐可能感兴趣的画师。",
                actionLabel = null,
                onAction = {}
            )
        } else {
            PtiloRecommendedArtistsFeed(
                sections = sections,
                settings = settings,
                layoutMode = layoutMode,
                selectedId = selectedId,
                previewCount = previewCount,
                hasMore = state.cursor != null,
                loadingMore = state.loadingMore,
                loadError = state.error,
                onLoadMore = {
                    accountId?.let { id -> scope.launch { store.loadMore(id, pixiv) } }
                },
                onArtistShown = { artist ->
                    accountId?.let { id ->
                        scope.launch { store.ensureWorks(id, pixiv, artist.id, previewCount) }
                    }
                },
                onRetryArtist = { artist ->
                    accountId?.let { id ->
                        scope.launch {
                            store.ensureWorks(id, pixiv, artist.id, previewCount, force = true)
                        }
                    }
                },
                onSelectIllust = onSelectIllust,
                onQuickDownload = onQuickDownload,
                onOpenArtist = onOpenArtist
            )
        }
    }
}
