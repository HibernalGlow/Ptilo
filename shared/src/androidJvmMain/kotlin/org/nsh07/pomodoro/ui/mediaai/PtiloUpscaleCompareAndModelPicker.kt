package org.nsh07.pomodoro.ui.mediaai

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.nsh07.pomodoro.ui.PtiloAiCompareMode
import org.nsh07.pomodoro.ui.PtiloAiComparePageCanvas
import org.nsh07.pomodoro.ui.PtiloAiEnhancedPage
import org.nsh07.pomodoro.ui.PtiloFeatureIsolator
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.buildUniqueLazyKeys
import org.ptilo.mediaai.models.ComicTextDetectorModel
import org.ptilo.mediaai.models.DownloadableModel
import org.ptilo.mediaai.models.MangaOcrModel
import org.ptilo.mediaai.models.RembgModel
import org.ptilo.mediaai.models.RifeModel
import org.ptilo.mediaai.models.TranslationModel
import org.ptilo.mediaai.models.UpscaleModel
import org.ptilo.mediaai.models.download.ModelDownloadManager

enum class UpscaleCompareLayoutMode(val label: String) {
    SPLIT("分屏滑动"),
    SIDE_BY_SIDE("左右并排"),
    ENHANCED("仅看超分"),
    ORIGINAL("仅看原图")
}

