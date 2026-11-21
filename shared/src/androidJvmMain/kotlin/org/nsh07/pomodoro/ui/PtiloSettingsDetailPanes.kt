package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.settingsScreen.components.ColorSchemePickerListItem
import org.nsh07.pomodoro.ui.settingsScreen.components.LicenseBottomSheet
import org.nsh07.pomodoro.ui.settingsScreen.components.SliderListItem
import org.nsh07.pomodoro.ui.settingsScreen.components.ThemePickerListItem
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.CustomColors.switchColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.PANE_MAX_WIDTH
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.topListItemShape
import org.ptilo.core.domain.withDockProfile
import org.ptilo.core.domain.CardAspectMode
import org.ptilo.core.domain.CardInfoStyle
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.download.DownloadNaming

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.contrast
import tomato.shared.generated.resources.favorite
import tomato.shared.generated.resources.folder
import tomato.shared.generated.resources.gavel
import tomato.shared.generated.resources.github
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.grid_view
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.language
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.restore
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.view_day

// DetailPaneScaffold 与 ExpressiveSwitchItem 已迁入 shared/commonMain/PtiloSettingsComponents.kt 供全端复用。

@Composable
internal fun AppearanceSettingsDetailPane(
    settings: PtiloSettings,
    appLanguage: String,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onLanguageChange: (String) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenDockCustomize: () -> Unit,
    onOpenCardCustomize: () -> Unit = {}
) {
    val s = LocalPtiloStrings.current
    val dockProfile = settings.activeDockProfile
    fun updateDockVisibility(tab: PtiloTab, visible: Boolean) {
        onUpdateSettings(settings.withDockProfile(ptiloDockPlatform, dockProfile.withTabVisibility(tab, visible)))
    }
    val jumpSections = remember {
        listOf(
            SettingJumpSection("导航与详情布局", 0, Res.drawable.menu),
            SettingJumpSection("形状与交互", 4, Res.drawable.palette),
            SettingJumpSection("独立入口与顶栏", 10, Res.drawable.view_day),
            SettingJumpSection("精细画框与卡片", 24, Res.drawable.grid_view)
        )
    }
    DetailPaneScaffold(
        title = s.catAppearanceTitle,
        subtitle = s.appearancePaneSub,
        bottomPadding = bottomPadding,
        onBack = onBack,
        sections = jumpSections,
        initialJumpItemIndex = initialJumpItemIndex
    ) {
        item {
            SegmentedListItem(
                onClick = onOpenDockCustomize,
                leadingContent = { Icon(painterResource(Res.drawable.menu), contentDescription = null) },
                content = { Text("自定义 Dock 与 Tab 顺序") },
                supportingContent = {
                    Text("${ptiloDockPlatform.label} · ${dockProfile.style.displayName} · 启动页与 Tab 排序")
                },
                trailingContent = { Text("配置 >", color = colorScheme.primary, style = typography.labelMedium) },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 3)
            )
        }
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.view_day), contentDescription = null) },
                content = { Text("作品详情默认展开方式") },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Text("支持左右侧栏停靠、悬浮居中弹窗与底部圆顶展开，也可在详情页顶栏随时切换")
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            DetailPresentationStyle.entries.forEachIndexed { idx, style ->
                                SegmentedButton(
                                    selected = settings.detailPresentationStyle == style,
                                    onClick = { onUpdateSettings(settings.copy(
                                        artworkDetail = settings.artworkDetail.copy(detailPresentationStyle = style),
                                    )) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = DetailPresentationStyle.entries.size),
                                    label = { Text(style.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                        HideSingleArtworkTabSetting(
                            checked = settings.hideSingleArtworkTab,
                            onCheckedChange = { onUpdateSettings(settings.copy(
                                artworkDetail = settings.artworkDetail.copy(hideSingleArtworkTab = it),
                            )) }
                        )
                        if (settings.detailPresentationStyle == DetailPresentationStyle.SIDE_PANEL) {
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                DetailSidebarSide.entries.forEachIndexed { idx, side ->
                                    SegmentedButton(
                                        selected = settings.detailSidebarSide == side,
                                        onClick = { onUpdateSettings(settings.copy(
                                            artworkDetail = settings.artworkDetail.copy(detailSidebarSide = side),
                                        )) },
                                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = DetailSidebarSide.entries.size),
                                        label = { Text(side.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                    )
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("固定侧栏（Pin）", style = typography.bodyMedium)
                                    Text(
                                        if (settings.detailSidebarPinned) {
                                            "开启时详情栏停靠在主内容旁；关闭后以悬浮侧栏覆盖显示，不会挤占或重排底层界面"
                                        } else {
                                            "当前为悬浮侧栏模式：在左右侧弹出覆盖主界面，点击空白处关闭，不影响底层排版"
                                        },
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                Switch(
                                    checked = settings.detailSidebarPinned,
                                    onCheckedChange = {
                                        onUpdateSettings(settings.copy(artworkDetail = settings.artworkDetail.copy(detailSidebarPinned = it)))
                                    }
                                )
                            }
                            var sidebarWidthDraft by remember(settings.detailSidebarWidthDp) {
                                mutableFloatStateOf(
                                    settings.detailSidebarWidthDp.coerceIn(
                                        DETAIL_SIDEBAR_MIN_WIDTH_DP,
                                        DETAIL_SIDEBAR_MAX_WIDTH_DP
                                    ).toFloat()
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("侧栏宽度", style = typography.bodyMedium)
                                Slider(
                                    value = sidebarWidthDraft,
                                    onValueChange = { sidebarWidthDraft = it },
                                    valueRange = DETAIL_SIDEBAR_MIN_WIDTH_DP.toFloat()..DETAIL_SIDEBAR_MAX_WIDTH_DP.toFloat(),
                                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                                    onValueChangeFinished = {
                                        onUpdateSettings(settings.copy(
                                            artworkDetail = settings.artworkDetail.copy(
                                                detailSidebarWidthDp = sidebarWidthDraft.roundToInt(),
                                            ),
                                        ))
                                    }
                                )
                                Text("${sidebarWidthDraft.roundToInt()}dp", style = typography.labelMedium)
                            }
                            if (settings.detailSidebarPinned) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("未选中作品时显示占位面板", style = typography.bodyMedium)
                                        Text(
                                            "点击作品前也保留侧栏区域，避免内容宽度跳变；拖拽面板内侧边缘可调宽，轻点握把即可收起",
                                            style = typography.bodySmall,
                                            color = colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Switch(
                                        checked = settings.detailSidebarPlaceholderEnabled,
                                        onCheckedChange = {
                                            onUpdateSettings(settings.copy(
                                                artworkDetail = settings.artworkDetail.copy(
                                                    detailSidebarPlaceholderEnabled = it,
                                                ),
                                            ))
                                        }
                                    )
                                }
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 3)
            )
        }
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.language), contentDescription = null) },
                content = { Text(s.languageTitle) },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        Text(s.languageDesc)
                        val langs = listOf("zh" to "简体中文", "en" to "English", "ja" to "日本語")
                        SingleChoiceSegmentedButtonRow {
                            langs.forEachIndexed { idx, (code, label) ->
                                SegmentedButton(
                                    selected = appLanguage.equals(code, ignoreCase = true),
                                    onClick = { onLanguageChange(code) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = langs.size),
                                    label = { Text(label) }
                                )
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(2, 3)
            )
        }

        expressiveShapeSystemSection(
            settings = settings,
            onUpdateSettings = onUpdateSettings
        )

        item { Spacer(Modifier.height(16.dp)) }
        item {
            Text(
                "${ptiloDockPlatform.label} Dock 入口",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = dockProfile.showsTab(PtiloTab.SEARCH),
                icon = Res.drawable.menu,
                title = "将「搜索」作为独立 Dock 入口",
                description = "关闭时默认在顶部标题栏常驻搜索框；开启后在 Dock 中显示搜索标签",
                index = 0,
                count = 3,
                onCheckedChange = { updateDockVisibility(PtiloTab.SEARCH, it) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = dockProfile.showsTab(PtiloTab.DOWNLOADS),
                icon = Res.drawable.download,
                title = "将「下载」作为独立 Dock 入口",
                description = "默认收起在「我的」页面中，开启后可从 Dock 或侧栏访问",
                index = 1,
                count = 3,
                onCheckedChange = { updateDockVisibility(PtiloTab.DOWNLOADS, it) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = dockProfile.showsTab(PtiloTab.SETTINGS),
                icon = Res.drawable.settings,
                title = "将「设置」作为独立 Dock 入口",
                description = "默认收起在「我的」页面中，开启后可从 Dock 或侧栏访问",
                index = 2,
                count = 3,
                onCheckedChange = { updateDockVisibility(PtiloTab.SETTINGS, it) }
            )
        }

        item { Spacer(Modifier.height(12.dp)) }
        item {
            Text(
                "顶部标题栏自定义",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowLogo,
                icon = Res.drawable.palette,
                title = "顶栏显示应用图标与名称",
                description = "在顶部标题栏左侧展示 Ptilo Expressive 徽标",
                index = 0,
                count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowLogo = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowSearch,
                icon = Res.drawable.info,
                title = "顶栏显示搜索框",
                description = "搜索未作为独立 Tab 时，直接在顶部标题栏提供搜索输入",
                index = 1,
                count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowSearch = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowDownloads,
                icon = Res.drawable.download,
                title = "顶栏显示「下载」小图标",
                description = "在顶栏右侧展示 Expressive 风格下载快捷图标与任务角标",
                index = 2,
                count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowDownloads = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowSettings,
                icon = Res.drawable.settings,
                title = "顶栏显示「设置」小图标",
                description = "在顶栏右侧展示 Expressive 风格设置快捷图标",
                index = 3,
                count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowSettings = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowAccount,
                icon = Res.drawable.bolt,
                title = "顶栏显示账号入口",
                description = "默认收起在「我的」页面中，开启后在顶栏右侧展示快捷账号按钮",
                index = 4,
                count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowAccount = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowHostBadge,
                icon = Res.drawable.globe,
                title = "顶栏显示图床状态徽章",
                description = "在平板/桌面端顶栏展示当前窗口档位与图床镜像状态",
                index = 5,
                count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowHostBadge = it))) }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
        item {
            Text(
                "系统手势与返回交互",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.predictiveBackEnabled,
                icon = Res.drawable.arrow_back,
                title = s.predictiveBackTitle,
                description = s.predictiveBackDesc,
                index = 0,
                count = 2,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(predictiveBackEnabled = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.confirmExitEnabled,
                icon = Res.drawable.info,
                title = s.confirmExitTitle,
                description = s.confirmExitDesc,
                index = 1,
                count = 2,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(confirmExitEnabled = it))) }
            )
        }

        item { Spacer(Modifier.height(16.dp)) }
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "插画卡片显示自定义",
                    style = typography.titleMediumEmphasized,
                    color = colorScheme.primary
                )
                TextButton(onClick = onOpenCardCustomize) {
                    Text("打开卡片预览弹窗")
                }
            }
        }

        // 卡片比例模式 + 信息栏样式
        item {
            SegmentedListItem(
                onClick = {},
                leadingContent = { Icon(painterResource(Res.drawable.grid_view), contentDescription = null) },
                content = { Text("图片裁剪比例与信息样式") },
                supportingContent = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 6.dp)) {
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            CardAspectMode.entries.forEachIndexed { idx, mode ->
                                SegmentedButton(
                                    selected = settings.cardAspectMode == mode,
                                    onClick = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardAspectMode = mode))) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = CardAspectMode.entries.size),
                                    label = { Text(mode.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            CardInfoStyle.entries.forEachIndexed { idx, style ->
                                SegmentedButton(
                                    selected = settings.cardInfoStyle == style,
                                    onClick = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardInfoStyle = style))) },
                                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = CardInfoStyle.entries.size),
                                    label = { Text(style.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(0, 8)
            )
        }
        item {
            SliderListItem(
                value = settings.cardMinWidthDp.toFloat(),
                valueRange = 140f..320f,
                enabled = true,
                label = "卡片最小列宽（密度）",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.grid_view), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardMinWidthDp = it.roundToInt()))) }
            )
        }
        item {
            CardFrameLivePreview(settings = settings)
        }
        item {
            SliderListItem(
                value = settings.cardCornerRadiusDp.toFloat(),
                valueRange = 4f..32f,
                enabled = true,
                label = "画框圆角大小",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.palette), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardCornerRadiusDp = it.roundToInt()))) }
            )
        }
        item {
            SliderListItem(
                value = settings.cardGridSpacingDp.toFloat(),
                valueRange = 4f..24f,
                enabled = true,
                label = "画框网格间距",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.grid_view), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardGridSpacingDp = it.roundToInt()))) }
            )
        }
        item {
            SliderListItem(
                value = settings.cardBorderWidthDp.toFloat(),
                valueRange = 0f..4f,
                enabled = true,
                label = "画框描边宽度",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.contrast), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardBorderWidthDp = it.roundToInt()))) }
            )
        }
        item {
            SliderListItem(
                value = settings.cardElevationDp.toFloat(),
                valueRange = 0f..8f,
                enabled = true,
                label = "画框阴影层级",
                trailingLabel = { "${it.roundToInt()} dp" },
                trailingIcon = { Icon(painterResource(Res.drawable.view_day), null) },
                shape = topListItemShape.copy(topStart = shapes.extraSmall.topStart, topEnd = shapes.extraSmall.topEnd),
                onValueChangeFinished = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardElevationDp = it.roundToInt()))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.cardShowTitle,
                icon = Res.drawable.info,
                title = "显示作品标题",
                description = "在卡片下方栏或底部叠层展示插画标题",
                index = 3,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowTitle = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.cardShowAuthor,
                icon = Res.drawable.menu,
                title = "显示画师名称",
                description = "在卡片副标题展示作者昵称",
                index = 4,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowAuthor = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.cardShowAuthorAvatar,
                icon = Res.drawable.palette,
                title = "显示画师头像",
                description = "在瀑布流图片卡片下方展示作者圆形头像",
                index = 5,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowAuthorAvatar = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.cardShowBookmarks,
                icon = Res.drawable.bolt,
                title = "显示收藏数量",
                description = "展示作品热度与收藏数",
                index = 6,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowBookmarks = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.cardShowBadges,
                icon = Res.drawable.contrast,
                title = "显示左上角角标",
                description = "显示多页 (2P+)、AI、R-18 与系列角标",
                index = 7,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowBadges = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.cardShowQuickDownload,
                icon = Res.drawable.folder,
                title = "显示快捷下载按钮（可选）",
                description = "在卡片收藏按钮旁额外提供一键下载原图按钮；默认关闭",
                index = 8,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(cards = settings.cards.copy(cardShowQuickDownload = it))) }
            )
        }
    }
}


