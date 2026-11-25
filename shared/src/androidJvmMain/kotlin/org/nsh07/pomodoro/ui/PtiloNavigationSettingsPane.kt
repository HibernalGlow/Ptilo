package org.nsh07.pomodoro.ui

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.data.TopicShape
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.PANE_MAX_WIDTH
import org.ptilo.core.domain.DockLabelMode
import org.ptilo.core.domain.DockPlatform
import org.ptilo.core.domain.DockProfile
import org.ptilo.core.domain.DockStyle
import org.ptilo.core.domain.GlobalHubAnchor
import org.ptilo.core.domain.GlobalHubMenuLayout
import org.ptilo.core.domain.MobileBubblePlacement
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.SidebarStyle
import org.ptilo.core.domain.TagBubbleWindowMode
import org.ptilo.core.domain.dockProfile
import org.ptilo.core.domain.withDockProfile
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.label
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.view_day

private enum class NavigationSettingsPage(val label: String) {
    DOCK("Dock 与形态"),
    TOP_BAR("顶部标题栏"),
    BUBBLES("第三种气泡"),
    TABS_AND_GESTURES("Tab 与手势")
}

private data class BentoToggleSpec(
    val title: String,
    val subtitle: String,
    val icon: DrawableResource,
    val shape: TopicShape,
    val checked: Boolean,
    val onCheckedChange: (Boolean) -> Unit
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun NavigationSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onUpdateSettings: (PtiloSettings) -> Unit,
    @Suppress("UNUSED_PARAMETER") onOpenDockCustomize: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    var editedPlatform by remember { mutableStateOf(ptiloDockPlatform) }
    val editedProfile = settings.dockProfile(editedPlatform)
    val updateEditedProfile: (DockProfile) -> Unit = { next ->
        onUpdateSettings(settings.withDockProfile(editedPlatform, next))
    }

    val pagerState = rememberPagerState(pageCount = { NavigationSettingsPage.entries.size })
    LaunchedEffect(initialJumpItemIndex) {
        val targetPage = when {
            initialJumpItemIndex == null -> return@LaunchedEffect
            initialJumpItemIndex >= 25 -> 3
            initialJumpItemIndex >= 17 -> 2
            initialJumpItemIndex >= 7 -> 1
            else -> 0
        }
        pagerState.animateScrollToPage(targetPage)
    }

    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "导航与气泡",
                            fontFamily = LocalAppFonts.current.topBarTitle
                        )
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
                NavigationLivePreviewStage(
                    settings = settings,
                    editedPlatform = editedPlatform,
                    editedProfile = editedProfile
                )

                PtiloDisableSelection {
                    PtiloConnectedTabGroup(
                        items = NavigationSettingsPage.entries,
                        selectedItem = NavigationSettingsPage.entries[pagerState.currentPage],
                        label = { it.label },
                        onSelect = { target ->
                            scope.launch { pagerState.animateScrollToPage(target.ordinal) }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.weight(1f).fillMaxWidth()
                ) { pageIndex ->
                    when (NavigationSettingsPage.entries[pageIndex]) {
                        NavigationSettingsPage.DOCK -> DockAndMorphologyPage(
                            settings = settings,
                            editedPlatform = editedPlatform,
                            editedProfile = editedProfile,
                            bottomPadding = bottomPadding,
                            onSelectPlatform = { editedPlatform = it },
                            onUpdateProfile = updateEditedProfile,
                            onUpdateSettings = onUpdateSettings,
                            onResetProfile = {
                                onUpdateSettings(settings.withDockProfile(editedPlatform, editedPlatform.defaultProfile()))
                            }
                        )

                        NavigationSettingsPage.TOP_BAR -> TopBarToggleGridPage(
                            settings = settings,
                            bottomPadding = bottomPadding,
                            onUpdateSettings = onUpdateSettings
                        )

                        NavigationSettingsPage.BUBBLES -> SpecialBubblesPage(
                            settings = settings,
                            bottomPadding = bottomPadding,
                            onUpdateSettings = onUpdateSettings
                        )

                        NavigationSettingsPage.TABS_AND_GESTURES -> TabOrdersAndGesturesPage(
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
private fun DockAndMorphologyPage(
    settings: PtiloSettings,
    editedPlatform: DockPlatform,
    editedProfile: DockProfile,
    bottomPadding: Dp,
    onSelectPlatform: (DockPlatform) -> Unit,
    onUpdateProfile: (DockProfile) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onResetProfile: () -> Unit
) {
    val strings = LocalPtiloStrings.current
    val visibleTabs = remember(editedProfile) { editedProfile.visibleTabs() }
    val orderedTabs = remember(editedProfile) { editedProfile.orderedTabs() }

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "dock-platform") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.weight(1f)) {
                    DockPlatform.entries.forEachIndexed { idx, platform ->
                        SegmentedButton(
                            selected = editedPlatform == platform,
                            onClick = { onSelectPlatform(platform) },
                            shape = SegmentedButtonDefaults.itemShape(idx, DockPlatform.entries.size),
                            label = {
                                Text(
                                    if (platform == ptiloDockPlatform) "${platform.label}（当前）" else platform.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        )
                    }
                }
                TextButton(onClick = onResetProfile) { Text("重置${editedPlatform.label}") }
            }
        }

        item(key = "dock-style-carousel") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Dock 形态（左右滑动预览）", style = typography.titleSmall, fontWeight = FontWeight.Bold, color = colorScheme.primary)
                DockStylePeekCarousel(
                    selectedStyle = editedProfile.style,
                    onSelectStyle = { onUpdateProfile(editedProfile.copy(style = it)) }
                )
            }
        }

        if (editedProfile.style == DockStyle.SIDE_RAIL) {
            item(key = "dock-side-rail-options") {
                Surface(shape = RoundedCornerShape(22.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                        Text("悬浮导航岛样式", style = typography.labelLarge, color = colorScheme.primary)
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            SidebarStyle.entries.forEachIndexed { idx, sStyle ->
                                SegmentedButton(
                                    selected = editedProfile.sidebarStyle == sStyle,
                                    onClick = { onUpdateProfile(editedProfile.copy(sidebarStyle = sStyle)) },
                                    shape = SegmentedButtonDefaults.itemShape(idx, SidebarStyle.entries.size),
                                    label = { Text(sStyle.displayName, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                )
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text("默认展开导航岛文字", style = typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(
                                checked = editedProfile.sidebarExpanded,
                                onCheckedChange = { onUpdateProfile(editedProfile.copy(sidebarExpanded = it)) }
                            )
                        }
                    }
                }
            }
        }

        item(key = "dock-label-and-accent") {
            Surface(shape = RoundedCornerShape(22.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text("标签文字与强调色", style = typography.labelLarge, color = colorScheme.primary)
                    val labelOptions = listOf(
                        DockLabelMode.SELECTED_ONLY to "仅选中",
                        DockLabelMode.ALWAYS to "始终显示",
                        DockLabelMode.ICON_ONLY to "纯图标"
                    )
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        labelOptions.forEachIndexed { idx, (mode, title) ->
                            SegmentedButton(
                                selected = editedProfile.labelMode == mode,
                                onClick = { onUpdateProfile(editedProfile.copy(labelMode = mode)) },
                                shape = SegmentedButtonDefaults.itemShape(idx, labelOptions.size),
                                label = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("使用主题强调色容器", style = typography.bodyMedium, modifier = Modifier.weight(1f))
                        Switch(
                            checked = editedProfile.vibrant,
                            onCheckedChange = { onUpdateProfile(editedProfile.copy(vibrant = it)) }
                        )
                    }
                    if (editedPlatform == DockPlatform.MOBILE) {
                        Text("手机端工作区气泡位置", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            MobileBubblePlacement.entries.forEach { placement ->
                                FilterChip(
                                    selected = editedProfile.mobileBubblePlacement == placement,
                                    onClick = { onUpdateProfile(editedProfile.copy(mobileBubblePlacement = placement)) },
                                    label = { Text(placement.displayName) },
                                    shape = CircleShape
                                )
                            }
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Text("将工作区气泡收进底栏", style = typography.bodyMedium, modifier = Modifier.weight(1f))
                            Switch(
                                checked = editedProfile.workspaceBubblesInBottomDock,
                                onCheckedChange = { onUpdateProfile(editedProfile.copy(workspaceBubblesInBottomDock = it)) }
                            )
                        }
                    }
                }
            }
        }

        item(key = "dock-global-hub") {
            Surface(shape = RoundedCornerShape(22.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(14.dp)) {
                    Text("全局上下文按钮与工作区底栏", style = typography.labelLarge, color = colorScheme.primary)
                    GlobalHubSettingRow(
                        title = "启用全局上下文按钮",
                        subtitle = "按当前页提供快捷操作与工作区入口（与通知和脉搏中枢相互独立）",
                        checked = settings.navigation.globalHubEnabled
                    ) { enabled ->
                        onUpdateSettings(settings.copy(navigation = settings.navigation.copy(globalHubEnabled = enabled)))
                    }
                    if (settings.navigation.globalHubEnabled) {
                        Text("按钮位置", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlobalHubAnchor.entries.forEach { anchor ->
                                FilterChip(
                                    selected = settings.navigation.globalHubAnchor == anchor,
                                    onClick = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(globalHubAnchor = anchor))) },
                                    label = { Text(anchor.displayName) },
                                    shape = CircleShape
                                )
                            }
                        }
                        Text("菜单展开形态", style = typography.labelMedium, color = colorScheme.onSurfaceVariant)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlobalHubMenuLayout.entries.forEach { layout ->
                                FilterChip(
                                    selected = settings.navigation.globalHubMenuLayout == layout,
                                    onClick = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(globalHubMenuLayout = layout))) },
                                    label = { Text(layout.displayName) },
                                    shape = CircleShape
                                )
                            }
                        }
                    }
                    GlobalHubSettingRow(
                        title = "全屏工作区使用 Rhythm 联动底栏",
                        subtitle = "全屏浏览画师/作品工作区时启用连接式弹性分段按钮组",
                        checked = settings.navigation.workspaceRhythmConnectedBarEnabled
                    ) { enabled ->
                        onUpdateSettings(settings.copy(navigation = settings.navigation.copy(workspaceRhythmConnectedBarEnabled = enabled)))
                    }
                }
            }
        }

        item(key = "dock-startup-tab") {
            Surface(shape = RoundedCornerShape(22.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(14.dp)) {
                    Text("启动默认页", style = typography.labelLarge, color = colorScheme.primary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = editedProfile.startupTab == null,
                            onClick = { onUpdateProfile(editedProfile.copy(startupTab = null)) },
                            label = { Text("跟随首项 · ${visibleTabs.first().label(strings)}") },
                            shape = CircleShape
                        )
                        visibleTabs.forEach { tab ->
                            FilterChip(
                                selected = editedProfile.startupTab == tab.name,
                                onClick = { onUpdateProfile(editedProfile.copy(startupTab = tab.name)) },
                                label = { Text(tab.label(strings)) },
                                shape = CircleShape
                            )
                        }
                    }
                }
            }
        }

        item(key = "dock-entries-and-order") {
            Surface(shape = RoundedCornerShape(22.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(14.dp)) {
                    Text("Dock 独立入口与顺序", style = typography.labelLarge, color = colorScheme.primary)
                    orderedTabs.forEachIndexed { index, tab ->
                        val label = tab.label(strings)
                        fun moveTo(target: Int) {
                            val next = orderedTabs.toMutableList().apply { add(target, removeAt(index)) }
                            onUpdateProfile(editedProfile.copy(tabOrder = next.map { it.name }))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, style = typography.bodyMedium, fontWeight = FontWeight.Medium)
                                if (tab.isRequiredInDock) {
                                    Text("核心入口 · 始终显示", style = typography.labelSmall, color = colorScheme.onSurfaceVariant)
                                }
                            }
                            TextButton(onClick = { moveTo(index - 1) }, enabled = index > 0, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(36.dp)) { Text("↑") }
                            TextButton(onClick = { moveTo(index + 1) }, enabled = index < orderedTabs.lastIndex, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(36.dp)) { Text("↓") }
                            if (!tab.isRequiredInDock) {
                                Switch(
                                    checked = editedProfile.showsTab(tab),
                                    onCheckedChange = { onUpdateProfile(editedProfile.withTabVisibility(tab, it)) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlobalHubSettingRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun TopBarToggleGridPage(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val specs = listOf(
        BentoToggleSpec("跟随上滑收起", "收进底栏右上角", Res.drawable.view_day, TopicShape.ARCH, settings.topBarHideOnScroll) {
            onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarHideOnScroll = it)))
        },
        BentoToggleSpec("应用徽标与名称", "顶栏左侧展示 Logo", Res.drawable.palette, TopicShape.COOKIE_9_SIDED, settings.topBarShowLogo) {
            onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowLogo = it)))
        },
        BentoToggleSpec("顶栏搜索框", "快速全局检索", Res.drawable.query_stats, TopicShape.CLOVER_4_LEAF, settings.topBarShowSearch) {
            onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowSearch = it)))
        },
        BentoToggleSpec("快速回顾图标", "顶栏右侧直达", Res.drawable.refresh, TopicShape.FLOWER, settings.navigation.topBarShowQuickReview) {
            onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowQuickReview = it)))
        },
        BentoToggleSpec("固定同步按钮", "一键触发云端同步", Res.drawable.backup, TopicShape.SUNNY, settings.navigation.topBarShowSync) {
            onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowSync = it)))
        },
        BentoToggleSpec("下载任务图标", "显示快捷图标与角标", Res.drawable.download, TopicShape.GEM, settings.topBarShowDownloads) {
            onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowDownloads = it)))
        },
        BentoToggleSpec("设置快捷图标", "顶栏右侧直达设置", Res.drawable.settings, TopicShape.COOKIE_7_SIDED, settings.topBarShowSettings) {
            onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowSettings = it)))
        },
        BentoToggleSpec("账号快捷入口", "不收进我的页面", Res.drawable.bolt, TopicShape.SOFT_BURST, settings.topBarShowAccount) {
            onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowAccount = it)))
        },
        BentoToggleSpec("图床状态徽章", "平桌展示窗口与镜像", Res.drawable.globe, TopicShape.CLOVER_8_LEAF, settings.topBarShowHostBadge) {
            onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowHostBadge = it)))
        }
    )

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        specs.chunked(2).forEachIndexed { rowIdx, pair ->
            item(key = "topbar-row-$rowIdx") {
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
    }
}

