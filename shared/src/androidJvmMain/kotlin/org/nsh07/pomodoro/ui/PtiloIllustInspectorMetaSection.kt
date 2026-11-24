package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.DetailSpotlightContext
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.keyboard_arrow_right

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun InspectorDomeMetadataSection(
    targetIllust: IllustSummaryDto,
    rawIllust: IllustSummaryDto,
    displayTags: List<WorkTagDto>,
    relatedItems: List<IllustSummaryDto>,
    relatedStatus: InspectorLoadStatus,
    displayComments: List<IllustCommentDto>,
    commentsStatus: InspectorLoadStatus,
    resolvedSeries: Pair<Long, String>?,
    pageUrls: List<String>,
    activePageIndex: Int,
    bookmarked: Boolean,
    isWatchLater: Boolean,
    settings: PtiloSettings,
    spotlightContext: DetailSpotlightContext,
    twoColumnBento: Boolean,
    onOpenArtist: () -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onSelectRelated: (IllustSummaryDto) -> Unit,
    onRetryRelated: () -> Unit,
    onTagClick: (String) -> Unit,
    onBookmark: () -> Unit,
    onDownload: () -> Unit,
    onOpenComments: (Long?) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onMessage: (String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val motion = motionScheme
    val externalOpener = rememberPtiloExternalOpener()
    val authorInteraction = remember { MutableInteractionSource() }
    val authorHovered by authorInteraction.collectIsHoveredAsState()
    val authorAvatarShape = rememberInteractiveRoleMorphShape(
        role = ExpressiveShapeRole.AVATAR,
        interactionSource = authorInteraction,
        groupKey = "detail_author_avatar",
        index = 0
    )
    val authorArrowShift by animateDpAsState(
        targetValue = if (authorHovered) 3.dp else 0.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "detail_author_arrow"
    )

    @Composable
    fun HeroCard(cardModifier: Modifier = Modifier) {
        Surface(
            shape = shapes.extraLarge,
            color = colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
            modifier = cardModifier
        ) {
            PtiloSelectionContainer {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = targetIllust.title.ifBlank { "无题" },
                        style = typography.titleLargeEmphasized,
                        color = colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Surface(
                        onClick = onOpenArtist,
                        interactionSource = authorInteraction,
                        shape = shapes.large,
                        color = if (authorHovered) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val isArtistWorkspace = spotlightContext == DetailSpotlightContext.ARTIST_WORKSPACE
                        val showAuthorAvatar = !isArtistWorkspace && settings.cardShowAuthorAvatar
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(if (showAuthorAvatar) 10.dp else 6.dp),
                            modifier = Modifier.fillMaxWidth().padding(
                                horizontal = 10.dp,
                                vertical = if (showAuthorAvatar) 7.dp else 5.dp
                            )
                        ) {
                            if (showAuthorAvatar) {
                                PtiloDisableSelection {
                                    PtiloAuthorAvatar(
                                        avatarUrl = targetIllust.authorAvatarUrl,
                                        authorName = targetIllust.authorName,
                                        settings = settings,
                                        size = 32.dp,
                                        shape = authorAvatarShape
                                    )
                                }
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = targetIllust.authorName.ifBlank { "画师 #${targetIllust.authorId}" },
                                    style = typography.titleSmallEmphasized,
                                    color = colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = if (isArtistWorkspace) "当前画师全部作品" else "查看画师全部作品与简介",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
                            PtiloDisableSelection {
                                Icon(
                                    painterResource(Res.drawable.keyboard_arrow_right),
                                    contentDescription = null,
                                    tint = if (authorHovered) colorScheme.primary else colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp).offset(x = authorArrowShift)
                                )
                            }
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
                                PtiloDisableSelection {
                                    Icon(
                                        painterResource(Res.drawable.keyboard_arrow_right),
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DetailMetricPill(
                            text = "收藏 ${targetIllust.totalBookmarks}",
                            containerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
                            contentColor = colorScheme.onPrimaryContainer
                        )
                        DetailMetricPill(
                            text = "${targetIllust.pageCount}P",
                            containerColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer
                        )
                        if (targetIllust.width > 0 && targetIllust.height > 0) {
                            DetailMetricPill(
                                text = "${targetIllust.width}×${targetIllust.height}",
                                containerColor = colorScheme.surfaceContainerHigh,
                                contentColor = colorScheme.onSurfaceVariant
                            )
                        }
                        DetailMetricPill(
                            text = "#${targetIllust.id}",
                            containerColor = colorScheme.surfaceContainerHigh,
                            contentColor = colorScheme.onSurfaceVariant
                        )
                        if (targetIllust.isAi) {
                            DetailMetricPill(
                                text = "AI",
                                containerColor = colorScheme.tertiaryContainer,
                                contentColor = colorScheme.onTertiaryContainer
                            )
                        }
                        if (targetIllust.isR18) {
                            DetailMetricPill(
                                text = "R-18",
                                containerColor = colorScheme.errorContainer,
                                contentColor = colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            }
        }
    }

    @Composable
    fun ActionRow(rowModifier: Modifier = Modifier) {
        PtiloDisableSelection {
            Row(
                modifier = rowModifier,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = onDownload,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.weight(1f).height(44.dp)
                ) {
                    Icon(painterResource(Res.drawable.download), contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "下载原图 (${targetIllust.pageCount}P)",
                        style = typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PtiloBookmarkArtistAnchor(
                    illust = targetIllust,
                    settings = settings,
                    bookmarked = bookmarked,
                    sourceKey = "detail_main:${targetIllust.id}",
                    onOpenArtist = onOpenArtist,
                    placement = BookmarkArtistCuePlacement.ABOVE_CENTER
                ) { notifyBookmarkTap, heartModifier ->
                    ToggleButton(
                        checked = bookmarked,
                        onCheckedChange = {
                            notifyBookmarkTap()
                            onBookmark()
                        },
                        colors = ToggleButtonDefaults.colors(
                            containerColor = colorScheme.secondaryContainer,
                            contentColor = colorScheme.onSecondaryContainer,
                            checkedContainerColor = colorScheme.tertiaryContainer,
                            checkedContentColor = colorScheme.onTertiaryContainer
                        ),
                        shapes = ToggleButtonShapes(
                            shape = shapes.large,
                            pressedShape = shapes.small,
                            checkedShape = CircleShape
                        ),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(
                            painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                            contentDescription = null,
                            modifier = heartModifier.size(17.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(if (bookmarked) "已收藏" else "收藏", style = typography.labelLarge)
                    }
                }
                TooltipBox(
                    positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
                    tooltip = { PlainTooltip { Text(if (isWatchLater) "移出稍后再看" else "加入稍后再看") } },
                    state = rememberTooltipState()
                ) {
                    FilledTonalIconToggleButton(
                        checked = isWatchLater,
                        onCheckedChange = { PtiloWatchLaterStore.toggle(targetIllust) },
                        shapes = IconButtonDefaults.toggleableShapes(),
                        colors = IconButtonDefaults.filledTonalIconToggleButtonColors(
                            containerColor = colorScheme.surfaceContainerHigh,
                            contentColor = colorScheme.onSurfaceVariant,
                            checkedContainerColor = colorScheme.primaryContainer,
                            checkedContentColor = colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Icon(
                            painterResource(if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border),
                            contentDescription = "稍后再看",
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
                PtiloTranslateActionSlot()
                DetailExternalOpenMenuButton(
                    contentLabel = "图片",
                    pixivUrl = "https://www.pixiv.net/artworks/${targetIllust.id}",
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
                    onOpenFileWithProgram = { programPath ->
                        val url = pageUrls.getOrElse(activePageIndex) { targetIllust.previewUrl }
                            .ifBlank { targetIllust.previewUrl }
                        val bytes = fetchPtiloImageBytes(url, settings)
                            ?: return@DetailExternalOpenMenuButton Result.failure(IllegalStateException("未能获取图片数据"))
                        val (ext, mime) = detectImageExtensionAndMime(bytes, url)
                        val pageSuffix = if (pageUrls.size > 1) "_p${activePageIndex + 1}" else ""
                        val safeTitle = sanitizeExternalFileName(
                            "${rawIllust.id}_${rawIllust.title}$pageSuffix",
                            "illust_${targetIllust.id}"
                        )
                        externalOpener.openFile("$safeTitle.$ext", bytes, mime, programPath)
                    },
                    onMessage = onMessage
                )
            }
        }
    }

    @Composable
    fun TagsAndRelatedSection(sectionModifier: Modifier = Modifier) {
        Column(modifier = sectionModifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PtiloSelectionContainer {
                InspectorTagsModule(targetIllust, displayTags, onTagClick)
            }
            PtiloDisableSelection {
                InspectorRelatedPreview(
                    relatedItems, relatedStatus, settings, 112.dp, onSelectRelated, onRetryRelated
                )
            }
        }
    }

    @Composable
    fun CommentsSection(sectionModifier: Modifier = Modifier) {
        Box(sectionModifier) {
            PtiloSelectionContainer {
                InspectorCommentStrip(displayComments, commentsStatus, settings, onOpenComments)
            }
        }
    }

    if (twoColumnBento) {
        Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.Top
            ) {
                HeroCard(Modifier.weight(1.25f))
                Surface(
                    shape = shapes.extraLarge,
                    color = colorScheme.surfaceContainer,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("快捷操作", style = typography.labelLarge, color = colorScheme.onSurfaceVariant)
                        ActionRow(Modifier.fillMaxWidth())
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                TagsAndRelatedSection(Modifier.weight(1.1f))
                CommentsSection(Modifier.weight(1f))
            }
        }
    } else {
        Column(
            modifier = modifier,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            HeroCard(Modifier.fillMaxWidth())
            ActionRow(Modifier.fillMaxWidth())
            TagsAndRelatedSection(Modifier.fillMaxWidth())
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.28f))
            CommentsSection(Modifier.fillMaxWidth())
        }
    }
}
