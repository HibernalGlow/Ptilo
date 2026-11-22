package org.nsh07.pomodoro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.novelfeed.NovelNavigation
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.PtiloSettings

internal val LocalOpenRecommendedArtistsBubble = staticCompositionLocalOf<((List<UserSummaryDto>, String?) -> Unit)?> { null }

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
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
    var retry by remember(accountId) { mutableStateOf(0) }
    var expanded by remember(accountId) { mutableStateOf(false) }

    // 切到「动态」页才会进入这段组合：缓存立即可见；是否刷新由设置开关决定。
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
    val loading = state.loading

    if (users.isNotEmpty() || error != null) {
        Surface(
            shape = shapes.extraLarge,
            color = colorScheme.surfaceContainerLow,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(top = 12.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PtiloTomatoSectionTitle(
                        title = "推荐画师",
                        style = typography.titleSmallEmphasized,
                        accentGroupKey = "following_user_rail_title",
                        accentIndex = 1,
                        accentColor = colorScheme.secondary,
                        useBrandFont = false,
                        modifier = Modifier.weight(1f)
                    )
                    when {
                        error != null && users.isEmpty() -> TextButton(
                            onClick = { if (!loading) retry++ },
                            enabled = !loading,
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                        ) { Text("重试", style = typography.labelMedium) }
                        users.isNotEmpty() -> {
                            val openBubble = LocalOpenRecommendedArtistsBubble.current
                            TextButton(
                                onClick = {
                                    if (settings.navigation.specialPanelBubblesEnabled && settings.navigation.recommendedArtistsInBubble && openBubble != null) {
                                        openBubble(users, state.cursor)
                                    } else {
                                        expanded = true
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) { Text("更多", style = typography.labelMedium) }
                        }
                    }
                }
                if (error != null && users.isEmpty()) {
                    Text(
                        text = error.orEmpty(),
                        style = typography.bodySmall,
                        color = colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    itemsIndexed(users, key = { _, u -> u.id }) { index, user ->
                        Column(
                            modifier = Modifier
                                .width(72.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .clickable(role = Role.Button, onClickLabel = "查看画师 ${user.name}") {
                                    navigation.author(user.id, user.name)
                                }
                                .padding(vertical = 4.dp, horizontal = 2.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PtiloAuthorAvatar(
                                avatarUrl = user.avatarUrl,
                                authorName = user.name,
                                settings = settings,
                                size = 54.dp,
                                borderColor = when (index % 3) {
                                    0 -> colorScheme.primary.copy(alpha = 0.45f)
                                    1 -> colorScheme.secondary.copy(alpha = 0.45f)
                                    else -> colorScheme.tertiary.copy(alpha = 0.45f)
                                },
                                groupKey = "following_recommended_artists",
                                shapeIndex = index
                            )
                            Text(
                                text = user.name,
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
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