@Composable
private fun SpecialBubblesPage(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val nav = settings.navigation
    val subSpecs = listOf(
        BentoToggleSpec("推荐画师以气泡打开", "点「更多」时挂起展开", Res.drawable.palette, TopicShape.FLOWER, nav.recommendedArtistsInBubble) {
            onUpdateSettings(settings.copy(navigation = nav.copy(recommendedArtistsInBubble = it)))
        },
        BentoToggleSpec("快速回顾以气泡打开", "切回主界面保留批次", Res.drawable.refresh, TopicShape.SUNNY, nav.quickReviewInBubble) {
            onUpdateSettings(settings.copy(navigation = nav.copy(quickReviewInBubble = it)))
        },
        BentoToggleSpec("非 Dock 搜索气泡", "顶栏未收纳搜索挂起", Res.drawable.query_stats, TopicShape.CLOVER_4_LEAF, nav.searchInBubble) {
            onUpdateSettings(settings.copy(navigation = nav.copy(searchInBubble = it)))
        },
        BentoToggleSpec("点击标签以气泡打开", "作品详情等标签跳转挂起", Res.drawable.label, TopicShape.COOKIE_12_SIDED, nav.tagSearchInBubble) {
            onUpdateSettings(settings.copy(navigation = nav.copy(tagSearchInBubble = it)))
        },
        BentoToggleSpec("非 Dock 设置气泡", "随时切回主界面看图", Res.drawable.settings, TopicShape.COOKIE_9_SIDED, nav.settingsInBubble) {
            onUpdateSettings(settings.copy(navigation = nav.copy(settingsInBubble = it)))
        },
        BentoToggleSpec("同类型单实例复用", "避免重复堆叠同类气泡", Res.drawable.check, TopicShape.SOFT_BURST, nav.specialBubbleSingleInstance) {
            onUpdateSettings(settings.copy(navigation = nav.copy(specialBubbleSingleInstance = it)))
        }
    )

    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "bubble-master") {
            ExpressiveSwitchItem(
                checked = nav.specialPanelBubblesEnabled,
                icon = Res.drawable.view_day,
                title = "启用第三种气泡（特殊界面）",
                description = "将复杂页面作为独立可挂起气泡打开，保留当前进度并随时切回主信息流",
                index = 0,
                count = 1,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = nav.copy(specialPanelBubblesEnabled = it))) }
            )
        }
        if (nav.specialPanelBubblesEnabled) {
            subSpecs.chunked(2).forEachIndexed { rowIdx, pair ->
                item(key = "bubble-row-$rowIdx") {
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

            if (nav.tagSearchInBubble) {
                item(key = "tag-bubble-mode") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "标签气泡默认形态",
                                    style = typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.primary
                                )
                                Text(
                                    "点击标签弹出气泡时的呈现形态（在「更多」操作菜单中搜索通常保持悬浮）",
                                    style = typography.bodySmall,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                                TagBubbleWindowMode.entries.forEachIndexed { idx, mode ->
                                    SegmentedButton(
                                        selected = nav.tagBubbleWindowMode == mode,
                                        onClick = { onUpdateSettings(settings.copy(navigation = nav.copy(tagBubbleWindowMode = mode))) },
                                        shape = SegmentedButtonDefaults.itemShape(idx, TagBubbleWindowMode.entries.size),
                                        label = { Text(mode.displayName) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabOrdersAndGesturesPage(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val s = LocalPtiloStrings.current
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "gesture-toggles") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                ExpressiveBentoToggleCard(
                    checked = settings.predictiveBackEnabled,
                    icon = Res.drawable.arrow_back,
                    title = s.predictiveBackTitle,
                    subtitle = "系统预测性返回动效",
                    badgeShape = TopicShape.ARCH,
                    onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(predictiveBackEnabled = it))) },
                    modifier = Modifier.weight(1f)
                )
                ExpressiveBentoToggleCard(
                    checked = settings.confirmExitEnabled,
                    icon = Res.drawable.info,
                    title = s.confirmExitTitle,
                    subtitle = "误触返回时二次确认",
                    badgeShape = TopicShape.COOKIE_7_SIDED,
                    onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(confirmExitEnabled = it))) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item(key = "tab-order-header") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("页面内 Tab 顺序（两端共用）", style = typography.titleSmall, fontWeight = FontWeight.Bold, color = colorScheme.primary)
                if (settings.tabOrders.isNotEmpty()) {
                    TextButton(onClick = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(tabOrders = emptyMap()))) }) {
                        Text("重置全部")
                    }
                }
            }
        }

        PtiloTabGroups.allGroupTitles.forEach { (groupKey, groupTitle) ->
            item(key = "tab-group-$groupKey") {
                val orderedItems = resolveTabOrder(settings, groupKey)
                val defaults = PtiloTabGroups.defaultOrders[groupKey].orEmpty()
                val isModified = orderedItems != defaults

                Surface(shape = RoundedCornerShape(22.dp), color = colorScheme.surfaceContainerHigh, modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(groupTitle, style = typography.labelLarge, color = colorScheme.primary)
                            if (isModified) {
                                TextButton(
                                    onClick = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(tabOrders = settings.tabOrders - groupKey))) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(28.dp)
                                ) { Text("重置", style = typography.labelSmall) }
                            }
                        }
                        orderedItems.forEachIndexed { idx, itemKey ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${idx + 1}. ${tabItemDisplayName(groupKey, itemKey, s)}", style = typography.bodyMedium)
                                Row {
                                    TextButton(
                                        onClick = {
                                            val mutable = orderedItems.toMutableList()
                                            val tmp = mutable[idx - 1]
                                            mutable[idx - 1] = mutable[idx]
                                            mutable[idx] = tmp
                                            onUpdateSettings(updateTabOrder(settings, groupKey, mutable))
                                        },
                                        enabled = idx > 0,
                                        contentPadding = PaddingValues(0.dp),
                                        modifier = Modifier.size(34.dp)
                                    ) { Text("↑") }
                                    TextButton(
                                        onClick = {
                                            val mutable = orderedItems.toMutableList()
                                            val tmp = mutable[idx + 1]
                                            mutable[idx + 1] = mutable[idx]
                                            mutable[idx] = tmp
                                            onUpdateSettings(updateTabOrder(settings, groupKey, mutable))
                                        },
                                        enabled = idx < orderedItems.lastIndex,
                                        contentPadding = PaddingValues(0.dp),
                                        modifier = Modifier.size(34.dp)
                                    ) { Text("↓") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
