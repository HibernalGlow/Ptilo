package org.nsh07.pomodoro.ui

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.nsh07.pomodoro.ui.danmaku.LocalPtiloDanmakuController
import org.nsh07.pomodoro.ui.danmaku.PtiloDanmakuOverlay
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.bookmark_border
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border
import tomato.shared.generated.resources.keyboard_arrow_right

/**
 * 模块 1：媒体展示模块（统一多图媒体轮播，单图直接 Fit 显示并支持点击放大）
 */
@Composable
internal fun InspectorMediaShowcaseModule(
    illust: IllustSummaryDto,
    urls: List<String>,
    activePageIndex: Int,
    settings: PtiloSettings,
    onSelectPage: (Int) -> Unit,
    onOpenViewer: (List<String>, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val isMultiPage = illust.pageCount > 1 || urls.size > 1
    val totalCount = maxOf(illust.pageCount, urls.size, 1)
    val effectiveUrls = remember(illust.id, urls, totalCount) {
        if (urls.size >= totalCount) {
            urls
        } else {
            List(totalCount) { index ->
                urls.getOrNull(index)?.takeIf(String::isNotBlank)
                    ?: if (index == 0) illust.previewUrl else illust.pageUrls.getOrNull(index)?.takeIf(String::isNotBlank) ?: illust.previewUrl
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shapes.largeIncreased)
    ) {
        if (!isMultiPage) {
            Surface(
                shape = shapes.largeIncreased,
                color = colorScheme.surfaceContainerLowest,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { onOpenViewer(effectiveUrls, 0) }
            ) {
                val index = 0
                val imageModifier = Modifier.fillMaxSize()
                PtiloAsyncImage(
                    url = effectiveUrls[index],
                    settings = settings,
                    contentDescription = illust.title,
                    contentScale = ContentScale.Fit,
                    placeholderUrl = if (index == 0) illust.previewUrl else null,
                    backgroundColor = androidx.compose.ui.graphics.Color.Transparent,
                    modifier = imageModifier
                )
            }
        } else {
            // 多图恢复 Material 3 Expressive 居中轮播：主图居中大画幅，相邻图片露窄胶囊边
            ExpressiveMediaCarousel(
                urls = effectiveUrls,
                onOpen = { index -> onOpenViewer(effectiveUrls, index) },
                onCurrentPageChange = onSelectPage,
                initialPage = activePageIndex,
                mode = settings.ptiloExtensions.imageReaderMode.toReaderMode(),
                bindingPreset = settings.ptiloExtensions.readerBindingPreset,
                readingDirection = settings.ptiloExtensions.readerReadingDirection,
                bindingsJson = settings.ptiloExtensions.readerBindingsJson,
                radialJson = settings.ptiloExtensions.readerRadialConfigJson,
                modifier = Modifier.fillMaxSize(),
                itemShape = shapes.largeIncreased,
                itemSpacing = 8.dp,
                itemBackground = colorScheme.surfaceContainerLowest.copy(alpha = 0.55f)
            ) { index, imageModifier ->
                PtiloAsyncImage(
                    url = effectiveUrls[index].ifBlank { if (index == 0) illust.previewUrl else "" },
                    settings = settings,
                    contentDescription = "${illust.title} (${index + 1}/${effectiveUrls.size})",
                    contentScale = ContentScale.Fit,
                    placeholderUrl = if (index == 0 || effectiveUrls[index].isBlank()) illust.previewUrl else null,
                    backgroundColor = colorScheme.surfaceContainerLowest.copy(alpha = 0.20f),
                    modifier = imageModifier
                )
            }
        }
        LocalPtiloDanmakuController.current?.let { danmaku ->
            PtiloDanmakuOverlay(controller = danmaku, settings = settings, isViewerScene = false)
        }
        LocalDetailSpotlightToolbarOverlay.current?.invoke(this)
    }
}

/**
 * 模块 2：元信息与快捷操作模块（支持竖排右侧栏态 & 全宽紧凑融合条态）
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun InspectorMetaActionModule(
    illust: IllustSummaryDto,
    resolvedSeries: Pair<Long, String>?,
    bookmarked: Boolean,
    isWatchLater: Boolean,
    settings: PtiloSettings,
    pageUrls: List<String>,
    activePageIndex: Int,
    compactHorizontalBar: Boolean,
    onOpenArtist: () -> Unit,
    onOpenSeries: (Long, String) -> Unit,
    onDownload: () -> Unit,
    onBookmark: () -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onMessage: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = motionScheme
    val authorInteraction = remember { MutableInteractionSource() }
    val authorHovered by authorInteraction.collectIsHoveredAsState()
    val authorAvatarShape = rememberInteractiveRoleMorphShape(
        role = ExpressiveShapeRole.AVATAR,
        interactionSource = authorInteraction,
        groupKey = "detail_author_avatar_mod",
        index = 0
    )
    val authorArrowShift by animateDpAsState(
        targetValue = if (authorHovered) 3.dp else 0.dp,
        animationSpec = motion.fastSpatialSpec(),
        label = "detail_author_arrow_mod"
    )


    if (compactHorizontalBar) {
        Surface(
            shape = shapes.extraLarge,
            color = colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
            modifier = modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                PtiloSelectionContainer {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            onClick = onOpenArtist,
                            interactionSource = authorInteraction,
                            shape = shapes.medium,
                            color = if (authorHovered) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainerHigh
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(
                                    horizontal = if (settings.cardShowAuthorAvatar) 7.dp else 9.dp,
                                    vertical = 4.dp
                                )
                            ) {
                                if (settings.cardShowAuthorAvatar) {
                                    PtiloDisableSelection {
                                        PtiloAuthorAvatar(
                                            avatarUrl = illust.authorAvatarUrl,
                                            authorName = illust.authorName,
                                            settings = settings,
                                            size = 24.dp,
                                            shape = authorAvatarShape
                                        )
                                    }
                                }
                                Text(
                                    text = illust.authorName.ifBlank { "#${illust.authorId}" },
                                    style = typography.labelMedium,
                                    color = colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Text(
                            text = illust.title.ifBlank { "无题" },
                            style = typography.titleSmallEmphasized,
                            color = colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        DetailMetricPill(
                            text = "收藏 ${illust.totalBookmarks}",
                            containerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
                            contentColor = colorScheme.onPrimaryContainer
                        )
                    }
                }

                PtiloDisableSelection {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onDownload,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.weight(1f).height(36.dp)
                        ) {
                            Icon(painterResource(Res.drawable.download), contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "下载原图 (${illust.pageCount}P)",
                                style = typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        PtiloBookmarkArtistAnchor(
                            illust = illust,
                            settings = settings,
                            bookmarked = bookmarked,
                            sourceKey = "detail_compact_mod:${illust.id}",
                            onOpenArtist = onOpenArtist,
                            placement = BookmarkArtistCuePlacement.ABOVE_CENTER
                        ) { notifyBookmarkTap, heartModifier ->
                            Button(
                                onClick = {
                                    notifyBookmarkTap()
                                    onBookmark()
                                },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (bookmarked) colorScheme.tertiaryContainer else colorScheme.secondaryContainer,
                                    contentColor = if (bookmarked) colorScheme.onTertiaryContainer else colorScheme.onSecondaryContainer
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Icon(
                                    painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                                    contentDescription = null,
                                    modifier = heartModifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(if (bookmarked) "已收藏" else "收藏", style = typography.labelMedium)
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
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                painterResource(if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border),
                                contentDescription = "稍后再看",
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        PtiloTranslateActionSlot()
                        InspectorExternalOpenButton(illust, pageUrls, activePageIndex, settings, onUpdateSettings, onMessage)
                    }
                }
            }
        }
    } else {
        Surface(
            shape = shapes.extraLarge,
            color = colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.22f)),
            modifier = modifier
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(10.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                PtiloSelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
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
                            shape = shapes.medium,
                            color = if (authorHovered) colorScheme.surfaceContainerHighest else colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.fillMaxWidth().padding(
                                    horizontal = 8.dp,
                                    vertical = if (settings.cardShowAuthorAvatar) 5.dp else 4.dp
                                )
                            ) {
                                if (settings.cardShowAuthorAvatar) {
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
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                PtiloDisableSelection {
                                    Icon(
                                        painterResource(Res.drawable.keyboard_arrow_right),
                                        contentDescription = null,
                                        tint = if (authorHovered) colorScheme.primary else colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp).offset(x = authorArrowShift)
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
                                Text(
                                    text = "系列 · 《$stitle》",
                                    style = typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            DetailMetricPill(
                                text = "收藏 ${illust.totalBookmarks}",
                                containerColor = colorScheme.primaryContainer.copy(alpha = 0.72f),
                                contentColor = colorScheme.onPrimaryContainer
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
                        }
                    }
                }

                PtiloDisableSelection {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = onDownload,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.fillMaxWidth().height(36.dp)
                        ) {
                            Icon(painterResource(Res.drawable.download), contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "下载原图 (${illust.pageCount}P)",
                                style = typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PtiloBookmarkArtistAnchor(
                                illust = illust,
                                settings = settings,
                                bookmarked = bookmarked,
                                sourceKey = "detail_side:${illust.id}",
                                onOpenArtist = onOpenArtist,
                                placement = BookmarkArtistCuePlacement.ABOVE_CENTER,
                                modifier = Modifier.weight(1f)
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
                                        shape = shapes.medium,
                                        pressedShape = shapes.small,
                                        checkedShape = CircleShape
                                    ),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.fillMaxWidth().height(34.dp)
                                ) {
                                    Icon(
                                        painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border),
                                        contentDescription = null,
                                        modifier = heartModifier.size(14.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (bookmarked) "已收藏" else "收藏", style = typography.labelSmall)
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
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    painterResource(if (isWatchLater) Res.drawable.bookmark else Res.drawable.bookmark_border),
                                    contentDescription = "稍后再看",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            PtiloTranslateActionSlot()
                            InspectorExternalOpenButton(illust, pageUrls, activePageIndex, settings, onUpdateSettings, onMessage)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun InspectorExternalOpenButton(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    activePageIndex: Int,
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onMessage: (String?) -> Unit,
    additionalActions: (@Composable (dismiss: () -> Unit) -> Unit)? = null
) {
    PtiloDisableSelection {
        val externalOpener = rememberPtiloExternalOpener()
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
            onOpenFileWithProgram = { programPath ->
                val url = pageUrls.getOrElse(activePageIndex) { illust.previewUrl }
                    .ifBlank { illust.previewUrl }
                val bytes = fetchPtiloImageBytes(url, settings)
                    ?: return@DetailExternalOpenMenuButton Result.failure(IllegalStateException("未能获取图片数据"))
                val (ext, mime) = detectImageExtensionAndMime(bytes, url)
                val pageSuffix = if (pageUrls.size > 1) "_p${activePageIndex + 1}" else ""
                val safeTitle = sanitizeExternalFileName(
                    "${illust.id}_${illust.title}$pageSuffix",
                    "illust_${illust.id}"
                )
                externalOpener.openFile("$safeTitle.$ext", bytes, mime, programPath)
            },
            onMessage = onMessage,
            additionalActions = additionalActions
        )
    }
}
