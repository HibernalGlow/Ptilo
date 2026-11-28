package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.ToggleButtonDefaults
import androidx.compose.material3.ToggleButtonShapes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.FeedLayoutDestination
import org.nsh07.pomodoro.ui.PtiloAuthorAvatar
import org.nsh07.pomodoro.ui.PtiloFeedLayoutSwitch
import org.nsh07.pomodoro.ui.PtiloMobileTabChip
import org.nsh07.pomodoro.ui.PtiloMobileTabStrip
import org.nsh07.pomodoro.ui.recall.PtiloRecallEntryAction
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.recall.RecallSessionRequest
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.search

internal object ArtistTabIds {
    const val ALL = 0
    const val ILLUST = 1
    const val MANGA = 2
    const val MANGA_SERIES = 3
    const val NOVEL = 4
    const val NOVEL_SERIES = 5
    const val BOOKMARKS = 6
    const val INFO = 7

    fun fromKey(key: String): Int = when (key) {
        "ALL" -> ALL
        "ILLUST", "WORKS" -> ILLUST
        "MANGA" -> MANGA
        "MANGA_SERIES" -> MANGA_SERIES
        "NOVEL", "NOVELS" -> NOVEL
        "NOVEL_SERIES" -> NOVEL_SERIES
        "BOOKMARKS" -> BOOKMARKS
        "INFO" -> INFO
        else -> ALL
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ArtistWorkspaceToolbar(
    artistName: String,
    artistId: Long,
    avatarUrl: String,
    settings: PtiloSettings,
    tabs: List<Int>,
    selectedTab: Int,
    workCount: Int,
    bookmarkCount: Int,
    followed: Boolean,
    followEnabled: Boolean,
    onSelectTab: (Int) -> Unit,
    onChangeFollow: (Boolean) -> Unit,
    recallRequest: RecallSessionRequest? = null,
    onOpenRecall: ((RecallSessionRequest) -> Unit)? = null,
    onSearchInArtist: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    profile: UserDetailDto? = null,
    mangaCount: Int = 0
) {
    BoxWithConstraints(modifier) {
        val showText = maxWidth >= 520.dp
        val showCounts = maxWidth >= 600.dp
        val illustTotal = (profile?.totalIllusts ?: 0).coerceAtLeast(workCount)
        val mangaTotal = (profile?.totalManga ?: 0).coerceAtLeast(mangaCount)
        val novelTotal = profile?.totalNovels ?: 0
        val mangaSeriesTotal = profile?.totalIllustSeries ?: 0
        val novelSeriesTotal = profile?.totalNovelSeries ?: 0
        val bookmarkTotal = (profile?.totalIllustBookmarksPublic ?: 0).coerceAtLeast(bookmarkCount)
        val showLayoutSwitch = selectedTab in setOf(
            ArtistTabIds.ALL, ArtistTabIds.ILLUST, ArtistTabIds.MANGA, ArtistTabIds.BOOKMARKS
        )

        Row(
            modifier = Modifier.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.widthIn(max = 148.dp).semantics(mergeDescendants = true) {
                    contentDescription = "$artistName，UID $artistId"
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PtiloAuthorAvatar(avatarUrl, artistName, settings, size = 28.dp)
                if (showText) {
                    Text(
                        text = artistName,
                        style = typography.titleSmallEmphasized,
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            PtiloMobileTabStrip(
                selectedIndex = tabs.indexOf(selectedTab).coerceAtLeast(0),
                itemCount = tabs.size,
                modifier = Modifier.weight(1f)
            ) {
                items(tabs.size, key = { tabs[it] }) { index ->
                    val tab = tabs[index]
                    val label = when (tab) {
                        ArtistTabIds.ALL -> "全部"
                        ArtistTabIds.ILLUST -> if (showCounts && illustTotal > 0) "插画 $illustTotal" else "插画"
                        ArtistTabIds.MANGA -> if (showCounts && mangaTotal > 0) "漫画 $mangaTotal" else "漫画"
                        ArtistTabIds.MANGA_SERIES -> if (showCounts && mangaSeriesTotal > 0) "漫画系列 $mangaSeriesTotal" else "漫画系列"
                        ArtistTabIds.NOVEL -> if (showCounts && novelTotal > 0) "小说 $novelTotal" else "小说"
                        ArtistTabIds.NOVEL_SERIES -> if (showCounts && novelSeriesTotal > 0) "小说系列 $novelSeriesTotal" else "小说系列"
                        ArtistTabIds.BOOKMARKS -> if (showCounts && bookmarkTotal > 0) "收藏 $bookmarkTotal" else "收藏"
                        ArtistTabIds.INFO -> "资料"
                        else -> "全部"
                    }
                    PtiloMobileTabChip(
                        label = label,
                        selected = selectedTab == tab,
                        onClick = { onSelectTab(tab) },
                        index = index,
                        count = tabs.size
                    )
                }
            }

            if (showLayoutSwitch) {
                PtiloFeedLayoutSwitch(FeedLayoutDestination.ARTIST, settings, showLabel = false)
            }

            if (onSearchInArtist != null) {
                FilledTonalIconButton(
                    onClick = onSearchInArtist,
                    shapes = IconButtonDefaults.shapes(),
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(painterResource(Res.drawable.search), contentDescription = "在该画师作品中搜索")
                }
            }

            if (recallRequest != null && onOpenRecall != null) {
                PtiloRecallEntryAction(
                    request = recallRequest,
                    onOpen = onOpenRecall,
                    contentDescription = "回顾该画师作品",
                    tooltipText = "回顾该画师作品",
                    size = 40.dp,
                    morphGroupKey = "artist_workspace_actions",
                    morphIndex = 0
                )
            }

            if (showText) {
                ToggleButton(
                    checked = followed,
                    onCheckedChange = onChangeFollow,
                    enabled = followEnabled,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    colors = ToggleButtonDefaults.colors(
                        containerColor = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer,
                        checkedContainerColor = colorScheme.tertiaryContainer,
                        checkedContentColor = colorScheme.onTertiaryContainer
                    ),
                    shapes = ToggleButtonShapes(
                        shape = shapes.medium,
                        pressedShape = shapes.small,
                        checkedShape = CircleShape
                    ),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text(if (followed) "已关注 ✓" else "+ 关注", style = typography.labelMedium)
                }
            } else {
                FilledTonalIconToggleButton(
                    checked = followed,
                    onCheckedChange = onChangeFollow,
                    enabled = followEnabled,
                    shapes = IconButtonDefaults.toggleableShapes(),
                    colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                        containerColor = colorScheme.primaryContainer,
                        contentColor = colorScheme.onPrimaryContainer,
                        checkedContainerColor = colorScheme.tertiaryContainer,
                        checkedContentColor = colorScheme.onTertiaryContainer
                    ),
                    modifier = Modifier.size(40.dp)
                ) {
                    Icon(painterResource(if (followed) Res.drawable.check else Res.drawable.add), "关注 $artistName")
                }
            }
        }
    }
}