@Composable
internal fun BrowseSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    DetailPaneScaffold(
        title = "浏览与过滤",
        subtitle = "快速回顾、足迹历史、收藏与内容过滤",
        bottomPadding = bottomPadding,
        onBack = onBack
    ) {
        item(key = "quick-review") { org.nsh07.pomodoro.ui.quickreview.QuickReviewSettingsItem() }
        // 第 1 组：浏览足迹、收藏与关注偏好
        item {
            Text(
                text = "足迹、收藏与关注",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.saveViewHistory,
                icon = Res.drawable.restore,
                title = "记录足迹",
                description = "查看作品时保存到历史足迹",
                index = 0, count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(history = settings.history.copy(saveViewHistory = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.showRelatedWhenStar,
                icon = Res.drawable.bolt,
                title = "收藏后自动插入相关推荐",
                description = "在推荐流中收藏作品后，自动将相关作品插入到当前卡片下方并同步更新推荐历史",
                index = 1, count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(showRelatedWhenStar = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.privateStar,
                icon = Res.drawable.favorite,
                title = "默认私密收藏",
                description = "添加收藏时默认使用私密收藏模式",
                index = 2, count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(privateStar = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.deleteStarIllust,
                icon = Res.drawable.clear,
                title = "允许取消收藏",
                description = "再次点击已收藏按钮时取消收藏",
                index = 3, count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(deleteStarIllust = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.autoFollowAfterStar,
                icon = Res.drawable.check,
                title = "收藏后自动关注",
                description = "收藏画作后自动关注该作者",
                index = 4, count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(autoFollowAfterStar = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.privateFollow,
                icon = Res.drawable.contrast,
                title = "默认私密关注",
                description = "关注画师时默认使用私密关注模式",
                index = 5, count = 6,
                onCheckedChange = { onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(privateFollow = it))) }
            )
        }

        item { Spacer(Modifier.height(14.dp)) }

        // 第 2 组：已收藏过滤
        item {
            Text(
                text = "已收藏作品过滤",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.filterRankBookmarked,
                icon = Res.drawable.grid_view,
                title = "榜单过滤已收藏",
                description = "在日榜/周榜/月榜中自动过滤已收藏的作品",
                index = 0, count = 3,
                onCheckedChange = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(filterRankBookmarked = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.filterRecmdBookmarked,
                icon = Res.drawable.bolt,
                title = "推荐流过滤已收藏",
                description = "在首页发现推荐流中自动过滤已收藏的作品",
                index = 1, count = 3,
                onCheckedChange = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(filterRecmdBookmarked = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.searchFilterBookmarked,
                icon = Res.drawable.query_stats,
                title = "搜索过滤已收藏",
                description = "在搜索结果中自动过滤已收藏的作品",
                index = 2, count = 4,
                onCheckedChange = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(searchFilterBookmarked = it))) }
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.autoLoadMoreRecommendations,
                icon = Res.drawable.refresh,
                title = "推荐页自动向下加载",
                description = "滚动接近推荐列表底部时自动加载下一页，并同步更新当前推荐历史批次",
                index = 3, count = 4,
                onCheckedChange = { onUpdateSettings(settings.copy(browsing = settings.browsing.copy(autoLoadMoreRecommendations = it))) }
            )
        }

        item { Spacer(Modifier.height(14.dp)) }

        // 第 3 组：评论过滤与小说长度过滤
        item {
            Text(
                text = "小说与评论过滤",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        item {
            ExpressiveSwitchItem(
                checked = settings.filterComment,
                icon = Res.drawable.gavel,
                title = "过滤垃圾评论",
                description = "自动拦截纯表情、滥发与广告引流评论",
                index = 0, count = 1,
                onCheckedChange = { onUpdateSettings(settings.copy(bookmarks = settings.bookmarks.copy(filterComment = it))) }
            )
        }
        item {
            SegmentedListItem(
                onClick = {},
                colors = listItemColors,
                shapes = segmentedListItemShapes(1, 2),
                content = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        Text("小说过滤规则（0 或留空表示不限）", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = if (settings.novelFilterMinTextLength <= 0) "" else settings.novelFilterMinTextLength.toString(),
                                onValueChange = { onUpdateSettings(settings.copy(
                                    novelReader = settings.novelReader.copy(
                                        novelFilterMinTextLength = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0,
                                    ),
                                )) },
                                label = { Text("最小字数") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = if (settings.novelFilterMaxTextLength <= 0) "" else settings.novelFilterMaxTextLength.toString(),
                                onValueChange = { onUpdateSettings(settings.copy(
                                    novelReader = settings.novelReader.copy(
                                        novelFilterMaxTextLength = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0,
                                    ),
                                )) },
                                label = { Text("最大字数") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = if (settings.novelFilterMaxTagNameLength <= 0) "" else settings.novelFilterMaxTagNameLength.toString(),
                            onValueChange = { onUpdateSettings(settings.copy(
                                novelReader = settings.novelReader.copy(
                                    novelFilterMaxTagNameLength = it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0,
                                ),
                            )) },
                            label = { Text("标签最大长度（过滤引流广告）") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            )
        }
    }
}
