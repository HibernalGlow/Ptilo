package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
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
import org.ptilo.core.domain.recall.RecallSessionRequest
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.check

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
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(modifier) {
        val showText = maxWidth >= 520.dp
        Row(
            modifier = Modifier.heightIn(min = 48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.widthIn(max = 136.dp).semantics(mergeDescendants = true) {
                    contentDescription = "$artistName，UID $artistId"
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PtiloAuthorAvatar(avatarUrl, artistName, settings, size = 26.dp)
                if (showText) {
                    Text(artistName, style = typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }

            PtiloMobileTabStrip(
                selectedIndex = tabs.indexOf(selectedTab),
                itemCount = tabs.size,
                modifier = Modifier.weight(1f)
            ) {
                items(tabs.size, key = { tabs[it] }) { index ->
                    val tab = tabs[index]
                    val label = when (tab) {
                        0 -> if (showText) "插画 / 漫画 ($workCount)" else "插画"
                        2 -> "小说"
                        else -> if (showText) "收藏 ($bookmarkCount)" else "收藏"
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

            if (selectedTab != 2) {
                PtiloFeedLayoutSwitch(FeedLayoutDestination.ARTIST, settings, showLabel = false)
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
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Text(if (followed) "已关注" else "+ 关注", style = typography.labelMedium)
                }
            } else {
                FilledTonalIconToggleButton(
                    checked = followed,
                    onCheckedChange = onChangeFollow,
                    enabled = followEnabled,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(painterResource(if (followed) Res.drawable.check else Res.drawable.add), "关注 $artistName")
                }
            }
        }
    }
}
