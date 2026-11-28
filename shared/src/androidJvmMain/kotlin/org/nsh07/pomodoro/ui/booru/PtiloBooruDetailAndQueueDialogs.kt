package org.nsh07.pomodoro.ui.booru

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.ptilo.core.contracts.MediaVariantRole
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.DownloadTaskState
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.source.ArtworkTranslationNote
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.core.domain.source.BooruTagTranslator
import org.ptilo.core.domain.source.MultiSourceKeepRepository
import org.ptilo.core.domain.source.extractPixivIllustId
import org.ptilo.infrastructure.booru.BooruDownloadManager
import org.ptilo.infrastructure.booru.BooruDownloadTask
import org.ptilo.infrastructure.booru.BooruSourceRegistry

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BooruArtworkDetailDialog(
    artwork: UnifiedArtwork,
    site: BooruSiteConfig,
    settings: PtiloSettings,
    registry: BooruSourceRegistry,
    downloadManager: BooruDownloadManager,
    keepRepo: MultiSourceKeepRepository?,
    onDismiss: () -> Unit,
    onSelectRelated: (UnifiedArtwork) -> Unit,
    onTagClick: (String) -> Unit,
    onOpenPixivIllust: ((Long) -> Unit)?
) {
    val pixivOriginId = remember(artwork.sourceUrl) { artwork.extractPixivIllustId() }
    val customDict = settings.ptiloExtensions.booru.customTagTranslations
    var kept by remember(artwork.key) { mutableStateOf(keepRepo?.isKept(artwork.key) ?: false) }
    var downloadFeedback by remember(artwork.key) { mutableStateOf<String?>(null) }
    var relatedPosts by remember(artwork.key) { mutableStateOf<List<UnifiedArtwork>>(emptyList()) }
    var notes by remember(artwork.key) { mutableStateOf<List<ArtworkTranslationNote>>(emptyList()) }
    var showNotesOverlay by remember(artwork.key) { mutableStateOf(true) }
    var activeNote by remember(artwork.key) { mutableStateOf<ArtworkTranslationNote?>(null) }
    var showFullscreen by remember(artwork.key) { mutableStateOf(false) }

    LaunchedEffect(artwork.key) {
        relatedPosts = registry.getRelatedSafely(site, artwork.key.nativeId)
        if (registry.supportsNotes(site)) {
            notes = registry.getTranslationNotesSafely(site, artwork.key.nativeId)
        }
    }

    val originalVariant = artwork.variantFor(MediaVariantRole.ORIGINAL)
    val sizeLabel = formatBytes(originalVariant?.fileSizeBytes ?: 0L)
    val isVideo = originalVariant?.mimeType?.startsWith("video/") == true ||
        artwork.originalUrl().substringBefore('?').endsWith(".webm", ignoreCase = true) ||
        artwork.originalUrl().substringBefore('?').endsWith(".mp4", ignoreCase = true)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = artwork.displayTitle(),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            ) {
                if (isVideo) {
                    val videoHeaders = remember(site) {
                        buildMap {
                            put("User-Agent", site.effectiveUserAgent())
                            put("Referer", "${site.normalizedBaseUrl()}/")
                            if (site.cookieHeader.isNotBlank()) {
                                put("Cookie", site.cookieHeader.trim())
                            }
                        }
                    }
                    PtiloExpressiveVideoPlayer(
                        mediaUrl = artwork.originalUrl().ifBlank { artwork.sampleUrl() },
                        posterUrl = artwork.previewUrl(),
                        title = artwork.displayTitle(),
                        settings = settings,
                        headers = videoHeaders,
                        onDownloadVideo = {
                            val added = downloadManager.enqueue(artwork, site)
                            downloadFeedback = if (added) "视频已加入持久化下载队列" else "该视频已在下载队列中"
                        },
                        modifier = Modifier.fillMaxWidth().height(260.dp)
                    )
                } else {
                    BoxWithConstraints(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 180.dp, max = 320.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(colorScheme.surfaceContainerHighest)
                            .clickable { showFullscreen = true }
                    ) {
                        PtiloAsyncImage(
                            url = artwork.sampleUrl(),
                            settings = settings,
                            contentDescription = artwork.displayTitle(),
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Danbooru Notes 精确映射 ContentScale.Fit 实际图像区域的翻译便签叠层
                        if (showNotesOverlay && notes.isNotEmpty() && artwork.width > 0 && artwork.height > 0) {
                            BooruNotesOverlayLayer(
                                notes = notes,
                                imageWidth = artwork.width,
                                imageHeight = artwork.height,
                                containerWidth = maxWidth,
                                containerHeight = maxHeight,
                                activeNoteId = activeNote?.id,
                                onSelectNote = { clicked ->
                                    activeNote = if (activeNote?.id == clicked.id) null else clicked
                                }
                            )
                        }
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.surface.copy(alpha = 0.82f),
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                        ) {
                            Text(
                                text = "点击全屏缩放（支持下拉关闭）",
                                style = typography.labelSmall,
                                color = colorScheme.onSurface,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                if (notes.isNotEmpty()) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = showNotesOverlay,
                            onClick = { showNotesOverlay = !showNotesOverlay },
                            label = { Text("翻译便签 (${notes.size})") }
                        )
                        if (activeNote == null && showNotesOverlay) {
                            Text("点击图上「译」框查看译文", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                        }
                    }
                    activeNote?.let { note ->
                        val noteIdx = notes.indexOfFirst { it.id == note.id }.coerceAtLeast(0)
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colorScheme.tertiaryContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "翻译便签 #${noteIdx + 1}/${notes.size}",
                                        style = typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colorScheme.onTertiaryContainer
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (notes.size > 1) {
                                            TextButton(
                                                onClick = { activeNote = notes[(noteIdx + 1) % notes.size] }
                                            ) { Text("下一条") }
                                        }
                                        TextButton(onClick = { activeNote = null }) { Text("收起") }
                                    }
                                }
                                Text(
                                    text = cleanNoteHtml(note.body),
                                    style = typography.bodySmall,
                                    color = colorScheme.onTertiaryContainer
                                )
                            }
                        }
                    }
                }

                Text(
                    text = buildString {
                        append(artwork.key.toCanonicalString())
                        append(" · ${artwork.rating.displayName}")
                        append(" · ★ ${artwork.score}")
                        if (artwork.width > 0 && artwork.height > 0) append(" · ${artwork.width}×${artwork.height}")
                        if (sizeLabel.isNotEmpty()) append(" · $sizeLabel")
                    },
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )

                val authorNames = artwork.authors.map { it.name }.filter { it.isNotBlank() }
                if (authorNames.isNotEmpty()) {
                    Text(
                        text = "画师：${authorNames.joinToString(", ")}",
                        style = typography.bodySmall,
                        fontWeight = FontWeight.Medium
                    )
                }

                downloadFeedback?.let { msg ->
                    Text(text = msg, style = typography.labelMedium, color = colorScheme.primary)
                }

                if (pixivOriginId != null && onOpenPixivIllust != null) {
                    Button(
                        onClick = {
                            onDismiss()
                            onOpenPixivIllust(pixivOriginId)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("在 Ptilo 打开 Pixiv 原作 (#$pixivOriginId)")
                    }
                }

                if (relatedPosts.isNotEmpty()) {
                    Text("关联作品（${relatedPosts.size}）", style = typography.labelLarge, fontWeight = FontWeight.Bold)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(relatedPosts, key = { it.key.toCanonicalString() }) { rel ->
                            Box(
                                modifier = Modifier
                                    .size(72.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colorScheme.surfaceContainerHighest)
                                    .clickable { onSelectRelated(rel) }
                            ) {
                                PtiloAsyncImage(
                                    url = rel.previewUrl(),
                                    settings = settings,
                                    contentDescription = rel.displayTitle(),
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                        }
                    }
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    artwork.tags.take(40).forEach { tag ->
                        AssistChip(
                            onClick = { onTagClick(tag.name) },
                            label = {
                                Text(
                                    text = BooruTagTranslator.formatLabel(tag.name, tag.translatedName, customDict),
                                    maxLines = 1
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = booruTagContainerColor(tag.category),
                                labelColor = booruTagContentColor(tag.category)
                            )
                        )
                    }
                }
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilledTonalButton(
                    onClick = {
                        val added = downloadManager.enqueue(artwork, site)
                        downloadFeedback = if (added) "已加入持久化队列并开始下载" else "该作品已在下载队列中（已防重）"
                    }
                ) {
                    Text("下载原图")
                }
                if (keepRepo != null) {
                    FilledTonalButton(
                        onClick = {
                            kept = keepRepo.toggleKeep(
                                key = artwork.key,
                                title = artwork.displayTitle(),
                                previewUrl = artwork.previewUrl()
                            )
                        }
                    ) {
                        Text(if (kept) "已留存" else "留存")
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )

    if (showFullscreen) {
        BooruFullscreenMediaDialog(
            url = artwork.originalUrl().ifBlank { artwork.sampleUrl() },
            title = artwork.displayTitle(),
            settings = settings,
            imageWidth = artwork.width,
            imageHeight = artwork.height,
            notes = notes,
            onDismiss = { showFullscreen = false }
        )
    }
}

@Composable
internal fun BooruNotesOverlayLayer(
    notes: List<ArtworkTranslationNote>,
    imageWidth: Int,
    imageHeight: Int,
    containerWidth: Dp,
    containerHeight: Dp,
    activeNoteId: String?,
    onSelectNote: (ArtworkTranslationNote) -> Unit
) {
    if (imageWidth <= 0 || imageHeight <= 0 || containerWidth <= 0.dp || containerHeight <= 0.dp) return
    val imgAspect = imageWidth.toFloat() / imageHeight.toFloat()
    val boxAspect = containerWidth.value / containerHeight.value
    val renderedW: Dp
    val renderedH: Dp
    val offsetX: Dp
    val offsetY: Dp
    if (imgAspect > boxAspect) {
        renderedW = containerWidth
        renderedH = containerWidth / imgAspect
        offsetX = 0.dp
        offsetY = (containerHeight - renderedH) / 2f
    } else {
        renderedH = containerHeight
        renderedW = containerHeight * imgAspect
        offsetX = (containerWidth - renderedW) / 2f
        offsetY = 0.dp
    }
    notes.forEachIndexed { idx, note ->
        val xFrac = (note.x.toFloat() / imageWidth.toFloat()).coerceIn(0f, 0.94f)
        val yFrac = (note.y.toFloat() / imageHeight.toFloat()).coerceIn(0f, 0.94f)
        val wFrac = (note.width.toFloat() / imageWidth.toFloat()).coerceIn(0.06f, 0.6f)
        val hFrac = (note.height.toFloat() / imageHeight.toFloat()).coerceIn(0.06f, 0.5f)
        val isSelected = note.id == activeNoteId
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = if (isSelected) colorScheme.tertiary.copy(alpha = 0.72f) else colorScheme.tertiaryContainer.copy(alpha = 0.52f),
            border = BorderStroke(if (isSelected) 2.dp else 1.dp, colorScheme.tertiary),
            modifier = Modifier
                .offset(x = offsetX + renderedW * xFrac, y = offsetY + renderedH * yFrac)
                .width((renderedW * wFrac).coerceAtLeast(26.dp))
                .height((renderedH * hFrac).coerceAtLeast(22.dp))
                .clickable { onSelectNote(note) }
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "${idx + 1}",
                    style = typography.labelSmall,
                    color = if (isSelected) colorScheme.onTertiary else colorScheme.onTertiaryContainer,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

private fun cleanNoteHtml(raw: String): String = raw
    .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
    .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n")
    .replace(Regex("<[^>]+>"), "")
    .replace("&quot;", "\"")
    .replace("&amp;", "&")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&#39;", "'")
    .trim()

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun BooruFullscreenMediaDialog(
    url: String,
    title: String,
    settings: PtiloSettings,
    imageWidth: Int = 0,
    imageHeight: Int = 0,
    notes: List<ArtworkTranslationNote> = emptyList(),
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val spatialSpec = motionScheme.defaultSpatialSpec<Float>()
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val dismissDragY = remember { Animatable(0f) }
    var showNotes by remember { mutableStateOf(true) }
    var selectedNote by remember { mutableStateOf<ArtworkTranslationNote?>(null) }

    val dragYValue = dismissDragY.value
    val dismissFraction = (kotlin.math.abs(dragYValue) / 360f).coerceIn(0f, 0.85f)
    val bgAlpha = (0.94f * (1f - dismissFraction * 0.7f)).coerceIn(0.25f, 0.94f)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = bgAlpha))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = {
                            scale = if (scale > 1.2f) 1f else 2.4f
                            offset = Offset.Zero
                            scope.launch { dismissDragY.animateTo(0f, spatialSpec) }
                        }
                    )
                }
                .pointerInput(scale) {
                    if (scale <= 1.02f) {
                        detectVerticalDragGestures(
                            onDragEnd = {
                                if (kotlin.math.abs(dismissDragY.value) > 140f) {
                                    onDismiss()
                                } else {
                                    scope.launch { dismissDragY.animateTo(0f, spatialSpec) }
                                }
                            },
                            onDragCancel = {
                                scope.launch { dismissDragY.animateTo(0f, spatialSpec) }
                            },
                            onVerticalDrag = { _, dragAmount ->
                                scope.launch { dismissDragY.snapTo(dismissDragY.value + dragAmount) }
                            }
                        )
                    }
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 5f)
                        scale = nextScale
                        if (nextScale <= 1.01f) {
                            offset = Offset.Zero
                        } else {
                            scope.launch { dismissDragY.snapTo(0f) }
                            offset += pan
                        }
                    }
                }
        ) {
            val fullW = maxWidth
            val fullH = maxHeight
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .offset { IntOffset(0, dragYValue.roundToInt()) }
                    .graphicsLayer(
                        scaleX = scale * (1f - dismissFraction * 0.25f),
                        scaleY = scale * (1f - dismissFraction * 0.25f),
                        translationX = offset.x,
                        translationY = offset.y
                    )
            ) {
                PtiloAsyncImage(
                    url = url,
                    settings = settings,
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
                if (showNotes && notes.isNotEmpty() && imageWidth > 0 && imageHeight > 0) {
                    BooruNotesOverlayLayer(
                        notes = notes,
                        imageWidth = imageWidth,
                        imageHeight = imageHeight,
                        containerWidth = fullW,
                        containerHeight = fullH,
                        activeNoteId = selectedNote?.id,
                        onSelectNote = { clicked ->
                            selectedNote = if (selectedNote?.id == clicked.id) null else clicked
                        }
                    )
                }
            }
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.68f),
                modifier = Modifier.align(Alignment.TopEnd).padding(16.dp)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                ) {
                    if (notes.isNotEmpty()) {
                        TextButton(onClick = { showNotes = !showNotes }) {
                            Text(if (showNotes) "隐藏译签" else "显示译签(${notes.size})", color = Color.White)
                        }
                    }
                    Text(
                        text = if (scale <= 1.02f) "下拉关闭" else "${(scale * 100).toInt()}%",
                        style = typography.labelMedium,
                        color = Color.White
                    )
                    TextButton(onClick = onDismiss) {
                        Text("关闭", color = Color.White)
                    }
                }
            }
            selectedNote?.let { note ->
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = colorScheme.tertiaryContainer.copy(alpha = 0.95f),
                    tonalElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 20.dp, vertical = 24.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = cleanNoteHtml(note.body),
                            style = typography.bodyMedium,
                            color = colorScheme.onTertiaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { selectedNote = null }) {
                            Text("关闭")
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BooruDownloadQueueDialog(
    downloadManager: BooruDownloadManager,
    onDismiss: () -> Unit
) {
    val tasks by downloadManager.tasks.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Booru 下载队列（${tasks.size} · 支持断点续传）") },
        text = {
            if (tasks.isEmpty()) {
                Text("当前没有下载任务。可在瀑布流批量选择或详情页一键下载原图。", color = colorScheme.onSurfaceVariant)
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp)
                ) {
                    items(tasks, key = { it.key.toCanonicalString() }) { task ->
                        BooruDownloadTaskRow(
                            task = task,
                            onPause = { downloadManager.pause(task.key) },
                            onResume = { downloadManager.resume(task.key) },
                            onRetry = { downloadManager.retry(task.key) },
                            onCancel = { downloadManager.cancel(task.key) }
                        )
                    }
                }
            }
        },
        dismissButton = {
            if (tasks.any { it.state == DownloadTaskState.COMPLETED }) {
                TextButton(onClick = { downloadManager.clearCompleted() }) {
                    Text("清理已完成")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

@Composable
private fun BooruDownloadTaskRow(
    task: BooruDownloadTask,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "[${task.sourceDisplayName}] ${task.title}",
                    style = typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = when (task.state) {
                        DownloadTaskState.QUEUED -> "排队中"
                        DownloadTaskState.RUNNING -> "下载中"
                        DownloadTaskState.PAUSED -> "已暂停"
                        DownloadTaskState.COMPLETED -> "已完成"
                        DownloadTaskState.FAILED -> "失败"
                        DownloadTaskState.CANCELLED -> "已取消"
                    },
                    style = typography.labelSmall,
                    color = if (task.state == DownloadTaskState.FAILED) colorScheme.error else colorScheme.primary
                )
            }
            if (task.state == DownloadTaskState.RUNNING) {
                if (task.totalBytes > 0L) {
                    LinearProgressIndicator(progress = { task.progressFraction }, modifier = Modifier.fillMaxWidth())
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            task.errorMessage?.let {
                Text(it, style = typography.bodySmall, color = colorScheme.error, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (task.state == DownloadTaskState.COMPLETED) {
                Text(task.destFilePath, style = typography.labelSmall, color = colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (task.state == DownloadTaskState.RUNNING || task.state == DownloadTaskState.QUEUED) {
                    TextButton(onClick = onPause) { Text("暂停") }
                    TextButton(onClick = onCancel) { Text("取消") }
                }
                if (task.state == DownloadTaskState.PAUSED) {
                    TextButton(onClick = onResume) { Text("断点续传") }
                    TextButton(onClick = onCancel) { Text("取消") }
                }
                if (task.state == DownloadTaskState.FAILED || task.state == DownloadTaskState.CANCELLED) {
                    TextButton(onClick = onRetry) { Text("重试") }
                }
            }
        }
    }
}

@Composable
internal fun booruTagContainerColor(category: TagCategory): Color = when (category) {
    TagCategory.ARTIST -> colorScheme.errorContainer
    TagCategory.COPYRIGHT -> colorScheme.tertiaryContainer
    TagCategory.CHARACTER -> colorScheme.secondaryContainer
    TagCategory.SPECIES -> colorScheme.primaryContainer
    TagCategory.META -> colorScheme.surfaceContainerHighest
    TagCategory.GENERAL -> colorScheme.surfaceContainerHigh
}

@Composable
internal fun booruTagContentColor(category: TagCategory): Color = when (category) {
    TagCategory.ARTIST -> colorScheme.onErrorContainer
    TagCategory.COPYRIGHT -> colorScheme.onTertiaryContainer
    TagCategory.CHARACTER -> colorScheme.onSecondaryContainer
    TagCategory.SPECIES -> colorScheme.onPrimaryContainer
    TagCategory.META -> colorScheme.onSurfaceVariant
    TagCategory.GENERAL -> colorScheme.onSurface
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return ""
    val kb = bytes / 1024.0
    return if (kb >= 1024.0) String.format("%.1f MB", kb / 1024.0) else String.format("%.0f KB", kb)
}
