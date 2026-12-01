/*
 * Pixiv-Shaft v4.9.5–v4.9.9 Cross-Platform CMP Feature Suite
 * - Image Filter Presets & Real-Time ColorMatrix (adapted from Shaft v4.9.8 ImageFilters.kt)
 * - Manga Vision / Text Translation Overlay with Original/Translated toggle (v4.9.6)
 * - Ugoira Frame Scrubber & Single-Frame Lossless Export (v4.9.6)
 * - Offline Snapshot Manager with Batch Pause/Resume/Cancel (v4.9.9)
 * - AI Tag Rules + Cloud Translation Settings Pane (v4.9.8–v4.9.9)
 */
package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.mediaai.MediaAiMissingModelPromptDialog
import org.nsh07.pomodoro.ui.mediaai.MediaAiModelCoordinator
import org.nsh07.pomodoro.ui.mediaai.MediaAiModelManagerCard
import org.nsh07.pomodoro.ui.mediaai.MediaAiModelStatusBanner
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloAiTagRules
import org.nsh07.pomodoro.ui.mediaai.resolvePlatformMediaAiModelBaseDir
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.TranslateDisplayStyle
import org.ptilo.core.domain.TranslateEngineType
import org.ptilo.infrastructure.sync.MangaBubbleTranslation
import org.ptilo.infrastructure.sync.PtiloSnapshotStore
import org.ptilo.infrastructure.sync.PtiloTranslatorEngine
import org.ptilo.infrastructure.sync.createDefaultSyncCredentialStore
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.contrast
import tomato.shared.generated.resources.delete
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.language
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.refresh
import kotlin.math.roundToInt

/**
 * 跨平台图片滤镜预设（参考 Pixiv-Shaft v4.9.8 ImageFilters.kt 风格，基于 Compose ColorMatrix 零原生依赖实时渲染）。
 */
enum class PtiloImageFilterPreset(
    val displayName: String,
    val contrast: Float,
    val saturation: Float,
    val brightness: Float,
    val warmth: Float
) {
    ORIGINAL("原图", 1.0f, 1.0f, 0f, 0f),
    FILM_A6("胶片 A6", 1.08f, 0.90f, 4f, 0.08f),
    CREAM("奶油柔和", 0.94f, 0.88f, 12f, 0.06f),
    CINEMA_TEAL("电影青橙", 1.15f, 1.12f, -4f, -0.06f),
    CCD_RETRO("CCD 复古", 1.12f, 1.18f, 2f, 0.12f),
    JAPANESE_AIRY("日系清透", 0.96f, 0.92f, 14f, -0.08f),
    MONO_NOIR("黑白质感", 1.22f, 0.0f, -2f, 0f)
}

