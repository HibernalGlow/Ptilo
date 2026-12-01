package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.data.TopicShape
import org.nsh07.pomodoro.ui.danmaku.danmakuSettingsSection
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.PANE_MAX_WIDTH
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.PtiloSettings
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.style
import tomato.shared.generated.resources.view_day

private enum class AppearanceSettingsPage(val label: String) {
    DETAIL_AND_LANG("详情与语言"),
    THUMBNAIL_BAR("缩略图底栏"),
    DANMAKU("作品弹幕"),
    SHAPES("形状与动效")
}

// DetailPaneScaffold 与 ExpressiveSwitchItem 已迁入 shared/commonMain/PtiloSettingsComponents.kt 供全端复用。

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppearanceSettingsDetailPane(
    settings: PtiloSettings,
    appLanguage: String,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onLanguageChange: (String) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState(pageCount = { AppearanceSettingsPage.entries.size })

    LaunchedEffect(initialJumpItemIndex) {
        val targetPage = when {
            initialJumpItemIndex == null -> return@LaunchedEffect
            initialJumpItemIndex >= 7 -> 3
            initialJumpItemIndex >= 4 -> 2
            initialJumpItemIndex >= 2 -> 1
            else -> 0
        }
        pagerState.animateScrollToPage(targetPage)
    }

    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text("外观与详情", fontFamily = LocalAppFonts.current.topBarTitle)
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
                AppearanceLivePreviewStage(
                    settings = settings,
                    appLanguage = appLanguage
                )

                PtiloDisableSelection {
                    PtiloConnectedTabGroup(
                        items = AppearanceSettingsPage.entries,
                        selectedItem = AppearanceSettingsPage.entries[pagerState.currentPage],
                        label = { it.label },
                        onSelect = { target ->
                            scope.launch { pagerState.animateScrollToPage(target.ordinal) }
                        },
                        fillWidth = true,
                        compact = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { pageIndex ->
                    when (AppearanceSettingsPage.entries[pageIndex]) {
                        AppearanceSettingsPage.DETAIL_AND_LANG -> DetailAndLanguagePage(
                            settings = settings,
                            appLanguage = appLanguage,
                            bottomPadding = bottomPadding,
                            onLanguageChange = onLanguageChange,
                            onUpdateSettings = onUpdateSettings
                        )

                        AppearanceSettingsPage.THUMBNAIL_BAR -> LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(key = "thumbnail-bar-editor") {
                                Surface(
                                    shape = RoundedCornerShape(24.dp),
                                    color = colorScheme.surfaceContainerHigh,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.padding(14.dp)
                                    ) {
                                        Text(
                                            text = "多图缩略图底栏外观与细节",
                                            style = typography.labelLarge,
                                            color = colorScheme.primary
                                        )
                                        PtiloThumbnailBarSettingsEditor(
                                            settings = settings,
                                            onUpdateSettings = onUpdateSettings
                                        )
                                    }
                                }
                            }
                        }

                        AppearanceSettingsPage.DANMAKU -> LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            danmakuSettingsSection(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings
                            )
                        }

                        AppearanceSettingsPage.SHAPES -> LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            expressiveShapeSystemSection(
                                settings = settings,
                                onUpdateSettings = onUpdateSettings
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailAndLanguagePage(
    settings: PtiloSettings,
    appLanguage: String,
    bottomPadding: Dp,
    onLanguageChange: (String) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val s = LocalPtiloStrings.current
    val langs = listOf("zh" to "简体中文", "en" to "English", "ja" to "日本語")

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "detail-style-carousel") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("作品详情展开方式（左右滑动预览）", style = typography.titleSmall, fontWeight = FontWeight.Bold, color = colorScheme.primary)
                DetailStylePeekCarousel(
                    selectedStyle = settings.detailPresentationStyle,
                    onSelectStyle = { style ->
                        onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailPresentationStyle = style)))
                    }
                )
            }
        }

        if (settings.detailPresentationStyle == DetailPresentationStyle.SIDE_PANEL) {
            item(key = "detail-sidebar-controls") {
                Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                        Text("侧栏停靠与宽度", style = typography.labelLarge, color = colorScheme.primary)
                        PtiloDisableSelection {
                            PtiloConnectedTabGroup(
                                items = DetailSidebarSide.entries,
                                selectedItem = settings.detailSidebarSide,
                                label = { it.displayName },
                                onSelect = { side ->
                                    onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailSidebarSide = side)))
                                },
                                fillWidth = true,
                                compact = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        CompactSliderControl(
                            label = "侧栏宽度",
                            valueText = "${settings.detailSidebarWidthDp.coerceIn(DETAIL_SIDEBAR_MIN_WIDTH_DP, DETAIL_SIDEBAR_MAX_WIDTH_DP)} dp",
                            value = settings.detailSidebarWidthDp.coerceIn(DETAIL_SIDEBAR_MIN_WIDTH_DP, DETAIL_SIDEBAR_MAX_WIDTH_DP).toFloat(),
                            valueRange = DETAIL_SIDEBAR_MIN_WIDTH_DP.toFloat()..DETAIL_SIDEBAR_MAX_WIDTH_DP.toFloat(),
                            onValueChange = {
                                onUpdateSettings(
                                    settings.copy(artworkDetail = settings.artworkDetail.copy(detailSidebarWidthDp = it.roundToInt()))
                                )
                            }
                        )
                    }
                }
            }
        }

        item(key = "detail-toggles") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ExpressiveBentoToggleCard(
                    checked = settings.hideSingleArtworkTab,
                    icon = Res.drawable.style,
                    title = "单图隐藏标签栏",
                    subtitle = "仅 1 个作品时更简洁",
                    badgeShape = TopicShape.CLOVER_4_LEAF,
                    onCheckedChange = {
                        onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(hideSingleArtworkTab = it)))
                    },
                    modifier = Modifier.weight(1f)
                )
                if (settings.detailPresentationStyle == DetailPresentationStyle.SIDE_PANEL) {
                    ExpressiveBentoToggleCard(
                        checked = settings.detailSidebarPinned,
                        icon = Res.drawable.view_day,
                        title = "固定侧栏 (Pin)",
                        subtitle = if (settings.detailSidebarPinned) "停靠在主内容旁" else "悬浮覆盖不重排",
                        badgeShape = TopicShape.COOKIE_9_SIDED,
                        onCheckedChange = {
                            onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailSidebarPinned = it)))
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
            }
        }

        item(key = "detail-close-button-toggle") {
            ExpressiveSwitchItem(
                checked = settings.detailHideTopCloseButton,
                icon = Res.drawable.clear,
                title = "隐藏详情页右上角关闭按钮",
                description = "关闭后可用 Esc、返回键或右键菜单关闭详情；开启则常驻显示",
                index = 0,
                count = 1,
                onCheckedChange = {
                    onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailHideTopCloseButton = it)))
                }
            )
        }

        if (settings.detailPresentationStyle == DetailPresentationStyle.SIDE_PANEL && settings.detailSidebarPinned) {
            item(key = "detail-placeholder-toggle") {
                ExpressiveSwitchItem(
                    checked = settings.detailSidebarPlaceholderEnabled,
                    icon = Res.drawable.bolt,
                    title = "未选中作品时显示占位面板",
                    description = "点击作品前也保留侧栏区域，避免内容宽度跳变；拖拽内侧边缘可调宽",
                    index = 0,
                    count = 1,
                    onCheckedChange = {
                        onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailSidebarPlaceholderEnabled = it)))
                    }
                )
            }
        }

        item(key = "language-card") {
            Surface(shape = RoundedCornerShape(24.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                    Text(s.languageTitle, style = typography.labelLarge, color = colorScheme.primary)
                    Text(s.languageDesc, style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                    PtiloDisableSelection {
                        PtiloConnectedTabGroup(
                            items = langs,
                            selectedItem = langs.firstOrNull { appLanguage.equals(it.first, ignoreCase = true) } ?: langs.first(),
                            label = { it.second },
                            onSelect = { onLanguageChange(it.first) },
                            fillWidth = true,
                            compact = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}
