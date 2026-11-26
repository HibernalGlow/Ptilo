package org.nsh07.pomodoro.ui.mediaai

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.mediaai.models.ComicTextDetectorModel
import org.ptilo.mediaai.models.DownloadableModel
import org.ptilo.mediaai.models.MangaOcrModel
import org.ptilo.mediaai.models.RembgModel
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.stop

/**
 * 紧凑型内联模型状态横幅（桌面与 360dp 手机窄屏自适应，无本地兜底提示）。
 */
@Composable
fun MediaAiModelStatusBanner(
    check: MediaAiFeatureModelCheck,
    modelStates: Map<String, MediaAiModelItemState>,
    onDownloadMissing: () -> Unit,
    onCancelDownload: (String) -> Unit,
    modifier: Modifier = Modifier,
    readyHint: String? = null
) {
    val activeDownloading = check.requiredModels
        .mapNotNull { modelStates[it.id] }
        .firstOrNull { it.isBusy }
    val failedState = check.requiredModels
        .mapNotNull { modelStates[it.id] }
        .firstOrNull { it.phase == MediaAiModelPhase.FAILED }

    when {
        activeDownloading != null -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.secondaryContainer,
                modifier = modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            val actionLabel = if (activeDownloading.phase == MediaAiModelPhase.EXTRACTING) {
                                "正在解压 ${activeDownloading.model.displayName}..."
                            } else {
                                "正在下载 ${activeDownloading.model.displayName}"
                            }
                            Text(
                                text = actionLabel,
                                style = typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val detail = buildString {
                                if (activeDownloading.totalBytes > 0L) {
                                    append(formatMediaAiBytes(activeDownloading.bytesRead))
                                    append(" / ")
                                    append(formatMediaAiBytes(activeDownloading.totalBytes))
                                } else {
                                    append(activeDownloading.model.sizeLabel)
                                }
                                val speed = formatMediaAiSpeed(activeDownloading.speedBytesPerSec)
                                if (speed.isNotBlank()) {
                                    append(" · ")
                                    append(speed)
                                }
                            }
                            Text(
                                text = detail,
                                style = typography.labelSmall,
                                color = colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalIconButton(
                            onClick = { onCancelDownload(activeDownloading.model.id) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                painterResource(Res.drawable.stop),
                                contentDescription = "取消下载",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    if (activeDownloading.totalBytes > 0L && activeDownloading.phase == MediaAiModelPhase.DOWNLOADING) {
                        LinearProgressIndicator(
                            progress = { activeDownloading.progress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        check.hasDownloadableMissing -> {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colorScheme.tertiaryContainer,
                modifier = modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            painterResource(Res.drawable.download),
                            contentDescription = null,
                            tint = colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "缺少端侧模型（${check.missingSizeSummary}）",
                                style = typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onTertiaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = check.missingDownloadable.joinToString("、") { "${it.displayName}(${it.sizeLabel})" },
                                style = typography.labelSmall,
                                color = colorScheme.onTertiaryContainer.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        FilledTonalButton(
                            onClick = onDownloadMissing,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = if (failedState != null) "重试下载" else "一键下载",
                                style = typography.labelSmall,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    failedState?.errorMessage?.let { err ->
                        Text(
                            text = "上次下载失败：$err",
                            style = typography.labelSmall,
                            color = colorScheme.error,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        check.isAllReady -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colorScheme.primaryContainer.copy(alpha = 0.55f),
                modifier = modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painterResource(Res.drawable.check),
                        contentDescription = null,
                        tint = colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = readyHint ?: "${check.featureTitle} 端侧模型已就绪",
                        style = typography.labelSmall,
                        color = colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        else -> {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colorScheme.errorContainer.copy(alpha = 0.7f),
                modifier = modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painterResource(Res.drawable.info),
                        contentDescription = null,
                        tint = colorScheme.onErrorContainer,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "缺少模型文件：${check.missingBundledOnly.joinToString("、") { it.displayName }}，请先下载安装后再执行",
                        style = typography.labelSmall,
                        color = colorScheme.onErrorContainer,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

/**
 * 缺失模型自动引导与下载弹窗（桌面与移动端统一 MD3E 样式，360dp 窄屏安全）。
 * 缺失模型时自动弹出，仅提供「立即下载并继续」与「取消」（移除本地兜底入口）。
 */
@Composable
fun MediaAiMissingModelPromptDialog(
    check: MediaAiFeatureModelCheck,
    modelStates: Map<String, MediaAiModelItemState>,
    githubProxyPrefix: String,
    isDownloadingBatch: Boolean,
    batchError: String?,
    onSelectGithubProxy: (String) -> Unit,
    onStartDownloadAndContinue: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    Dialog(
        onDismissRequest = { if (!isDownloadingBatch) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        MediaAiMissingModelPromptContent(
            check = check,
            modelStates = modelStates,
            githubProxyPrefix = githubProxyPrefix,
            isDownloadingBatch = isDownloadingBatch,
            batchError = batchError,
            onSelectGithubProxy = onSelectGithubProxy,
            onStartDownloadAndContinue = onStartDownloadAndContinue,
            onCancelDownload = onCancelDownload,
            onDismiss = onDismiss,
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(horizontal = 16.dp, vertical = 20.dp)
        )
    }
}

@Composable
fun MediaAiMissingModelPromptContent(
    check: MediaAiFeatureModelCheck,
    modelStates: Map<String, MediaAiModelItemState>,
    githubProxyPrefix: String,
    isDownloadingBatch: Boolean,
    batchError: String?,
    onSelectGithubProxy: (String) -> Unit,
    onStartDownloadAndContinue: () -> Unit,
    onCancelDownload: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colorScheme.surfaceContainerHigh,
        tonalElevation = 6.dp,
        shadowElevation = 12.dp,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = colorScheme.tertiaryContainer,
                    modifier = Modifier.size(38.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            painterResource(Res.drawable.download),
                            contentDescription = null,
                            tint = colorScheme.onTertiaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "需要下载端侧 AI 模型",
                        style = typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${check.featureTitle} · 共需 ${check.missingSizeSummary}",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                FilledTonalIconButton(
                    onClick = onDismiss,
                    enabled = !isDownloadingBatch,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(16.dp))
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                check.missingDownloadable.forEach { model ->
                    val state = modelStates[model.id]
                    MissingModelItemCard(model = model, state = state)
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "下载线路（GitHub 释放包）",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MediaAiModelCoordinator.githubMirrorPresets.forEach { (prefix, label) ->
                        FilterChip(
                            selected = githubProxyPrefix == prefix,
                            onClick = { onSelectGithubProxy(prefix) },
                            enabled = !isDownloadingBatch,
                            label = { Text(label, style = typography.labelSmall) },
                            shape = CircleShape
                        )
                    }
                }
            }

            if (!batchError.isNullOrBlank()) {
                Text(
                    text = batchError,
                    style = typography.bodySmall,
                    color = colorScheme.error,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isDownloadingBatch) {
                    OutlinedButton(
                        onClick = onCancelDownload,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(painterResource(Res.drawable.stop), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("取消下载")
                    }
                } else {
                    Button(
                        onClick = onStartDownloadAndContinue,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(painterResource(Res.drawable.download), contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "立即下载并继续 (${check.missingSizeSummary})",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("取消")
                    }
                }
            }
        }
    }
}

@Composable
private fun MissingModelItemCard(
    model: DownloadableModel,
    state: MediaAiModelItemState?
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.displayName,
                        style = typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = model.description,
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                val badgeText = when (state?.phase) {
                    MediaAiModelPhase.READY -> "已就绪"
                    MediaAiModelPhase.EXTRACTING -> "解压中"
                    MediaAiModelPhase.DOWNLOADING -> "${(state.progress * 100).toInt()}%"
                    MediaAiModelPhase.FAILED -> "失败"
                    else -> model.sizeLabel
                }
                val badgeContainer = when (state?.phase) {
                    MediaAiModelPhase.READY -> colorScheme.primaryContainer
                    MediaAiModelPhase.FAILED -> colorScheme.errorContainer
                    else -> colorScheme.secondaryContainer
                }
                val badgeContent = when (state?.phase) {
                    MediaAiModelPhase.READY -> colorScheme.onPrimaryContainer
                    MediaAiModelPhase.FAILED -> colorScheme.onErrorContainer
                    else -> colorScheme.onSecondaryContainer
                }
                Surface(shape = CircleShape, color = badgeContainer) {
                    Text(
                        text = badgeText,
                        style = typography.labelSmall,
                        color = badgeContent,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            if (state != null && state.isBusy) {
                if (state.totalBytes > 0L && state.phase == MediaAiModelPhase.DOWNLOADING) {
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                val speed = formatMediaAiSpeed(state.speedBytesPerSec)
                val progressText = if (state.phase == MediaAiModelPhase.EXTRACTING) {
                    "正在校验并解压模型权重..."
                } else if (state.totalBytes > 0L) {
                    "${formatMediaAiBytes(state.bytesRead)} / ${formatMediaAiBytes(state.totalBytes)}" +
                        if (speed.isNotBlank()) " · $speed" else ""
                } else {
                    "正在连接服务器..."
                }
                Text(
                    text = progressText,
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Preview
@Composable
private fun PreviewMediaAiMissingModelPromptCompactDark() {
    val check = MediaAiFeatureModelCheck(
        featureTitle = "离线漫画汉化套件",
        requiredModels = listOf(ComicTextDetectorModel.CTD_BASE, MangaOcrModel.MANGA_OCR_BASE),
        missingDownloadable = listOf(ComicTextDetectorModel.CTD_BASE, MangaOcrModel.MANGA_OCR_BASE),
        missingBundledOnly = emptyList()
    )
    TomatoTheme(darkTheme = true) {
        Box(modifier = Modifier.width(360.dp).padding(12.dp)) {
            MediaAiMissingModelPromptContent(
                check = check,
                modelStates = mapOf(
                    ComicTextDetectorModel.CTD_BASE.id to MediaAiModelItemState(
                        model = ComicTextDetectorModel.CTD_BASE,
                        phase = MediaAiModelPhase.DOWNLOADING,
                        progress = 0.42f,
                        bytesRead = 24L * 1024 * 1024,
                        totalBytes = 57L * 1024 * 1024,
                        speedBytesPerSec = 3.6 * 1024 * 1024
                    )
                ),
                githubProxyPrefix = "https://gh-proxy.com",
                isDownloadingBatch = true,
                batchError = null,
                onSelectGithubProxy = {},
                onStartDownloadAndContinue = {},
                onCancelDownload = {},
                onDismiss = {}
            )
        }
    }
}

@Preview
@Composable
private fun PreviewMediaAiModelStatusBannerCompactLight() {
    val check = MediaAiFeatureModelCheck(
        featureTitle = "智能抠图 (ISNet-Anime)",
        requiredModels = listOf(RembgModel.ISNET_ANIME),
        missingDownloadable = listOf(RembgModel.ISNET_ANIME),
        missingBundledOnly = emptyList()
    )
    TomatoTheme(darkTheme = false) {
        Box(modifier = Modifier.width(360.dp).padding(12.dp)) {
            MediaAiModelStatusBanner(
                check = check,
                modelStates = emptyMap(),
                onDownloadMissing = {},
                onCancelDownload = {}
            )
        }
    }
}
