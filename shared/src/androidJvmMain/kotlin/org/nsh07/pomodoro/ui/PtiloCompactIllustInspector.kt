package org.nsh07.pomodoro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilledTonalIconToggleButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.favorite_border

internal enum class CompactInspectorPlacement { Stacked, Beside }

internal fun compactInspectorPlacement(
    widthDp: Float,
    heightDp: Float,
    isPhone: Boolean
): CompactInspectorPlacement? = when {
    widthDp >= 490f && heightDp < 360f -> CompactInspectorPlacement.Beside
    isPhone || widthDp < 440f || heightDp < 620f -> CompactInspectorPlacement.Stacked
    else -> null
}

/** Fit the media around measured information, rather than padding the artwork with unused height. */
@Composable
internal fun CompactIllustInspector(
    placement: CompactInspectorPlacement,
    naturalMediaHeight: Dp,
    media: @Composable () -> Unit,
    information: @Composable () -> Unit
) {
    val viewport = Modifier.clipToBounds()
    val spacing = Arrangement.spacedBy(6.dp)
    val frame = Modifier.fillMaxSize().clipToBounds().padding(horizontal = 10.dp, vertical = 6.dp)
    val informationScroll = rememberScrollState()
    when (placement) {
        CompactInspectorPlacement.Stacked -> Layout(
            modifier = frame,
            content = {
                Box(Modifier.fillMaxSize().then(viewport)) { media() }
                Column(Modifier.fillMaxWidth().verticalScroll(informationScroll), verticalArrangement = spacing) {
                    information()
                }
            }
        ) { children, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val gap = 6.dp.roundToPx().coerceAtMost(height)
            // Ordinary phone windows fit all the preview lines; very short or large-text windows may scroll.
            val minMedia = minOf(96.dp.roundToPx(), height / 4)
            val info = children[1].measure(Constraints.fixedWidth(width).copy(maxHeight = (height - gap - minMedia).coerceAtLeast(0)))
            val mediaHeight = minOf(naturalMediaHeight.roundToPx(), height - gap - info.height).coerceAtLeast(0)
            val artwork = children[0].measure(Constraints.fixed(width, mediaHeight))
            layout(width, height) {
                artwork.placeRelative(0, 0)
                info.placeRelative(0, mediaHeight + gap)
            }
        }
        CompactInspectorPlacement.Beside -> Row(frame, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).fillMaxHeight().then(viewport)) { media() }
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight().verticalScroll(informationScroll),
                verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
            ) { information() }
        }
    }
}

@Composable
internal fun CompactInspectorMedia(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    activePageIndex: Int,
    onSelectPage: (Int) -> Unit,
    onOpenViewer: (List<String>, Int) -> Unit,
    image: @Composable (url: String, modifier: Modifier) -> Unit
) {
    val urls = pageUrls.ifEmpty { listOf(illust.previewUrl) }
    val pager = rememberPagerState(initialPage = activePageIndex.coerceIn(urls.indices)) { urls.size }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager.settledPage, urls.size) { onSelectPage(pager.settledPage.coerceIn(urls.indices)) }

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            shape = shapes.medium,
            color = colorScheme.surfaceContainerLowest
        ) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { index ->
                Box(
                    Modifier.fillMaxSize().clipToBounds().clickable(
                        role = Role.Button,
                        onClickLabel = if (illust.isUgoira) "打开动图" else "查看大图",
                        onClick = { onOpenViewer(urls, index) }
                    )
                ) {
                    image(urls[index], Modifier.fillMaxSize())
                }
            }
        }
        if (urls.size > 1) {
            TextButton(
                onClick = {
                    if (!pager.isScrollInProgress) {
                        scope.launch { pager.scrollToPage((pager.currentPage + 1) % urls.size) }
                    }
                }
            ) { Text("${pager.currentPage + 1} / ${urls.size} · 下一页", maxLines = 1) }
        }
    }
}

@Composable
internal fun FitInspectorArtwork(url: String, illust: IllustSummaryDto, settings: PtiloSettings, modifier: Modifier) {
    PtiloAsyncImage(
        url = url,
        settings = settings,
        contentDescription = illust.title.ifBlank { "作品画面" },
        contentScale = ContentScale.Fit,
        placeholderUrl = illust.previewUrl,
        backgroundColor = Color.Transparent,
        modifier = modifier
    )
}

@Composable
internal fun CompactInspectorHeading(
    illust: IllustSummaryDto,
    bookmarked: Boolean,
    onOpenArtist: () -> Unit,
    onDownload: () -> Unit,
    onBookmark: () -> Unit,
    extraActions: @Composable () -> Unit = {}
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier.weight(1f).heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClickLabel = "查看画师", onClick = onOpenArtist)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                illust.title.ifBlank { "无题" },
                style = typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                illust.authorName.ifBlank { "画师 #${illust.authorId}" },
                style = typography.labelMedium,
                color = colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        FilledTonalIconButton(onClick = onDownload, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(Res.drawable.download), contentDescription = if (illust.isUgoira) "下载动图" else "下载原图")
        }
        FilledTonalIconToggleButton(checked = bookmarked, onCheckedChange = { onBookmark() }, modifier = Modifier.size(48.dp)) {
            Icon(painterResource(if (bookmarked) Res.drawable.favorite else Res.drawable.favorite_border), "收藏")
        }
        extraActions()
    }
}

@Composable
internal fun InspectorCompactExtraActions(
    illust: IllustSummaryDto,
    pageUrls: List<String>,
    activePageIndex: Int,
    resolvedSeries: Pair<Long, String>?,
    isWatchLater: Boolean,
    settings: PtiloSettings,
    onOpenSeries: (Long, String) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onMessage: (String?) -> Unit
) {
    InspectorExternalOpenButton(illust, pageUrls, activePageIndex, settings, onUpdateSettings, onMessage) { dismiss ->
        DropdownMenuItem(
            text = { Text(if (isWatchLater) "移出稍后再看" else "加入稍后再看") },
            onClick = { dismiss(); PtiloWatchLaterStore.toggle(illust) }
        )
        resolvedSeries?.let { (id, title) ->
            DropdownMenuItem(
                text = { Text("系列 · $title", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                onClick = { dismiss(); onOpenSeries(id, title) }
            )
        }
    }
}