/**
 * 独立沉浸式超分前后对比弹窗（移植自 Shaft `UpscaleCompareFragment`，Material 3 Expressive + 故障隔离）：
 * - 支持分屏拖拽滑块、左右并排同步缩放/平移、仅看超分、仅看原图 4 种模式；
 * - 展示分辨率变化（如 800×1200 → 3200×4800）与模型摘要；
 * - 提供「保存原图」「保存超分结果」「重置缩放」按钮。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloUpscaleCompareDialog(
    page: PtiloAiEnhancedPage,
    onSaveOriginal: () -> Unit,
    onSaveEnhanced: () -> Unit,
    onDismiss: () -> Unit
) {
    var layoutMode by remember(page.illustId, page.pageIndex) { mutableStateOf(UpscaleCompareLayoutMode.SPLIT) }
    var splitPosition by remember(page.illustId, page.pageIndex) { mutableFloatStateOf(0.5f) }
    var scale by remember(page.illustId, page.pageIndex) { mutableFloatStateOf(1f) }
    var offsetX by remember(page.illustId, page.pageIndex) { mutableFloatStateOf(0f) }
    var offsetY by remember(page.illustId, page.pageIndex) { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        PtiloFeatureIsolator(
            featureId = "mediaai:upscale_compare",
            featureTitle = "超分前后对比",
            trackAsActive = false
        ) {
            Surface(
                color = Color(0xF50B0D0A),
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().systemBarsPadding().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 顶栏：模式切换 + 分辨率变化 + 关闭
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = "超分前后对比 · ${page.resolutionTransitionLabel}",
                                style = typography.titleMedium,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (page.summary.isNotBlank()) {
                                Text(
                                    text = page.summary,
                                    style = typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.72f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        TextButton(onClick = { scale = 1f; offsetX = 0f; offsetY = 0f }) {
                            Text("重置缩放", color = Color.White)
                        }
                        FilledTonalButton(onClick = onDismiss, shape = CircleShape) {
                            Text("关闭")
                        }
                    }

                    // 4 模式切换条
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UpscaleCompareLayoutMode.entries.forEach { m ->
                            FilterChip(
                                selected = layoutMode == m,
                                onClick = { layoutMode = m },
                                label = { Text(m.label) },
                                shape = CircleShape
                            )
                        }
                    }

                    // 主对比画布（支持双指/滚轮同步缩放与平移）
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .pointerInput(layoutMode) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (scale * zoom).coerceIn(1f, 6f)
                                    scale = nextScale
                                    if (nextScale > 1.01f) {
                                        offsetX += pan.x
                                        offsetY += pan.y
                                    } else {
                                        offsetX = 0f
                                        offsetY = 0f
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        val zoomModifier = Modifier.fillMaxSize().graphicsLayer {
                            scaleX = scale
                            scaleY = scale
                            translationX = offsetX
                            translationY = offsetY
                        }
                        when (layoutMode) {
                            UpscaleCompareLayoutMode.SIDE_BY_SIDE -> {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(Modifier.weight(1f).fillMaxHeight()) {
                                        Image(
                                            bitmap = page.originalBitmap,
                                            contentDescription = "原图",
                                            contentScale = ContentScale.Fit,
                                            modifier = zoomModifier
                                        )
                                        CompareCornerBadge("原图", Modifier.align(Alignment.TopStart).padding(8.dp))
                                    }
                                    Box(Modifier.weight(1f).fillMaxHeight()) {
                                        Image(
                                            bitmap = page.enhancedBitmap,
                                            contentDescription = "超分结果",
                                            contentScale = ContentScale.Fit,
                                            modifier = zoomModifier
                                        )
                                        CompareCornerBadge("AI 增强", Modifier.align(Alignment.TopStart).padding(8.dp))
                                    }
                                }
                            }
                            UpscaleCompareLayoutMode.SPLIT -> {
                                PtiloAiComparePageCanvas(
                                    page = page,
                                    mode = PtiloAiCompareMode.SPLIT,
                                    splitPosition = splitPosition,
                                    onSplitPositionChange = { splitPosition = it },
                                    modifier = zoomModifier
                                )
                            }
                            UpscaleCompareLayoutMode.ENHANCED -> {
                                PtiloAiComparePageCanvas(
                                    page = page,
                                    mode = PtiloAiCompareMode.ENHANCED,
                                    splitPosition = splitPosition,
                                    onSplitPositionChange = { splitPosition = it },
                                    modifier = zoomModifier
                                )
                            }
                            UpscaleCompareLayoutMode.ORIGINAL -> {
                                PtiloAiComparePageCanvas(
                                    page = page,
                                    mode = PtiloAiCompareMode.ORIGINAL,
                                    splitPosition = splitPosition,
                                    onSplitPositionChange = { splitPosition = it },
                                    modifier = zoomModifier
                                )
                            }
                        }
                    }

                    // 底部操作栏：保存原图 / 保存超分结果（对齐 Shaft UpscaleCompareFragment）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
                    ) {
                        OutlinedButton(onClick = onSaveOriginal, shape = CircleShape) {
                            Text("保存原图", color = Color.White)
                        }
                        Button(onClick = onSaveEnhanced, shape = CircleShape) {
                            Text("保存超分结果")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareCornerBadge(label: String, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.65f),
        modifier = modifier
    ) {
        Text(
            text = label,
            style = typography.labelSmall,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

enum class MediaAiModelCategory(val label: String) {
    ALL("全部模型"),
    UPSCALE("超分辨率"),
    REMBG("智能抠图"),
    MANGA("漫画汉化"),
    INTERPOLATION("动图补帧")
}

fun categorizeMediaAiModel(model: DownloadableModel): MediaAiModelCategory = when (model) {
    is UpscaleModel -> MediaAiModelCategory.UPSCALE
    is RembgModel -> MediaAiModelCategory.REMBG
    is ComicTextDetectorModel, is MangaOcrModel, is TranslationModel -> MediaAiModelCategory.MANGA
    is RifeModel -> MediaAiModelCategory.INTERPOLATION
    else -> MediaAiModelCategory.ALL
}

/**
 * 统一 AI 模型选择与管理弹窗（移植自 Shaft `ModelPickerDialog` + `RembgModelPickerDialog` 并扩展至全 MediaAI 目录）：
 * - 支持按能力分类（超分 / 抠图 / 漫画汉化 / 动图补帧）快速筛选；
 * - 支持一键设为默认模型、按需在线下载（支持 GitHub 加速镜像）、取消下载与删除清理空间；
 * - 全流程故障隔离（`PtiloFeatureIsolator`）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloModelPickerDialog(
    initialCategory: MediaAiModelCategory = MediaAiModelCategory.UPSCALE,
    selectedModelId: String? = null,
    onSelectModel: (DownloadableModel) -> Unit,
    onDismiss: () -> Unit
) {
    val modelStates by MediaAiModelCoordinator.modelStates.collectAsState()
    val proxyPrefix by MediaAiModelCoordinator.githubProxyPrefix.collectAsState()
    var category by remember(initialCategory) { mutableStateOf(initialCategory) }

    LaunchedEffect(Unit) { MediaAiModelCoordinator.refreshAll() }

    val filteredModels = remember(category) {
        val all = ModelDownloadManager.allCatalogModels
        if (category == MediaAiModelCategory.ALL) all
        else all.filter { categorizeMediaAiModel(it) == category }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = { Text("选择与管理 AI 模型", style = typography.titleLargeEmphasized) },
        text = {
            PtiloFeatureIsolator("mediaai:model_picker", "AI 模型管理", trackAsActive = false) {
                Column(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 240.dp, max = 480.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MediaAiModelCategory.entries.forEach { cat ->
                            FilterChip(
                                selected = category == cat,
                                onClick = { category = cat },
                                label = { Text(cat.label, style = typography.labelSmall) },
                                shape = CircleShape
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        MediaAiModelCoordinator.githubMirrorPresets.forEach { (prefix, label) ->
                            FilterChip(
                                selected = proxyPrefix == prefix,
                                onClick = { MediaAiModelCoordinator.setGithubProxyPrefix(prefix) },
                                label = { Text(label, style = typography.labelSmall) },
                                shape = CircleShape
                            )
                        }
                    }

                    val keyed = remember(filteredModels) { buildUniqueLazyKeys(filteredModels) { "model_${it.id}" } }
                    LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredModels.size, key = { idx -> keyed[idx] }) { idx ->
                            val model = filteredModels[idx]
                            val state = modelStates[model.id]
                            val isSelected = model.id == selectedModelId
                            val isReady = state?.isReady == true
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) colorScheme.primaryContainer.copy(alpha = 0.5f) else colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, if (isSelected) colorScheme.primary else colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                                        Column(Modifier.weight(1f)) {
                                            Text(model.displayName, style = typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text("${model.sizeLabel} · ${model.description}", style = typography.bodySmall, color = colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    if (state?.isBusy == true) {
                                        LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (isReady) {
                                            Button(
                                                onClick = { onSelectModel(model); onDismiss() },
                                                shape = CircleShape,
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                                            ) { Text(if (isSelected) "当前默认" else "使用此模型", style = typography.labelMedium) }
                                            if (MediaAiModelCoordinator.isModelDownloadable(model)) {
                                                TextButton(onClick = { MediaAiModelCoordinator.deleteModel(model) }) {
                                                    Text("删除", color = colorScheme.error)
                                                }
                                            }
                                        } else if (state?.isBusy == true) {
                                            OutlinedButton(onClick = { MediaAiModelCoordinator.cancelDownload(model.id) }, shape = CircleShape) {
                                                Text("取消下载")
                                            }
                                        } else {
                                            FilledTonalButton(
                                                onClick = { MediaAiModelCoordinator.startDownload(model) },
                                                shape = CircleShape,
                                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                                            ) { Text("下载模型", style = typography.labelMedium) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}

@Preview(name = "AI 模型选择弹窗 · 360dp", widthDp = 360, heightDp = 480)
@Composable
private fun PtiloModelPickerDialogPreview() {
    TomatoTheme {
        PtiloModelPickerDialog(
            initialCategory = MediaAiModelCategory.UPSCALE,
            selectedModelId = UpscaleModel.REAL_ESRGAN.id,
            onSelectModel = {},
            onDismiss = {}
        )
    }
}
