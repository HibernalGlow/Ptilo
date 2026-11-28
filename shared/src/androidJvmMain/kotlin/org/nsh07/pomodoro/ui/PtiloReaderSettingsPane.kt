package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.data.TopicShape
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.PANE_MAX_WIDTH
import org.ptilo.core.domain.FullscreenImageViewerMode
import org.ptilo.core.domain.ImageReaderMode
import org.ptilo.core.domain.PtiloSettings
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.bookmark

private enum class ReaderSettingsPage(val label: String) {
    IMAGE_AND_COMIC("多图与漫画"),
    NOVEL("小说阅读器")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ReaderSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { ReaderSettingsPage.entries.size })

    LaunchedEffect(initialJumpItemIndex) {
        val targetPage = when {
            initialJumpItemIndex == null -> return@LaunchedEffect
            initialJumpItemIndex >= 4 -> 1
            else -> 0
        }
        pagerState.animateScrollToPage(targetPage)
    }

    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text("阅读器与操作", fontFamily = LocalAppFonts.current.topBarTitle)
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
                ReaderLivePreviewStage(settings = settings)

                PtiloDisableSelection {
                    PtiloConnectedTabGroup(
                        items = ReaderSettingsPage.entries,
                        selectedItem = ReaderSettingsPage.entries[pagerState.currentPage],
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
                    when (ReaderSettingsPage.entries[pageIndex]) {
                        ReaderSettingsPage.IMAGE_AND_COMIC -> ImageAndComicReaderPage(
                            settings = settings,
                            bottomPadding = bottomPadding,
                            onUpdateSettings = onUpdateSettings
                        )

                        ReaderSettingsPage.NOVEL -> NovelReaderPage(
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

@Composable
private fun ImageAndComicReaderPage(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "default-viewer-mode") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                    Text("点开图片默认阅读器", style = typography.labelLarge, color = colorScheme.primary)
                    Text(
                        "控制点击大图时默认进入原生查看器还是 Shaft 漫画阅读器 V3（阅读器内随时可一键切换）",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    PtiloConnectedTabGroup(
                        items = FullscreenImageViewerMode.entries,
                        selectedItem = settings.ptiloExtensions.defaultImageViewerMode,
                        label = { mode ->
                            when (mode) {
                                FullscreenImageViewerMode.NATIVE -> "原生查看器"
                                FullscreenImageViewerMode.COMIC_V3 -> "漫画 V3"
                                FullscreenImageViewerMode.AUTO_COMIC_FOR_MULTI_PAGE -> "多图自动 V3"
                            }
                        },
                        onSelect = { mode ->
                            onUpdateSettings(
                                settings.copy(
                                    ptiloExtensions = settings.ptiloExtensions.copy(defaultImageViewerMode = mode)
                                )
                            )
                        },
                        fillWidth = true,
                        wrapWhenNarrow = true,
                        itemModifier = { mode -> Modifier.testTag("default_viewer_mode_${mode.name.lowercase()}") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item(key = "multi-image-mode") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                    Text("多图查看方式", style = typography.labelLarge, color = colorScheme.primary)
                    Text(
                        "控制作品详情与画廊中的多图浏览引擎与排版方式",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    val readerModes = listOf(ImageReaderMode.PAGED, ImageReaderMode.ADAPTIVE)
                    PtiloConnectedTabGroup(
                        items = readerModes,
                        selectedItem = settings.ptiloExtensions.imageReaderMode,
                        label = { mode ->
                            when (mode) {
                                ImageReaderMode.PAGED -> "分页浏览"
                                ImageReaderMode.ADAPTIVE -> "自适应多图"
                                ImageReaderMode.ENGINE -> "引擎布局"
                            }
                        },
                        onSelect = { mode ->
                            onUpdateSettings(
                                settings.copy(
                                    ptiloExtensions = settings.ptiloExtensions.copy(imageReaderMode = mode)
                                )
                            )
                        },
                        fillWidth = true,
                        wrapWhenNarrow = true,
                        itemModifier = { mode -> Modifier.testTag("reader_mode_${mode.name.lowercase()}") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item(key = "reading-direction") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                    Text("翻页阅读方向", style = typography.labelLarge, color = colorScheme.primary)
                    Text(
                        "左开适合常规图集，右开适合日漫阅读习惯",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    val directions = listOf(1 to "左开（LTR）", 2 to "右开（RTL）")
                    PtiloConnectedTabGroup(
                        items = directions.map { it.first },
                        selectedItem = settings.ptiloExtensions.readerReadingDirection,
                        label = { value -> directions.firstOrNull { it.first == value }?.second ?: "" },
                        onSelect = { value ->
                            onUpdateSettings(
                                settings.copy(
                                    ptiloExtensions = settings.ptiloExtensions.copy(readerReadingDirection = value)
                                )
                            )
                        },
                        fillWidth = true,
                        wrapWhenNarrow = true,
                        itemModifier = { value -> Modifier.testTag("reader_direction_$value") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun NovelReaderPage(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "novel-typography-sliders") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text("小说排版参数（拖动实时预览）", style = typography.labelLarge, color = colorScheme.primary)
                    CompactSliderControl(
                        label = "小说正文字号",
                        valueText = "${settings.novelFontSize.coerceIn(12, 32)} sp",
                        value = settings.novelFontSize.coerceIn(12, 32).toFloat(),
                        valueRange = 12f..32f,
                        onValueChange = {
                            onUpdateSettings(settings.copy(novelReader = settings.novelReader.copy(novelFontSize = it.roundToInt())))
                        }
                    )
                    CompactSliderControl(
                        label = "小说行距倍数",
                        valueText = "${"%.1f".format(settings.novelLineSpacing.coerceIn(1.2f, 2.4f))}×",
                        value = settings.novelLineSpacing.coerceIn(1.2f, 2.4f),
                        valueRange = 1.2f..2.4f,
                        onValueChange = {
                            val snapped = (it * 10f).roundToInt() / 10f
                            onUpdateSettings(settings.copy(novelReader = settings.novelReader.copy(novelLineSpacing = snapped)))
                        }
                    )
                }
            }
        }

        item(key = "novel-export-format") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                    Text("小说默认导出格式", style = typography.labelLarge, color = colorScheme.primary)
                    Text(
                        "在小说阅读器内一键导出时默认使用的文件格式",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    val formats = listOf("" to "每次询问", "txt" to "TXT", "md" to "Markdown", "epub" to "EPUB")
                    PtiloConnectedTabGroup(
                        items = formats.map { it.first },
                        selectedItem = formats.firstOrNull {
                            settings.defaultNovelExportFormat.equals(it.first, ignoreCase = true)
                        }?.first ?: "",
                        label = { code -> formats.first { it.first == code }.second },
                        onSelect = { code ->
                            onUpdateSettings(
                                settings.copy(
                                    novelReader = settings.novelReader.copy(defaultNovelExportFormat = code),
                                    shaftNative = settings.shaftNative.copy(defaultNovelExportFormat = code)
                                )
                            )
                        },
                        fillWidth = true,
                        wrapWhenNarrow = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        item(key = "novel-toggles") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ExpressiveBentoToggleCard(
                    checked = settings.novelListDirectToReader,
                    icon = Res.drawable.bolt,
                    title = "列表直达阅读器",
                    subtitle = "跳过简介直接看正文",
                    badgeShape = TopicShape.SOFT_BURST,
                    onCheckedChange = {
                        onUpdateSettings(settings.copy(novelReader = settings.novelReader.copy(novelListDirectToReader = it)))
                    },
                    modifier = Modifier.weight(1f)
                )
                ExpressiveBentoToggleCard(
                    checked = settings.showNovelCardTags,
                    icon = Res.drawable.bookmark,
                    title = "小说卡片标签",
                    subtitle = "信息流展示作品标签",
                    badgeShape = TopicShape.CLOVER_4_LEAF,
                    onCheckedChange = {
                        onUpdateSettings(settings.copy(novelReader = settings.novelReader.copy(showNovelCardTags = it)))
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}