fun buildPtiloImageColorFilter(
    preset: PtiloImageFilterPreset,
    extraExposure: Float = 0f,
    extraContrast: Float = 0f,
    extraSaturation: Float = 0f
): ColorFilter? {
    if (preset == PtiloImageFilterPreset.ORIGINAL &&
        extraExposure == 0f && extraContrast == 0f && extraSaturation == 0f
    ) return null

    val sat = (preset.saturation + extraSaturation).coerceIn(0f, 2f)
    val con = (preset.contrast + extraContrast).coerceIn(0.5f, 2f)
    val bri = preset.brightness + extraExposure * 45f
    val warm = preset.warmth

    val satMatrix = ColorMatrix().apply { setToSaturation(sat) }
    val translate = (-0.5f * con + 0.5f) * 255f + bri
    val rGain = con * (1f + warm)
    val gGain = con
    val bGain = con * (1f - warm)
    val toneMatrix = ColorMatrix(
        floatArrayOf(
            rGain, 0f, 0f, 0f, translate,
            0f, gGain, 0f, 0f, translate,
            0f, 0f, bGain, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    toneMatrix.timesAssign(satMatrix)
    return ColorFilter.colorMatrix(toneMatrix)
}

/**
 * 看图页实时滤镜调节条（v4.9.8）：支持 7 款预设 + 曝光/对比度/饱和度滑条实时生效。
 */
@Composable
fun PtiloImageFilterBar(
    selectedPreset: PtiloImageFilterPreset,
    extraExposure: Float,
    extraContrast: Float,
    extraSaturation: Float,
    onPresetSelect: (PtiloImageFilterPreset) -> Unit,
    onExposureChange: (Float) -> Unit,
    onContrastChange: (Float) -> Unit,
    onSaturationChange: (Float) -> Unit,
    onReset: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        tonalElevation = 4.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("图片滤镜与调色", style = typography.labelLarge, color = colorScheme.primary)
                TextButton(onClick = onReset) { Text("还原原图", style = typography.labelSmall) }
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                PtiloImageFilterPreset.entries.forEach { preset ->
                    FilterChip(
                        selected = preset == selectedPreset,
                        onClick = { onPresetSelect(preset) },
                        label = { Text(preset.displayName, style = typography.labelSmall) },
                        shape = CircleShape
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("曝光 ${(extraExposure * 100).roundToInt()}", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                    Slider(value = extraExposure, onValueChange = onExposureChange, valueRange = -0.6f..0.6f)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("对比 ${(extraContrast * 100).roundToInt()}", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                    Slider(value = extraContrast, onValueChange = onContrastChange, valueRange = -0.4f..0.5f)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text("饱和 ${(extraSaturation * 100).roundToInt()}", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                    Slider(value = extraSaturation, onValueChange = onSaturationChange, valueRange = -0.8f..0.8f)
                }
            }
        }
    }
}

/**
 * 漫画翻译面板（v4.9.6 原图 / 译文对照切换 + 多模态 AI 识图翻译 + 免密钥 Google 文本翻译）。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloMangaTranslateDialogContent(
    imageUrl: String,
    settings: PtiloSettings,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val translator = remember { PtiloTranslatorEngine() }
    val credStore = remember { createDefaultSyncCredentialStore() }

    var showTranslated by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var bubbles by remember { mutableStateOf<List<MangaBubbleTranslation>>(emptyList()) }
    var manualInput by remember { mutableStateOf("") }
    var manualResult by remember { mutableStateOf("") }

    val modelStates by MediaAiModelCoordinator.modelStates.collectAsState()
    val githubProxyPrefix by MediaAiModelCoordinator.githubProxyPrefix.collectAsState()
    var showOfflineModelDialog by remember { mutableStateOf(false) }
    var isDownloadingOfflineBatch by remember { mutableStateOf(false) }
    var offlineBatchError by remember { mutableStateOf<String?>(null) }
    var offlineDownloadJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(Unit) {
        MediaAiModelCoordinator.refreshAll()
    }
    val mangaOfflineCheck = remember(modelStates) {
        MediaAiModelCoordinator.checkMangaOfflineRequirement()
    }

    fun runVisionTranslate() {
        if (busy) return
        busy = true
        errorMsg = null
        scope.launch {
            val apiKey = credStore.load().aiTranslateApiKey
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    val client = OkHttpClient()
                    val req = Request.Builder()
                        .url(imageUrl)
                        .header("Referer", "https://app-api.pixiv.net/")
                        .header("User-Agent", "PixivAndroidApp/5.0.234 (Android 14; Pixel 8)")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (resp.isSuccessful) resp.body?.bytes() else null
                    }
                }.getOrNull()
            }
            if (bytes == null) {
                errorMsg = "无法拉取当前漫画原图，请检查网络或图床设置"
                busy = false
                return@launch
            }
            val res = translator.translateMangaImage(bytes, settings = settings, apiKey = apiKey)
            res.onSuccess { list ->
                bubbles = list
                showTranslated = true
            }.onFailure { err ->
                errorMsg = err.message ?: "漫画翻译失败"
            }
            busy = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.widthIn(min = 340.dp, max = 640.dp).fillMaxHeight(0.82f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("漫画页面翻译", style = typography.titleLargeEmphasized)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PtiloConnectedTabGroup(
                            items = listOf(false, true),
                            selectedItem = showTranslated,
                            label = { tr -> if (tr) "译文对照" else "原图" },
                            onSelect = { showTranslated = it },
                            compact = true
                        )
                        FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                            Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { runVisionTranslate() },
                        enabled = !busy,
                        shape = CircleShape
                    ) {
                        Text(if (busy) "正在识图翻译..." else "AI 识图翻译本页")
                    }
                }

                MediaAiModelStatusBanner(
                    check = mangaOfflineCheck,
                    modelStates = modelStates,
                    readyHint = "离线漫画模型套件（CTD + Manga-OCR + Opus-MT）已就绪",
                    onDownloadMissing = {
                        offlineBatchError = null
                        showOfflineModelDialog = true
                    },
                    onCancelDownload = { MediaAiModelCoordinator.cancelDownload(it) }
                )

                errorMsg?.let { Text(it, style = typography.bodySmall, color = colorScheme.error) }

                if (bubbles.isNotEmpty()) {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        items(bubbles, key = { it.index }) { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text("气泡 #${item.index}", style = typography.labelSmall, color = colorScheme.primary)
                                    if (showTranslated) {
                                        Text(item.translated, style = typography.bodyMedium, color = colorScheme.onSurface)
                                        if (item.original.isNotBlank()) {
                                            Text(item.original, style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                                        }
                                    } else {
                                        Text(item.original.ifBlank { item.translated }, style = typography.bodyMedium, color = colorScheme.onSurface)
                                    }
                                }
                            }
                        }
                    }
                } else {
                    HorizontalDivider()
                    Text("免密钥文本快速翻译（Google Web）", style = typography.labelLarge, color = colorScheme.primary)
                    OutlinedTextField(
                        value = manualInput,
                        onValueChange = { manualInput = it },
                        label = { Text("输入或粘贴气泡日文文本...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            if (manualInput.isBlank() || busy) return@Button
                            busy = true
                            errorMsg = null
                            scope.launch {
                                val res = translator.translateText(manualInput, settings, credStore.load().aiTranslateApiKey)
                                res.onSuccess { manualResult = it }.onFailure { errorMsg = it.message }
                                busy = false
                            }
                        },
                        enabled = !busy && manualInput.isNotBlank(),
                        shape = CircleShape
                    ) { Text("翻译文本") }
                    if (manualResult.isNotBlank()) {
                        Surface(shape = shapes.large, color = colorScheme.secondaryContainer, modifier = Modifier.fillMaxWidth()) {
                            Text(manualResult, style = typography.bodyMedium, color = colorScheme.onSecondaryContainer, modifier = Modifier.padding(12.dp))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
        }
    }

    if (showOfflineModelDialog && mangaOfflineCheck.hasDownloadableMissing) {
        MediaAiMissingModelPromptDialog(
            check = mangaOfflineCheck,
            modelStates = modelStates,
            githubProxyPrefix = githubProxyPrefix,
            isDownloadingBatch = isDownloadingOfflineBatch,
            batchError = offlineBatchError,
            onSelectGithubProxy = { MediaAiModelCoordinator.setGithubProxyPrefix(it) },
            onStartDownloadAndContinue = {
                if (isDownloadingOfflineBatch) return@MediaAiMissingModelPromptDialog
                isDownloadingOfflineBatch = true
                offlineBatchError = null
                offlineDownloadJob = scope.launch {
                    val ok = MediaAiModelCoordinator.downloadModelsSequentially(mangaOfflineCheck.missingDownloadable)
                    isDownloadingOfflineBatch = false
                    offlineDownloadJob = null
                    if (ok) {
                        showOfflineModelDialog = false
                    } else {
                        offlineBatchError = "离线模型下载未完成，可切换加速线路重试"
                    }
                }
            },
            onCancelDownload = {
                offlineDownloadJob?.cancel()
                offlineDownloadJob = null
                mangaOfflineCheck.missingDownloadable.forEach { MediaAiModelCoordinator.cancelDownload(it.id) }
                isDownloadingOfflineBatch = false
            },
            onDismiss = {
                if (!isDownloadingOfflineBatch) showOfflineModelDialog = false
            }
        )
    }
}

/**
 * 离线快照管理弹窗（参考 Pixiv-Shaft v4.9.9）：
 * - 支持从当前收藏夹一键批量生成离线快照，带暂停 / 继续 / 取消控制
 * - 展示所有本地已保存快照（含动图标记）与一键删除
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloOfflineSnapshotManagerDialog(
    bookmarkItems: List<IllustSummaryDto>,
    onDismiss: () -> Unit
) {
    val records by PtiloSnapshotStore.records.collectAsState()
    val progress by PtiloSnapshotStore.batchProgress.collectAsState()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.widthIn(min = 340.dp, max = 660.dp).fillMaxHeight(0.82f)
        ) {
            Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("离线快照管理 (${records.size})", style = typography.titleLargeEmphasized)
                        Text("瀑布流与浏览记录会自动标记已生成快照的作品", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    }
                    FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                    }
                }

                // 批量任务控制卡
                Surface(shape = shapes.large, color = colorScheme.surfaceContainerLow, modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (!progress.running) {
                                Button(
                                    onClick = { PtiloSnapshotStore.startBatchFromBookmarks(bookmarkItems) },
                                    enabled = bookmarkItems.isNotEmpty(),
                                    shape = CircleShape
                                ) {
                                    Text("从收藏批量生成 (${bookmarkItems.size})")
                                }
                            } else {
                                if (progress.paused) {
                                    Button(onClick = { PtiloSnapshotStore.resumeBatch() }, shape = CircleShape) { Text("继续") }
                                } else {
                                    FilledTonalButton(onClick = { PtiloSnapshotStore.pauseBatch() }, shape = CircleShape) { Text("暂停") }
                                }
                                OutlinedButton(onClick = { PtiloSnapshotStore.cancelBatch() }, shape = CircleShape) { Text("取消") }
                            }
                        }
                        if (progress.running || progress.completed > 0) {
                            val ratio = if (progress.total > 0) (progress.completed + progress.failed).toFloat() / progress.total else 0f
                            LinearProgressIndicator(progress = { ratio.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth())
                            Text(
                                text = "进度 ${progress.completed}/${progress.total}（失败 ${progress.failed}）${if (progress.currentTitle.isNotBlank()) " · ${progress.currentTitle}" else ""}",
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                if (records.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("暂无离线快照，可点击上方从收藏批量生成，或在作品详情页一键快照。", style = typography.bodyMedium, color = colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyColumn(
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        items(records, key = { it.illustId }) { rec ->
                            Surface(shape = RoundedCornerShape(14.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Text(rec.title.ifBlank { "#${rec.illustId}" }, style = typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            if (rec.isUgoira) {
                                                Surface(shape = CircleShape, color = colorScheme.tertiaryContainer) {
                                                    Text("动图快照", style = typography.labelSmall, color = colorScheme.onTertiaryContainer, modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp))
                                                }
                                            }
                                        }
                                        Text("${rec.authorName} · ${rec.localPagePaths.size}P 本地缓存", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                                    }
                                    IconButton(onClick = { PtiloSnapshotStore.deleteSnapshot(rec.illustId) }) {
                                        Icon(painterResource(Res.drawable.delete), contentDescription = "删除快照")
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

/**
 * 翻译与 AI 识别设置页（移植自 Pixiv-Shaft v4.9.8–v4.9.9 AiTranslateSettingsFragment + AiTagRulesSheet）：
 * - 云端翻译引擎（免密钥 Google Web / OpenAI 兼容 AI + 多模态漫画翻译 + 一键连通性测试）
 * - AI 标签辅助识别（24 条内置标签逐条启停 + 自定义标签）
 * - 就地过滤开关（隐藏已收藏、妨碍搜索作品筛选）
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun PtiloAiAndTranslateSettingsPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val scope = rememberCoroutineScope()
    val credStore = remember { createDefaultSyncCredentialStore() }
    val translator = remember { PtiloTranslatorEngine() }

    var apiKey by remember { mutableStateOf(credStore.load().aiTranslateApiKey) }
    var baseUrl by remember(settings.aiTranslateBaseUrl) { mutableStateOf(settings.aiTranslateBaseUrl) }
    var modelName by remember(settings.aiTranslateModel) { mutableStateOf(settings.aiTranslateModel) }
    var customTagInput by remember { mutableStateOf("") }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var testBusy by remember { mutableStateOf(false) }
    val mediaAiModelStates by MediaAiModelCoordinator.modelStates.collectAsState()
    val mediaAiGithubProxy by MediaAiModelCoordinator.githubProxyPrefix.collectAsState()

    LaunchedEffect(Unit) {
        MediaAiModelCoordinator.refreshAll()
    }

    val jumpSections = remember {
        listOf(
            SettingJumpSection("云端翻译引擎", 0, Res.drawable.language),
            SettingJumpSection("端侧离线模型", 3, Res.drawable.folder),
            SettingJumpSection("AI 标签辅助识别", 6, Res.drawable.bolt),
            SettingJumpSection("就地列表过滤", 10, Res.drawable.contrast)
        )
    }

    DetailPaneScaffold(
        title = "翻译与 AI",
        subtitle = "漫画/小说云端翻译、AI 标签识别与就地内容过滤",
        bottomPadding = bottomPadding,
        onBack = onBack,
        sections = jumpSections,
        initialJumpItemIndex = initialJumpItemIndex
    ) {
        // 0: 云端翻译引擎
        item {
            Text("云端翻译引擎（漫画 / 小说 / 评论）", style = typography.titleMediumEmphasized, color = colorScheme.primary, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
        }
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.language), contentDescription = null) },
                content = { Text("默认翻译引擎与译文样式") },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                        PtiloConnectedTabGroup(
                            items = TranslateEngineType.entries,
                            selectedItem = settings.translateEngine,
                            label = { it.displayName },
                            onSelect = { eng -> onUpdateSettings(settings.copy(translation = settings.translation.copy(translateEngine = eng))) },
                            fillWidth = true,
                            wrapWhenNarrow = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("UI 译文显示样式（详情页标题 / 简介 / 标签 / 评论）", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                            PtiloConnectedTabGroup(
                                items = TranslateDisplayStyle.entries,
                                selectedItem = settings.translateDisplayStyle,
                                label = { it.displayName },
                                onSelect = { style ->
                                    onUpdateSettings(settings.copy(translation = settings.translation.copy(translateDisplayStyle = style)))
                                },
                                fillWidth = true,
                                compact = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (settings.translateEngine == TranslateEngineType.LOCAL_OPUS_MT) {
                            Text(
                                "端侧离线 Opus-MT（87MB ONNX）将直接用于详情页、弹幕与漫画气泡翻译，请确保下方已下载 Opus-MT 模型。",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                        if (settings.translateEngine == TranslateEngineType.OPENAI_COMPAT ||
                            settings.translateEngine == TranslateEngineType.LOCAL_INDEX_TRANSLATE
                        ) {
                            val isLocalIndex = settings.translateEngine == TranslateEngineType.LOCAL_INDEX_TRANSLATE
                            OutlinedTextField(
                                value = baseUrl,
                                onValueChange = { baseUrl = it },
                                label = {
                                    Text(
                                        if (isLocalIndex) "本地 llama-server Base URL（默认 http://localhost:8080/v1）"
                                        else "OpenAI 兼容 Base URL"
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedTextField(
                                value = modelName,
                                onValueChange = { modelName = it },
                                label = {
                                    Text(
                                        if (isLocalIndex) "本地模型名（默认 Index-Translate-2B）"
                                        else "模型名（多模态漫画翻译推荐 gpt-4o-mini / gemini-2.5-flash）"
                                    )
                                },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            if (!isLocalIndex) {
                                OutlinedTextField(
                                    value = apiKey,
                                    onValueChange = { apiKey = it },
                                    label = { Text("API Key（保存至本机受限凭据存储）") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    val prev = credStore.load()
                                    credStore.save(prev.copy(aiTranslateApiKey = apiKey.trim()))
                                    val defaultUrl = if (settings.translateEngine == TranslateEngineType.LOCAL_INDEX_TRANSLATE) {
                                        PtiloTranslatorEngine.DEFAULT_LOCAL_INDEX_BASE_URL
                                    } else {
                                        "https://api.openai.com/v1"
                                    }
                                    val defaultModel = if (settings.translateEngine == TranslateEngineType.LOCAL_INDEX_TRANSLATE) {
                                        PtiloTranslatorEngine.DEFAULT_LOCAL_INDEX_MODEL
                                    } else {
                                        "gpt-4o-mini"
                                    }
                                    onUpdateSettings(
                                        settings.copy(
                                            translation = settings.translation.copy(
                                                aiTranslateBaseUrl = baseUrl.trim().ifBlank { defaultUrl },
                                                aiTranslateModel = modelName.trim().ifBlank { defaultModel },
                                            ),
                                        )
                                    )
                                    testStatus = "翻译引擎配置与凭据已保存"
                                },
                                shape = CircleShape
                            ) { Text("保存配置") }
                            FilledTonalButton(
                                onClick = {
                                    if (testBusy) return@FilledTonalButton
                                    testBusy = true
                                    testStatus = "正在测试翻译连通性..."
                                    scope.launch {
                                        val res = translator.translateText(
                                            text = "こんにちは、Pixivの世界へようこそ！",
                                            settings = settings.copy(
                                                translation = settings.translation.copy(
                                                    aiTranslateBaseUrl = baseUrl,
                                                    aiTranslateModel = modelName,
                                                ),
                                            ),
                                            apiKey = apiKey,
                                            modelBaseDir = resolvePlatformMediaAiModelBaseDir()
                                        )
                                        testStatus = res.fold(
                                            onSuccess = { "✓ 翻译连通正常：$it" },
                                            onFailure = { "✗ 翻译失败：${it.message}" }
                                        )
                                        testBusy = false
                                    }
                                },
                                enabled = !testBusy,
                                shape = CircleShape
                            ) { Text(if (testBusy) "测试中..." else "测试翻译") }
                        }
                        testStatus?.let { Text(it, style = typography.bodySmall, color = colorScheme.primary) }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 1)
            )
        }
        item { Spacer(Modifier.height(14.dp)) }

        // 3: MediaAI 端侧离线模型管理（桌面与移动端统一入口）
        item {
            Text(
                "MediaAI 端侧离线模型管理",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            MediaAiModelManagerCard(
                modelStates = mediaAiModelStates,
                githubProxyPrefix = mediaAiGithubProxy,
                onSelectGithubProxy = { MediaAiModelCoordinator.setGithubProxyPrefix(it) },
                onDownload = { MediaAiModelCoordinator.startDownload(it) },
                onCancel = { MediaAiModelCoordinator.cancelDownload(it) },
                onDelete = { MediaAiModelCoordinator.deleteModel(it) }
            )
        }
        item { Spacer(Modifier.height(14.dp)) }

        // 6: AI 标签辅助识别规则（移植自 Shaft AiTagRules）
        item {
            Text("AI 标签辅助识别（Pixiv-Shaft v4.9.8 规则）", style = typography.titleMediumEmphasized, color = colorScheme.primary, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.aiTagAssistEnabled,
                icon = Res.drawable.bolt,
                title = "启用 AI 标签辅助识别",
                description = "除官方 ai_type 标记外，命中内置 24 条或自定义 AI 标签的作品也视为 AI 作品",
                index = 0,
                count = 2,
                onCheckedChange = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(aiTagAssistEnabled = it))) }
            )
        }
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                        Text("点击标签可单独停用或重新启用", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            PtiloAiTagRules.builtinTags.forEach { tag ->
                                val enabled = PtiloAiTagRules.normalize(tag) !in settings.aiTagDisabledTags.map { PtiloAiTagRules.normalize(it) }
                                FilterChip(
                                    selected = enabled,
                                    onClick = {
                                        val norm = PtiloAiTagRules.normalize(tag)
                                        val nextDisabled = if (enabled) settings.aiTagDisabledTags + norm else settings.aiTagDisabledTags.filterNot { PtiloAiTagRules.normalize(it) == norm }
                                        onUpdateSettings(settings.copy(
                                            browsing = settings.browsing.copy(
                                                aiTagDisabledTags = nextDisabled.distinct(),
                                            ),
                                        ))
                                    },
                                    label = { Text(tag, style = typography.labelSmall) },
                                    shape = CircleShape
                                )
                            }
                            settings.aiTagCustomTags.forEach { custom ->
                                InputChip(
                                    selected = true,
                                    onClick = {},
                                    label = { Text(custom, style = typography.labelSmall) },
                                    trailingIcon = {
                                        Icon(
                                            painterResource(Res.drawable.clear),
                                            contentDescription = "删除自定义标签",
                                            modifier = Modifier.size(14.dp).clickable {
                                                onUpdateSettings(settings.copy(
                                                    browsing = settings.browsing.copy(
                                                        aiTagCustomTags = settings.aiTagCustomTags - custom,
                                                    ),
                                                ))
                                            }
                                        )
                                    },
                                    shape = CircleShape
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = customTagInput,
                                onValueChange = { customTagInput = it },
                                label = { Text("添加自定义 AI 识别标签") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = {
                                    val t = customTagInput.trim()
                                    if (t.isNotBlank() && !PtiloAiTagRules.isBuiltinTag(t)) {
                                        onUpdateSettings(settings.copy(
                                            browsing = settings.browsing.copy(
                                                aiTagCustomTags = (settings.aiTagCustomTags + t).distinct(),
                                            ),
                                        ))
                                        customTagInput = ""
                                    }
                                },
                                enabled = customTagInput.isNotBlank(),
                                shape = CircleShape
                            ) {
                                Icon(painterResource(Res.drawable.add), contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("添加")
                            }
                        }
                    }
                }
            )
        }
        item { Spacer(Modifier.height(14.dp)) }

        // 8: 就地列表过滤开关（v4.9.9）
        item {
            Text("就地列表过滤（v4.9.9 无需重新加载）", style = typography.titleMediumEmphasized, color = colorScheme.primary, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp))
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.hideBookmarkedInFeeds,
                icon = Res.drawable.check,
                title = "发现与搜索流中就地隐藏已收藏作品",
                description = "开启后立即在内存中过滤已收藏作品，不重新请求网络",
                index = 0,
                count = 2,
                onCheckedChange = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(hideBookmarkedInFeeds = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.hideSearchObstruction,
                icon = Res.drawable.contrast,
                title = "过滤可能妨碍搜索的作品",
                description = "自动隐藏低收藏且含引流/宣传垃圾标签的干扰作品",
                index = 1,
                count = 2,
                onCheckedChange = { onUpdateSettings(settings.copy(search = settings.search.copy(hideSearchObstruction = it))) }
            )
        }
    }
}
