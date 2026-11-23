package org.nsh07.pomodoro.ui.widgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.PtiloAuthorAvatar
import org.nsh07.pomodoro.ui.RecommendedArtistsState
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.WidgetPlacement
import org.ptilo.core.domain.WidgetSpan
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.settings

object FollowingArtistsWidgetIds {
    const val ARTISTS_STRIP = "following_rec_artists_strip"
    const val ARTISTS_CONTROLS = "following_rec_artists_controls"
}

val DEFAULT_FOLLOWING_ARTISTS_WIDGET_PLACEMENTS: List<WidgetPlacement> = listOf(
    WidgetPlacement(FollowingArtistsWidgetIds.ARTISTS_STRIP, cols = 3, rows = 1, visible = true),
    WidgetPlacement(FollowingArtistsWidgetIds.ARTISTS_CONTROLS, cols = 1, rows = 1, visible = true)
)

private val ARTISTS_STRIP_SPANS = listOf(
    WidgetSpan.COMPACT_1X1,
    WidgetSpan.WIDE_2X1,
    WidgetSpan.WIDE_3X1,
    WidgetSpan.BANNER_4X1,
    WidgetSpan.SQUARE_2X2,
    WidgetSpan.EXPANDED_4X2
)

private val ARTISTS_CONTROLS_SPANS = listOf(
    WidgetSpan.COMPACT_1X1,
    WidgetSpan.WIDE_2X1,
    WidgetSpan.WIDE_3X1,
    WidgetSpan.BANNER_4X1,
    WidgetSpan.SQUARE_2X2
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun buildFollowingArtistsWidgetDescriptors(
    state: RecommendedArtistsState,
    settings: PtiloSettings,
    onOpenArtist: (Long, String) -> Unit,
    onOpenMore: () -> Unit,
    onRetry: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onEnsureArtistWorks: (artistId: Long, force: Boolean) -> Unit = { _, _ -> }
): Map<String, PtiloWidgetDescriptor> {
    val users = state.users
    val previewCount = settings.ptiloExtensions.recommendedArtistPreviewCount.coerceIn(2, 12)
    val layoutMode = settings.ptiloExtensions.recommendedArtistsFeedLayout
    val refreshOnEnter = settings.ptiloExtensions.refreshRecommendedArtistsOnFollowingEnter

    return mapOf(
        FollowingArtistsWidgetIds.ARTISTS_STRIP to PtiloWidgetDescriptor(
            id = FollowingArtistsWidgetIds.ARTISTS_STRIP,
            title = "推荐画师",
            subtitle = "发现可能感兴趣的创作者",
            defaultSpan = WidgetSpan.WIDE_3X1,
            supportedSpans = ARTISTS_STRIP_SPANS,
            accentRole = PtiloWidgetAccentRole.SECONDARY,
            flexibleHeight = true
        ) {
            PtiloWidgetCardShell(
                scope = this,
                icon = Res.drawable.pfp,
                title = "推荐画师",
                subtitle = if (!isCompact) "共 ${users.size} 位 · 每人预览 $previewCount 作" else null,
                badgeText = if (isWide && users.isNotEmpty()) "${users.size} 位" else null,
                accentRole = PtiloWidgetAccentRole.SECONDARY,
                index = 0,
                onCardClick = if (isCompact) onOpenMore else null,
                onOpenFullView = if (!isCompact && users.isNotEmpty()) onOpenMore else null
            ) {
                when {
                    state.error != null && users.isEmpty() -> {
                        Spacer(Modifier.weight(1f))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(state.error.orEmpty(), style = typography.bodySmall, color = colorScheme.error, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            TextButton(onClick = onRetry, enabled = !state.loading) { Text("重试") }
                        }
                    }

                    isCompact -> {
                        Spacer(Modifier.weight(1f))
                        Text("${users.size}", style = typography.headlineSmallEmphasized, color = colorScheme.secondary)
                        Text(
                            text = users.take(2).joinToString(" · ") { it.name }.ifBlank { "点击展开画师" },
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    isWide -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                itemsIndexed(users, key = { _, u -> u.id }) { index, user ->
                                    Column(
                                        modifier = Modifier
                                            .width(62.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(role = Role.Button, onClickLabel = "查看画师 ${user.name}") {
                                                if (!isEditing) onOpenArtist(user.id, user.name)
                                            },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        PtiloAuthorAvatar(
                                            avatarUrl = user.avatarUrl,
                                            authorName = user.name,
                                            settings = settings,
                                            size = 38.dp,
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

                    else -> {
                        // 2×2 / 4×2：展示画师头像 + 自动拉取该画师代表作预览缩略图
                        val thumbSlots = if (isExpanded) previewCount.coerceIn(3, 4) else previewCount.coerceIn(2, 3)
                        val cardWidth = if (isExpanded) 264.dp else 224.dp
                        val cardHeight = if (isExpanded) 216.dp else 198.dp
                        LazyRow(
                            modifier = Modifier.fillMaxWidth().height(cardHeight),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(users.take(if (isExpanded) 16 else 10), key = { _, u -> u.id }) { index, user ->
                                LaunchedEffect(user.id, previewCount) {
                                    onEnsureArtistWorks(user.id, false)
                                }
                                val works = state.works[user.id].orEmpty().take(thumbSlots)
                                val isLoadingWorks = user.id in state.inFlightArtists
                                val isFailed = user.id in state.failedArtists && works.isEmpty()
                                Surface(
                                    onClick = { if (!isEditing) onOpenArtist(user.id, user.name) },
                                    shape = RoundedCornerShape(16.dp),
                                    color = colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.width(cardWidth).fillMaxHeight()
                                ) {
                                    Column(
                                        modifier = Modifier.fillMaxSize().padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            PtiloAuthorAvatar(
                                                avatarUrl = user.avatarUrl,
                                                authorName = user.name,
                                                settings = settings,
                                                size = 34.dp,
                                                groupKey = "following_recommended_artists",
                                                shapeIndex = index
                                            )
                                            Column(Modifier.weight(1f)) {
                                                Text(user.name, style = typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text(
                                                    text = user.account.takeIf { it.isNotBlank() }?.let { "@$it" } ?: "推荐画师",
                                                    style = typography.labelSmall,
                                                    color = colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth().weight(1f),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            when {
                                                works.isNotEmpty() -> {
                                                    works.forEach { work ->
                                                        Box(
                                                            modifier = Modifier
                                                                .weight(1f)
                                                                .fillMaxHeight()
                                                                .clip(RoundedCornerShape(10.dp))
                                                                .clickable { if (!isEditing) onSelectIllust(work) }
                                                        ) {
                                                            Surface(
                                                                shape = RoundedCornerShape(10.dp),
                                                                color = colorScheme.surfaceContainerHighest,
                                                                modifier = Modifier.fillMaxSize()
                                                            ) {
                                                                if (work.previewUrl.isNotBlank()) {
                                                                    PtiloAsyncImage(
                                                                        url = work.previewUrl,
                                                                        settings = settings,
                                                                        contentDescription = work.title,
                                                                        contentScale = ContentScale.Crop,
                                                                        modifier = Modifier.fillMaxSize()
                                                                    )
                                                                }
                                                            }
                                                            if (work.pageCount > 1) {
                                                                Surface(
                                                                    shape = RoundedCornerShape(6.dp),
                                                                    color = Color.Black.copy(alpha = 0.62f),
                                                                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                                                                ) {
                                                                    Text(
                                                                        text = "${work.pageCount}P",
                                                                        style = typography.labelSmall,
                                                                        color = Color.White,
                                                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                                isFailed -> {
                                                    Surface(
                                                        onClick = { if (!isEditing) onEnsureArtistWorks(user.id, true) },
                                                        shape = RoundedCornerShape(12.dp),
                                                        color = colorScheme.surfaceContainerHighest,
                                                        modifier = Modifier.fillMaxSize()
                                                    ) {
                                                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                            Text(
                                                                text = "作品加载失败 · 点此重试",
                                                                style = typography.labelSmall,
                                                                color = colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                    }
                                                }
                                                else -> {
                                                    repeat(thumbSlots) { slotIdx ->
                                                        Surface(
                                                            shape = RoundedCornerShape(10.dp),
                                                            color = colorScheme.surfaceContainerHighest.copy(alpha = 0.72f),
                                                            modifier = Modifier.weight(1f).fillMaxHeight()
                                                        ) {
                                                            if (isLoadingWorks && slotIdx == thumbSlots / 2) {
                                                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                                    CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.size(16.dp))
                                                                }
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },

        FollowingArtistsWidgetIds.ARTISTS_CONTROLS to PtiloWidgetDescriptor(
            id = FollowingArtistsWidgetIds.ARTISTS_CONTROLS,
            title = "画师展示调参",
            subtitle = "就地切换视图与预览作品数",
            defaultSpan = WidgetSpan.COMPACT_1X1,
            supportedSpans = ARTISTS_CONTROLS_SPANS,
            accentRole = PtiloWidgetAccentRole.PRIMARY
        ) {
            fun cyclePreviewCount() {
                val next = when {
                    previewCount < 3 -> 3
                    previewCount < 6 -> 6
                    previewCount < 9 -> 9
                    else -> 2
                }
                onUpdateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(recommendedArtistPreviewCount = next)))
            }

            PtiloWidgetCardShell(
                scope = this,
                icon = Res.drawable.settings,
                title = "画师调参",
                subtitle = if (!isCompact) "${layoutMode.displayName} · 每人 $previewCount 作" else null,
                accentRole = PtiloWidgetAccentRole.PRIMARY,
                index = 1,
                onCardClick = if (isCompact) ::cyclePreviewCount else null,
                onOpenFullView = if (!isCompact) onOpenMore else null
            ) {
                when {
                    isCompact -> {
                        Spacer(Modifier.weight(1f))
                        Text("${previewCount} 作", style = typography.headlineSmallEmphasized, color = colorScheme.primary)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            WidgetTinyBadge(layoutMode.displayName, colorScheme.primaryContainer, colorScheme.onPrimaryContainer, Modifier.weight(1f))
                            WidgetTinyBadge(if (refreshOnEnter) "自动刷" else "缓存", colorScheme.surfaceContainerHigh, colorScheme.onSurfaceVariant, Modifier.weight(1f))
                        }
                    }

                    isWide -> {
                        Spacer(Modifier.weight(1f))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            FeedLayoutMode.entries.forEach { mode ->
                                WidgetSelectablePill(mode.displayName, layoutMode == mode, {
                                    onUpdateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(recommendedArtistsFeedLayout = mode)))
                                }, Modifier.weight(1f))
                            }
                            WidgetSelectablePill("${previewCount} 张 ↻", false, ::cyclePreviewCount, Modifier.weight(0.9f))
                            FilledTonalIconButton(onClick = onRetry, modifier = Modifier.size(30.dp)) {
                                Icon(painterResource(Res.drawable.refresh), contentDescription = "换一批", modifier = Modifier.size(15.dp))
                            }
                        }
                    }

                    else -> {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FeedLayoutMode.entries.forEach { mode ->
                                WidgetSelectablePill(mode.displayName, layoutMode == mode, {
                                    onUpdateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(recommendedArtistsFeedLayout = mode)))
                                }, Modifier.weight(1f))
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            listOf(3, 6, 9, 12).forEach { count ->
                                WidgetSelectablePill("${count}作", previewCount == count, {
                                    onUpdateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(recommendedArtistPreviewCount = count)))
                                }, Modifier.weight(1f))
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        WidgetTonalToggleCard(
                            title = "进入动态页自动刷新推荐",
                            checked = refreshOnEnter,
                            onCheckedChange = { checked ->
                                onUpdateSettings(settings.copy(ptiloExtensions = settings.ptiloExtensions.copy(refreshRecommendedArtistsOnFollowingEnter = checked)))
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    )
}
