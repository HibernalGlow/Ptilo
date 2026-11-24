package org.nsh07.pomodoro.ui.spatial

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.BookmarkArtistCuePlacement
import org.nsh07.pomodoro.ui.DetailExternalOpenMenuButton
import org.nsh07.pomodoro.ui.DetailMetricPill
import org.nsh07.pomodoro.ui.ExpressiveShapeRole
import org.nsh07.pomodoro.ui.PtiloAuthorAvatar
import org.nsh07.pomodoro.ui.PtiloBookmarkArtistAnchor
import org.nsh07.pomodoro.ui.PtiloTranslateActionSlot
import org.nsh07.pomodoro.ui.PtiloWatchLaterStore
import org.nsh07.pomodoro.ui.rememberInteractiveRoleMorphShape
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.keyboard_arrow_right

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SpatialActionAndHeroBlock(
    illust: IllustSummaryDto,
    bookmarked: Boolean,
    isWatchLater: Boolean,
    resolvedSeries: Pair<Long, String>?,
    settings: PtiloSettings,
    spotlightContext: DetailSpotlightContext,
    showCompactHeader: Boolean,
    onOpenArtist: () -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenFileWithProgram: suspend (String?) -> Result<Unit>,
    onMessage: (String?) -> Unit
) {
    val authorInteraction = remember { MutableInteractionSource() }
    val authorHovered by authorInteraction.collectIsHoveredAsState()
    val authorAvatarShape = rememberInteractiveRoleMorphShape(
        role = ExpressiveShapeRole.AVATAR,
        interactionSource = authorInteraction,
        groupKey = "spatial_author_avatar",
        index = 0
    )
    val authorArrowShift by animateDpAsState(
        targetValue = if (authorHovered) 3.dp else 0.dp,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "spatial_author_arrow"
    )

    PtiloSelectionContainer {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (showCompactHeader) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = illust.title.ifBlank { "无题" },
                        style = typography.titleMediumEmphasized,
                        color = colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        onClick = onOpenArtist,
                        interactionSource = authorInteraction,
                        shape = CircleShape,
                        color = if (authorHovered) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainer
                    ) {
                        val isArtistWorkspace = spotlightContext == DetailSpotlightContext.ARTIST_WORKSPACE
                        val showAuthorAvatar = !isArtistWorkspace && settings.cardShowAuthorAvatar
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(
                                start = if (showAuthorAvatar) 5.dp else 12.dp,
                                end = 10.dp,
                                top = 4.dp,
                                bottom = 4.dp
                            )
                        ) {
                            if (showAuthorAvatar) {
                                PtiloDisableSelection {
                                    PtiloAuthorAvatar(
                                        avatarUrl = illust.authorAvatarUrl,
                                        authorName = illust.authorName,
                                        settings = settings,
                                        size = 26.dp,
                                        shape = authorAvatarShape
                                    )
                                }
                            }
                            Text(
                                text = illust.authorName.ifBlank { "画师 #${illust.authorId}" },
                                style = typography.labelLarge,
                                color = colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            PtiloDisableSelection {
                                Icon(
                                    painterResource(Res.drawable.keyboard_arrow_right),
                                    contentDescription = null,
                                    tint = if (authorHovered) colorScheme.primary else colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(15.dp).offset(x = authorArrowShift)
                                )
                            }
                        }
                    }
                }
            }

            PtiloDisableSelection {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilledTonalIconButton(
                        onClick = onDownload,
                        shapes = IconButtonDefaults.shapes(),
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = colorScheme.primaryContainer,
                            contentColor = colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            painterResource(Res.drawable.download),
                            contentDescription = if (illust.isUgoira) "下载动图" else "下载原图",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    PtiloBookmarkArtistAnchor(
                        illust = illust,
                        settings = settings,
                        bookmarked = bookmarked,
                        sourceKey = "spatial_detail:${illust.id}",
                        onOpenArtist = onOpenArtist,
                        placement = BookmarkArtistCuePlacement.ABOVE_CENTER,
                        compact = true
                    ) { notifyBookmarkTap, heartModifier ->
                        FilledTonalIconToggleButton(
                            checked = bookmarked,
                            onCheckedChange = {
                                notifyBookmarkTap()
                                onBookmark()
                            },
                            shapes = IconButtonDefaults.toggleableShapes(),
                            colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                                containerColor = colorScheme.secondaryContainer,
                                contentColor = colorScheme.onSecondaryContainer,
                                checkedContainerColor = colorScheme.tertiaryContainer,
                                checkedContentColor = colorScheme.onTertiaryContainer
                            ),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Icon(
                                painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                                contentDescription = if (bookmarked) "取消收藏" else "收藏",
                                modifier = heartModifier.size(18.dp)
                            )
                        }
                    }

                    FilledTonalIconToggleButton(
                        checked = isWatchLater,
                        onCheckedChange = { PtiloWatchLaterStore.toggle(illust) },
                        shapes = IconButtonDefaults.toggleableShapes(),
                        colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                            containerColor = colorScheme.surfaceContainerHigh,
                            contentColor = colorScheme.onSurfaceVariant,
                            checkedContainerColor = colorScheme.primaryContainer,
                            checkedContentColor = colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Icon(
                            painterResource(if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border),
                            contentDescription = "稍后再看",
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    PtiloTranslateActionSlot()
                    DetailExternalOpenMenuButton(
                        contentLabel = "图片",
                        pixivUrl = "https://www.pixiv.net/artworks/${illust.id}",
                        savedProgramPath = settings.ptiloExtensions.externalImageProgram,
                        onSaveProgramPath = { nextPath ->
                            onUpdateSettings(
                                settings.copy(
                                    ptiloExtensions = settings.ptiloExtensions.copy(
                                        externalImageProgram = nextPath
                                    )
                                )
                            )
                        },
                        onOpenFileWithProgram = onOpenFileWithProgram,
                        onMessage = onMessage
                    )
                }
            }

            resolvedSeries?.let { (sid, stitle) ->
                Surface(
                    onClick = { onOpenSeries(sid, stitle) },
                    shape = CircleShape,
                    color = colorScheme.tertiaryContainer,
                    contentColor = colorScheme.onTertiaryContainer
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = "系列 · 《$stitle》",
                            style = typography.labelMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Icon(
                            painterResource(Res.drawable.keyboard_arrow_right),
                            contentDescription = null,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpatialMetadataCard(
    illust: IllustSummaryDto,
    detailCaption: String
) {
    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainer,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.20f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        PtiloSelectionContainer {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DetailMetricPill(
                        text = "收藏 ${illust.totalBookmarks}",
                        containerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
                        contentColor = colorScheme.onPrimaryContainer
                    )
                    DetailMetricPill(
                        text = "浏览 ${illust.totalViews}",
                        containerColor = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurfaceVariant
                    )
                    DetailMetricPill(
                        text = "${illust.pageCount}P",
                        containerColor = colorScheme.secondaryContainer,
                        contentColor = colorScheme.onSecondaryContainer
                    )
                    if (illust.width > 0 && illust.height > 0) {
                        DetailMetricPill(
                            text = "${illust.width}×${illust.height}",
                            containerColor = colorScheme.surfaceContainerHigh,
                            contentColor = colorScheme.onSurfaceVariant
                        )
                    }
                    if (illust.createDate.isNotBlank()) {
                        DetailMetricPill(
                            text = illust.createDate.take(10),
                            containerColor = colorScheme.surfaceContainerHigh,
                            contentColor = colorScheme.onSurfaceVariant
                        )
                    }
                    DetailMetricPill(
                        text = "#${illust.id}",
                        containerColor = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurfaceVariant
                    )
                    if (illust.isAi) {
                        DetailMetricPill(
                            text = "AI",
                            containerColor = colorScheme.tertiaryContainer,
                            contentColor = colorScheme.onTertiaryContainer
                        )
                    }
                    if (illust.isR18) {
                        DetailMetricPill(
                            text = "R-18",
                            containerColor = colorScheme.errorContainer,
                            contentColor = colorScheme.onErrorContainer
                        )
                    }
                }
                if (detailCaption.isNotBlank()) {
                    Text(
                        text = detailCaption,
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
