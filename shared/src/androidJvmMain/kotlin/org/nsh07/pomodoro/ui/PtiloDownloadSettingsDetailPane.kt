package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.data.TopicShape
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.selection.PtiloSelectionContainer
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.PANE_MAX_WIDTH
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.defaultPlatformFileSystem
import org.ptilo.core.domain.download.DownloadNaming
import org.ptilo.core.domain.download.OverwritePolicy
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.bookmark
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.mobile_text

private enum class DownloadSettingsPage(val label: String) {
    BASIC_AND_NAMING("基础与命名"),
    RULES_AND_AUTO("分流与自动"),
    CUSTOM_PATHS("独立路径")
}

private data class DownloadToggleSpec(
    val title: String,
    val subtitle: String,
    val icon: DrawableResource,
    val shape: TopicShape,
    val checked: Boolean,
    val onCheckedChange: (Boolean) -> Unit
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DownloadSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val s = LocalPtiloStrings.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { DownloadSettingsPage.entries.size })

    LaunchedEffect(initialJumpItemIndex) {
        val targetPage = when {
            initialJumpItemIndex == null -> return@LaunchedEffect
            initialJumpItemIndex >= 20 -> 2
            initialJumpItemIndex >= 11 -> 1
            else -> 0
        }
        pagerState.animateScrollToPage(targetPage)
    }

    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(s.catDownloadTitle, fontFamily = LocalAppFonts.current.topBarTitle)
                    },
                    navigationIcon = {
                        if (onBack != null) {
                            PtiloDisableSelection {
                                FilledTonalIconButton(
                                    onClick = onBack,
                                    shapes = IconButtonDefaults.shapes(),
                                    modifier = Modifier.padding(start = 8.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
                                }
                            }
                        }
                    },
                    colors = detailPaneTopBarColors
                )
            },
            containerColor = detailPaneTopBarColors.containerColor,
            modifier = Modifier.widthIn(max = PANE_MAX_WIDTH).fillMaxSize()
        ) { innerPadding ->
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = innerPadding.calculateTopPadding())
                    .padding(horizontal = 16.dp)
            ) {
                DownloadLivePreviewStage(settings = settings)

                PtiloDisableSelection {
                    PtiloConnectedTabGroup(
                        items = DownloadSettingsPage.entries,
                        selectedItem = DownloadSettingsPage.entries[pagerState.currentPage],
                        label = { it.label },
                        onSelect = { target ->
                            scope.launch { pagerState.animateScrollToPage(target.ordinal) }
                        },
                        fillWidth = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { pageIndex ->
                    when (DownloadSettingsPage.entries[pageIndex]) {
                        DownloadSettingsPage.BASIC_AND_NAMING -> DownloadBasicAndNamingPage(
                            settings = settings,
                            bottomPadding = bottomPadding,
                            onUpdateSettings = onUpdateSettings
                        )

                        DownloadSettingsPage.RULES_AND_AUTO -> DownloadRulesAndAutoPage(
                            settings = settings,
                            bottomPadding = bottomPadding,
                            onUpdateSettings = onUpdateSettings
                        )

                        DownloadSettingsPage.CUSTOM_PATHS -> DownloadCustomPathsPage(
                            settings = settings,
                            bottomPadding = bottomPadding,
                            onUpdateSettings = onUpdateSettings
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadLivePreviewStage(settings: PtiloSettings) {
    val ugoiraLabel = when (settings.ugoiraSaveFormat) {
        1 -> "GIF"
        2 -> "WebP"
        else -> "ZIP"
    }
    val previewName = remember(
        settings.fileNameTemplate, settings.downloadPageIndexFrom1, settings.downloadPadPageNumber
    ) {
        DownloadNaming.renderIllustPath(
            template = settings.fileNameTemplate,
            id = 123456,
            title = "示例作品",
            pageIndex = 0,
            totalPages = 3,
            ext = "jpg",
            authorName = "示例画师",
            pageIndexFrom1 = settings.downloadPageIndexFrom1,
            padPageNumber = settings.downloadPadPageNumber
        )
    }
    val subFolderPreview = buildString {
        if (settings.r18DivideSave) append("R-18/")
        if (settings.AIDivideSave) append("AI/")
        if (settings.saveForSeparateAuthorStatus != 0) append("示例画师_98765/")
        append(previewName)
    }

    Surface(
        shape = RoundedCornerShape(24.dp),
        color = colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "实时归档路径预览",
                    style = typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.primary
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(shape = CircleShape, color = colorScheme.primaryContainer) {
                        Text(
                            text = "${settings.downloadConcurrentTasks} 线程",
                            style = typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                    Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                        Text(
                            text = "动图 · $ugoiraLabel",
                            style = typography.labelSmall,
                            color = colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
            }
            Surface(shape = RoundedCornerShape(14.dp), color = colorScheme.surfaceContainer) {
                PtiloSelectionContainer {
                    Text(
                        text = subFolderPreview,
                        style = typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun DownloadBasicAndNamingPage(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val s = LocalPtiloStrings.current
    val defaultDirHint = remember { defaultPlatformFileSystem().defaultDownloadsDir() }
    val chinese = s.languageCode.startsWith("zh")

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "dl-concurrency-ugoira") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text("并发与动图格式", style = typography.labelLarge, color = colorScheme.primary)
                    CompactSliderControl(
                        label = s.concurrentTasksLabel,
                        valueText = "${settings.downloadConcurrentTasks} ${s.threadsUnit}",
                        value = settings.downloadConcurrentTasks.toFloat(),
                        valueRange = 1f..8f,
                        steps = 6,
                        onValueChange = {
                            onUpdateSettings(settings.copy(download = settings.download.copy(downloadConcurrentTasks = it.roundToInt())))
                        }
                    )
                    Text("动图默认打包/转码格式", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    val formats = listOf("ZIP 原始帧" to 0, "GIF 动图" to 1, "WebP 动图" to 2)
                    PtiloConnectedTabGroup(
                        items = formats,
                        selectedItem = formats.firstOrNull { it.second == settings.ugoiraSaveFormat } ?: formats.first(),
                        label = { it.first },
                        onSelect = { (_, value) ->
                            onUpdateSettings(
                                settings.copy(
                                    download = settings.download.copy(ugoiraSaveFormat = value),
                                    shaftNative = settings.shaftNative.copy(ugoiraSaveFormat = value)
                                )
                            )
                        },
                        fillWidth = true,
                        compact = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item(key = "dl-dir-and-template") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text("默认目录与命名模板", style = typography.labelLarge, color = colorScheme.primary)
                    OutlinedTextField(
                        value = settings.desktopDownloadDir,
                        onValueChange = { onUpdateSettings(settings.copy(download = settings.download.copy(desktopDownloadDir = it))) },
                        label = { Text("保存基础目录（留空为默认）") },
                        placeholder = { Text(defaultDirHint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingIcon = if (settings.desktopDownloadDir.isNotBlank()) {
                            {
                                IconButton(onClick = {
                                    onUpdateSettings(settings.copy(download = settings.download.copy(desktopDownloadDir = "")))
                                }) {
                                    Icon(painterResource(Res.drawable.clear), "恢复默认目录")
                                }
                            }
                        } else null,
                        singleLine = true,
                        shape = shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = settings.fileNameTemplate,
                        onValueChange = { onUpdateSettings(settings.copy(download = settings.download.copy(fileNameTemplate = it))) },
                        label = { Text(s.fileTemplateLabel) },
                        singleLine = true,
                        shape = shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "变量：{id} {title} {page} {author} {ext} · 条件块 [?p>1:_p{page}] · 补零 {page:000}",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    Text(if (chinese) "插画文件同名时" else "Existing illustration files", style = typography.bodyMedium)
                    PtiloConnectedTabGroup(
                        items = OverwritePolicy.entries,
                        selectedItem = settings.downloadOverwritePolicy,
                        label = { policy ->
                            when (policy) {
                                OverwritePolicy.Skip -> if (chinese) "跳过" else "Skip"
                                OverwritePolicy.Replace -> if (chinese) "覆盖" else "Replace"
                                OverwritePolicy.Rename -> if (chinese) "另存" else "Rename"
                            }
                        },
                        onSelect = { policy ->
                            onUpdateSettings(settings.copy(download = settings.download.copy(downloadOverwritePolicy = policy)))
                        },
                        fillWidth = true,
                        compact = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item(key = "dl-page-number-toggles") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ExpressiveBentoToggleCard(
                    checked = settings.downloadPageIndexFrom1,
                    icon = Res.drawable.grid_view,
                    title = if (chinese) "页码从 1 开始" else "Number from 1",
                    subtitle = "p0 → p1",
                    badgeShape = TopicShape.COOKIE_9_SIDED,
                    onCheckedChange = { onUpdateSettings(settings.copy(download = settings.download.copy(downloadPageIndexFrom1 = it))) },
                    modifier = Modifier.weight(1f)
                )
                ExpressiveBentoToggleCard(
                    checked = settings.downloadPadPageNumber,
                    icon = Res.drawable.grid_view,
                    title = if (chinese) "页码补零" else "Pad numbers",
                    subtitle = "p1 → p01",
                    badgeShape = TopicShape.ARCH,
                    onCheckedChange = { onUpdateSettings(settings.copy(download = settings.download.copy(downloadPadPageNumber = it))) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DownloadRulesAndAutoPage(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val specs = listOf(
        DownloadToggleSpec("R-18 分目录保存", "归档至 R-18 文件夹", Res.drawable.folder, TopicShape.COOKIE_7_SIDED, settings.r18DivideSave) {
            onUpdateSettings(settings.copy(download = settings.download.copy(r18DivideSave = it)))
        },
        DownloadToggleSpec("AI 作品分目录", "归档至 AI 子文件夹", Res.drawable.bolt, TopicShape.SOFT_BURST, settings.AIDivideSave) {
            onUpdateSettings(settings.copy(download = settings.download.copy(AIDivideSave = it)))
        },
        DownloadToggleSpec("按作者建文件夹", "作者名_ID 独立归档", Res.drawable.folder, TopicShape.ARCH, settings.saveForSeparateAuthorStatus != 0) {
            onUpdateSettings(settings.copy(download = settings.download.copy(saveForSeparateAuthorStatus = if (it) 1 else 0)))
        },
        DownloadToggleSpec("直接下载全图", "多图自动下载全部页", Res.drawable.grid_view, TopicShape.CLOVER_4_LEAF, settings.directDownloadAllImage) {
            onUpdateSettings(settings.copy(download = settings.download.copy(directDownloadAllImage = it)))
        },
        DownloadToggleSpec("下载自动点赞", "保存成功后自动点赞", Res.drawable.favorite, TopicShape.FLOWER, settings.autoPostLikeWhenDownload) {
            onUpdateSettings(settings.copy(download = settings.download.copy(autoPostLikeWhenDownload = it)))
        },
        DownloadToggleSpec("收藏自动下载", "点击收藏时触发下载", Res.drawable.bookmark, TopicShape.SUNNY, settings.autoDownloadAfterStar) {
            onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(autoDownloadAfterStar = it)))
        },
        DownloadToggleSpec("写入 EXIF 标签", "标签与作者写入元数据", Res.drawable.check, TopicShape.COOKIE_9_SIDED, settings.writeTagsToImageExif) {
            onUpdateSettings(settings.copy(download = settings.download.copy(writeTagsToImageExif = it)))
        },
        DownloadToggleSpec("自动导出简介", "插画与漫画导出 TXT", Res.drawable.mobile_text, TopicShape.CLOVER_8_LEAF, settings.autoExportIllustCaption) {
            onUpdateSettings(settings.copy(download = settings.download.copy(autoExportIllustCaption = it)))
        }
    )

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        specs.chunked(2).forEachIndexed { idx, pair ->
            item(key = "dl-rule-row-$idx") {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    pair.forEach { spec ->
                        ExpressiveBentoToggleCard(
                            checked = spec.checked,
                            icon = spec.icon,
                            title = spec.title,
                            subtitle = spec.subtitle,
                            badgeShape = spec.shape,
                            onCheckedChange = spec.onCheckedChange,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }

        if (settings.autoExportIllustCaption) {
            item(key = "dl-caption-min-length") {
                Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                        Text("简介导出阈值（就地配置）", style = typography.labelLarge, color = colorScheme.primary)
                        OutlinedTextField(
                            value = settings.autoExportCaptionMinLength.coerceAtLeast(1).toString(),
                            onValueChange = { raw ->
                                val parsed = raw.filter { it.isDigit() }.toIntOrNull()?.coerceAtLeast(1) ?: 1
                                onUpdateSettings(settings.copy(download = settings.download.copy(autoExportCaptionMinLength = parsed)))
                            },
                            label = { Text("简介最少字数") },
                            singleLine = true,
                            shape = shapes.large,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DownloadCustomPathsPage(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "dl-custom-paths-card") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text("各类型独立保存路径", style = typography.labelLarge, color = colorScheme.primary)
                    Text("覆盖默认路径（留空表示使用默认下载根目录）", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = settings.illustPath,
                        onValueChange = { onUpdateSettings(settings.copy(download = settings.download.copy(illustPath = it))) },
                        label = { Text("插画保存路径（illustPath）") },
                        singleLine = true,
                        shape = shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = settings.novelPath,
                        onValueChange = { onUpdateSettings(settings.copy(download = settings.download.copy(novelPath = it))) },
                        label = { Text("小说保存路径（novelPath）") },
                        singleLine = true,
                        shape = shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = settings.gifResultPath,
                        onValueChange = { onUpdateSettings(settings.copy(download = settings.download.copy(gifResultPath = it))) },
                        label = { Text("动图导出路径 GIF/WebP（gifResultPath）") },
                        singleLine = true,
                        shape = shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = settings.gifZipPath,
                        onValueChange = { onUpdateSettings(settings.copy(download = settings.download.copy(gifZipPath = it))) },
                        label = { Text("动图 ZIP 导出路径（gifZipPath）") },
                        singleLine = true,
                        shape = shapes.large,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}
