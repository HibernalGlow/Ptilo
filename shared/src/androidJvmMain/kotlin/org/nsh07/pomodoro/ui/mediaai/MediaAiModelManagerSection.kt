package org.nsh07.pomodoro.ui.mediaai

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.mediaai.models.DownloadableModel
import org.ptilo.mediaai.models.download.ModelDownloadManager
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.delete
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.stop

/**
 * 「设置 → 翻译与 AI」中的 MediaAI 端侧模型管理面板（桌面与 360dp 手机窄屏自适应）。
 * 支持查看所有模型状态、磁盘占用、切换 GitHub 加速镜像，以及一键下载 / 取消 / 删除。
 */
@Composable
fun MediaAiModelManagerCard(
    modelStates: Map<String, MediaAiModelItemState>,
    githubProxyPrefix: String,
    onSelectGithubProxy: (String) -> Unit,
    onDownload: (DownloadableModel) -> Unit,
    onCancel: (String) -> Unit,
    onDelete: (DownloadableModel) -> Unit,
    modifier: Modifier = Modifier
) {
    val allModels = remember { ModelDownloadManager.allCatalogModels }
    val installedCount = allModels.count { modelStates[it.id]?.isReady == true }
    val totalInstalledBytes = allModels.sumOf { modelStates[it.id]?.installedSizeBytes ?: 0L }

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "MediaAI 端侧离线模型 ($installedCount/${allModels.size})",
                        style = typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (totalInstalledBytes > 0L) {
                            "已占用本地空间 ${formatMediaAiBytes(totalInstalledBytes)} · 缺失时在 AI 工坊自动引导下载"
                        } else {
                            "按需下载端侧模型，支持离线抠图、补帧与漫画汉化"
                        },
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // GitHub 下载加速线路
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "模型下载加速线路",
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
                            label = { Text(label, style = typography.labelSmall) },
                            shape = CircleShape
                        )
                    }
                }
            }

            // 模型列表
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                allModels.forEach { model ->
                    val state = modelStates[model.id] ?: MediaAiModelItemState(
                        model = model,
                        phase = if (model.downloadUrl == null) {
                            MediaAiModelPhase.BUNDLED_UNAVAILABLE
                        } else {
                            MediaAiModelPhase.NOT_INSTALLED
                        }
                    )
                    MediaAiModelManagerRow(
                        state = state,
                        onDownload = { onDownload(model) },
                        onCancel = { onCancel(model.id) },
                        onDelete = { onDelete(model) }
                    )
                }
            }
        }
    }
}

@Composable
private fun MediaAiModelManagerRow(
    state: MediaAiModelItemState,
    onDownload: () -> Unit,
    onCancel: () -> Unit,
    onDelete: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colorScheme.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth()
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = state.model.displayName,
                            style = typography.labelLarge,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Surface(shape = CircleShape, color = colorScheme.surfaceContainerHighest) {
                            Text(
                                text = state.model.sizeLabel,
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Text(
                        text = state.model.description,
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                when (state.phase) {
                    MediaAiModelPhase.READY -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(shape = CircleShape, color = colorScheme.primaryContainer) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Icon(
                                        painterResource(Res.drawable.check),
                                        contentDescription = null,
                                        tint = colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Text(
                                        text = "已就绪",
                                        style = typography.labelSmall,
                                        color = colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                            if (state.model.downloadUrl != null) {
                                IconButton(
                                    onClick = onDelete,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        painterResource(Res.drawable.delete),
                                        contentDescription = "删除模型",
                                        tint = colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    MediaAiModelPhase.DOWNLOADING, MediaAiModelPhase.EXTRACTING -> {
                        FilledTonalIconButton(
                            onClick = onCancel,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                painterResource(Res.drawable.stop),
                                contentDescription = "取消下载",
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }

                    MediaAiModelPhase.BUNDLED_UNAVAILABLE -> {
                        Surface(shape = CircleShape, color = colorScheme.surfaceContainerHighest) {
                            Text(
                                text = "随包内置",
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    MediaAiModelPhase.NOT_INSTALLED, MediaAiModelPhase.FAILED -> {
                        FilledTonalButton(
                            onClick = onDownload,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                painterResource(Res.drawable.download),
                                contentDescription = null,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (state.phase == MediaAiModelPhase.FAILED) "重试" else "下载",
                                style = typography.labelSmall
                            )
                        }
                    }
                }
            }

            if (state.isBusy) {
                if (state.totalBytes > 0L && state.phase == MediaAiModelPhase.DOWNLOADING) {
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                val speed = formatMediaAiSpeed(state.speedBytesPerSec)
                val info = if (state.phase == MediaAiModelPhase.EXTRACTING) {
                    "正在解压并校验模型..."
                } else if (state.totalBytes > 0L) {
                    "${formatMediaAiBytes(state.bytesRead)} / ${formatMediaAiBytes(state.totalBytes)}" +
                        if (speed.isNotBlank()) " · $speed" else ""
                } else {
                    "正在请求下载..."
                }
                Text(
                    text = info,
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (state.phase == MediaAiModelPhase.FAILED && !state.errorMessage.isNullOrBlank()) {
                Text(
                    text = state.errorMessage,
                    style = typography.labelSmall,
                    color = colorScheme.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Preview
@Composable
private fun PreviewMediaAiModelManagerCardCompact() {
    TomatoTheme(darkTheme = true) {
        Box(modifier = Modifier.width(360.dp).padding(12.dp)) {
            MediaAiModelManagerCard(
                modelStates = emptyMap(),
                githubProxyPrefix = "",
                onSelectGithubProxy = {},
                onDownload = {},
                onCancel = {},
                onDelete = {}
            )
        }
    }
}
