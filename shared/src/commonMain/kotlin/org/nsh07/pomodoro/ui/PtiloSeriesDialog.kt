package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSeriesDetailDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSeriesDetailDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.mobile_text

/**
 * 迁移自 Pixiv-Shaft 的插画/漫画系列（合集）详情弹窗（Material 3 Expressive 规范）：
 * 支持浏览系列简介、作者信息与完整作品网格，并遵循用户的自定义卡片显示配置。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloIllustSeriesDialog(
    seriesId: Long,
    initialTitle: String,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    downloadUseCases: DownloadAndTaskUseCases,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var series by remember(seriesId) { mutableStateOf<IllustSeriesDetailDto?>(null) }
    var loading by remember(seriesId) { mutableStateOf(true) }
    var error by remember(seriesId) { mutableStateOf<String?>(null) }

    LaunchedEffect(seriesId) {
        loading = true
        val res = pixivUseCases.getIllustSeries(seriesId)
        if (res.ok && res.data != null) {
            series = res.data
            PtiloDesktopImageCache.prefetch(res.data!!.illusts.map { it.previewUrl }, settings, maxCount = 16)
        } else {
            error = res.error?.message ?: "获取插画系列失败"
        }
        loading = false
    }

    PtiloExpressiveDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) { entrance ->
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(0.88f).fillMaxHeight(0.86f).then(entrance)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = series?.title?.ifBlank { initialTitle } ?: initialTitle.ifBlank { "插画系列 #$seriesId" },
                            style = typography.titleLargeEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append("系列 #$seriesId")
                                series?.authorName?.takeIf { it.isNotBlank() }?.let { append(" • $it") }
                                series?.let { append(" • 共 ${it.total} 话") }
                            },
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                    }
                }

                series?.caption?.takeIf { it.isNotBlank() }?.let { caption ->
                    Text(caption, style = typography.bodySmall, color = colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }

                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载插画系列" })
                    }
                    error != null -> ExpressiveEmptyCard(
                        title = "加载系列失败",
                        subtitle = error!!,
                        actionLabel = null,
                        onAction = {}
                    )
                    series?.illusts.isNullOrEmpty() -> ExpressiveEmptyCard(
                        title = "该系列暂无公开作品",
                        subtitle = "请稍后重试或切换账号查看。",
                        actionLabel = null,
                        onAction = {}
                    )
                    else -> LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Adaptive(minSize = settings.cardMinWidthDp.coerceIn(140, 320).dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalItemSpacing = 12.dp,
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                        items(series!!.illusts, key = { it.id }) { illust ->
                            PtiloIllustMasonryCard(
                                illust = illust,
                                settings = settings,
                                selected = false,
                                onClick = {
                                    onSelectIllust(illust)
                                    onDismiss()
                                },
                                onDownload = {
                                    scope.launch {
                                        onShowMessage("开始下载 #${illust.id}...")
                                        val res = downloadUseCases.downloadIllustration(illust.id, executeNow = true)
                                        onShowMessage(if (res.ok) "已下载 #${illust.id}" else (res.error?.message ?: "下载失败"))
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * 迁移自 Pixiv-Shaft 的小说系列目录弹窗（Material 3 Expressive 规范）：
 * 支持查看系列总章节、总字数并直接跳转阅读任意章节。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloNovelSeriesDialog(
    seriesId: Long,
    initialTitle: String,
    pixivUseCases: PixivUseCases,
    onOpenNovel: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    var series by remember(seriesId) { mutableStateOf<NovelSeriesDetailDto?>(null) }
    var loading by remember(seriesId) { mutableStateOf(true) }
    var error by remember(seriesId) { mutableStateOf<String?>(null) }

    LaunchedEffect(seriesId) {
        loading = true
        val res = pixivUseCases.getNovelSeries(seriesId)
        if (res.ok && res.data != null) {
            series = res.data
        } else {
            error = res.error?.message ?: "获取小说系列失败"
        }
        loading = false
    }

    PtiloExpressiveDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) { entrance ->
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(0.76f).fillMaxHeight(0.82f).then(entrance)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(22.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = series?.title?.ifBlank { initialTitle } ?: initialTitle.ifBlank { "小说系列 #$seriesId" },
                            style = typography.titleLargeEmphasized,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = buildString {
                                append("系列 #$seriesId")
                                series?.authorName?.takeIf { it.isNotBlank() }?.let { append(" • $it") }
                                series?.let { append(" • 共 ${it.total} 章 • ${it.totalCharacters} 字") }
                            },
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                    }
                }

                series?.caption?.takeIf { it.isNotBlank() }?.let { caption ->
                    Text(caption, style = typography.bodySmall, color = colorScheme.onSurfaceVariant, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }

                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载小说系列" })
                    }
                    error != null -> ExpressiveEmptyCard(
                        title = "加载小说系列失败",
                        subtitle = error!!,
                        actionLabel = null,
                        onAction = {}
                    )
                    series?.novels.isNullOrEmpty() -> ExpressiveEmptyCard(
                        title = "该系列暂无章节",
                        subtitle = "请稍后重试。",
                        actionLabel = null,
                        onAction = {}
                    )
                    else -> LazyColumn(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.weight(1f)) {
                        itemsIndexed(series!!.novels, key = { _, n -> n.id }) { index, novel ->
                            SegmentedListItem(
                                onClick = {
                                    onOpenNovel(novel.id)
                                    onDismiss()
                                },
                                leadingContent = { Icon(painterResource(Res.drawable.mobile_text), contentDescription = null) },
                                content = { Text("${index + 1}. ${novel.title}", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                supportingContent = { Text("${novel.textLength} 字 • 收藏 ${novel.totalBookmarks}") },
                                trailingContent = {
                                    Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                                        Text(
                                            "阅读",
                                            style = typography.labelSmall,
                                            color = colorScheme.onSecondaryContainer,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                },
                                colors = listItemColors,
                                shapes = segmentedListItemShapes(index, series!!.novels.size)
                            )
                        }
                    }
                }
            }
        }
    }
}
