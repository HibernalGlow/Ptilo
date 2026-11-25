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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.data.TopicShape
import org.nsh07.pomodoro.ui.selection.PtiloDisableSelection
import org.nsh07.pomodoro.ui.theme.CustomColors.detailPaneTopBarColors
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.PANE_MAX_WIDTH
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.TopNotificationPosition
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.monitoring
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.restore
import tomato.shared.generated.resources.view_day

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun PulseHubSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val nav = settings.navigation
    val updateNav: (org.ptilo.core.domain.NavigationSettings) -> Unit = { next ->
        onUpdateSettings(settings.copy(navigation = next))
    }

    Box(contentAlignment = Alignment.TopCenter, modifier = Modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Text(
                            "通知与脉搏中枢",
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
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(
                    top = innerPadding.calculateTopPadding() + 8.dp,
                    bottom = bottomPadding + 20.dp,
                    start = 16.dp,
                    end = 16.dp
                ),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "pulse-master") {
                    ExpressiveSwitchItem(
                        checked = nav.pulseHubEnabled,
                        icon = Res.drawable.restore,
                        title = "启用通知与轮播中枢",
                        description = "在桌面侧栏中部与移动端顶栏统一承载「恢复进度」等高优通知与常用信息轮播；关闭或空间不足时自动回退为浮动提示条",
                        index = 0,
                        count = 1,
                        onCheckedChange = { updateNav(nav.copy(pulseHubEnabled = it)) }
                    )
                }

                if (nav.pulseHubEnabled) {
                    item(key = "pulse-platform-header") {
                        Text(
                            "端侧呈现与回退策略",
                            style = typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    item(key = "pulse-platform-row") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ExpressiveBentoToggleCard(
                                checked = nav.pulseHubDesktopSidebarEnabled,
                                icon = Res.drawable.view_day,
                                title = "桌面侧栏中枢",
                                subtitle = "侧栏中部显示，窗口过矮自动回退",
                                badgeShape = TopicShape.ARCH,
                                onCheckedChange = { updateNav(nav.copy(pulseHubDesktopSidebarEnabled = it)) },
                                modifier = Modifier.weight(1f)
                            )
                            ExpressiveBentoToggleCard(
                                checked = nav.pulseHubMobileTopBarEnabled,
                                icon = Res.drawable.restore,
                                title = "移动端顶栏微胶囊",
                                subtitle = "顶栏弹出通知与脉搏轮播",
                                badgeShape = TopicShape.FLOWER,
                                onCheckedChange = { updateNav(nav.copy(pulseHubMobileTopBarEnabled = it)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (nav.pulseHubMobileTopBarEnabled) {
                        item(key = "pulse-mobile-compact-row") {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                ExpressiveBentoToggleCard(
                                    checked = nav.pulseHubMobileCollapseSearchToButton,
                                    icon = Res.drawable.query_stats,
                                    title = "收拢搜索框为按钮",
                                    subtitle = "弹出中枢时将搜索栏缩为图标按钮",
                                    badgeShape = TopicShape.CLOVER_4_LEAF,
                                    onCheckedChange = { updateNav(nav.copy(pulseHubMobileCollapseSearchToButton = it)) },
                                    modifier = Modifier.weight(1f)
                                )
                                ExpressiveBentoToggleCard(
                                    checked = nav.pulseHubMobileStackButtonsWhenTight,
                                    icon = Res.drawable.monitoring,
                                    title = "空间不足时堆叠按钮",
                                    subtitle = "右侧工具按钮聚拢成紧凑叠层簇",
                                    badgeShape = TopicShape.COOKIE_9_SIDED,
                                    onCheckedChange = { updateNav(nav.copy(pulseHubMobileStackButtonsWhenTight = it)) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    item(key = "pulse-carousel-header") {
                        val enabledComponentCount = listOf(
                            nav.pulseHubShowResumeProgressCard,
                            nav.pulseHubShowSyncCard,
                            nav.pulseHubShowPresetUpdatesCard,
                            nav.pulseHubShowRankingAndFollowingCard,
                            nav.pulseHubShowStatsCard
                        ).count { it }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "启用的组件",
                                style = typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.primary
                            )
                            Surface(
                                shape = CircleShape,
                                color = colorScheme.secondaryContainer
                            ) {
                                Text(
                                    "已启用 $enabledComponentCount / 5 项",
                                    style = typography.labelSmall,
                                    color = colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }

                    item(key = "pulse-carousel-toggles-0") {
                        ExpressiveSwitchItem(
                            checked = nav.pulseHubShowResumeProgressCard,
                            icon = Res.drawable.restore,
                            title = "恢复阅读进度通知",
                            description = "在中枢内优先展示瀑布流断点恢复与跨设备接力；关闭后回退为普通浮动提示条",
                            index = 0,
                            count = 1,
                            onCheckedChange = { updateNav(nav.copy(pulseHubShowResumeProgressCard = it)) }
                        )
                    }

                    item(key = "pulse-carousel-toggles-1") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ExpressiveBentoToggleCard(
                                checked = nav.pulseHubShowSyncCard,
                                icon = Res.drawable.backup,
                                title = "同步状态与按钮",
                                subtitle = "显示距上次同步时长与一键同步",
                                badgeShape = TopicShape.SUNNY,
                                onCheckedChange = { updateNav(nav.copy(pulseHubShowSyncCard = it)) },
                                modifier = Modifier.weight(1f)
                            )
                            ExpressiveBentoToggleCard(
                                checked = nav.pulseHubShowPresetUpdatesCard,
                                icon = Res.drawable.query_stats,
                                title = "搜索预设更新",
                                subtitle = "展示预设数量与新增作品提醒",
                                badgeShape = TopicShape.COOKIE_7_SIDED,
                                onCheckedChange = { updateNav(nav.copy(pulseHubShowPresetUpdatesCard = it)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item(key = "pulse-carousel-toggles-2") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ExpressiveBentoToggleCard(
                                checked = nav.pulseHubShowRankingAndFollowingCard,
                                icon = Res.drawable.view_day,
                                title = "本地榜与动态",
                                subtitle = "今日精选榜单与关注画师入口",
                                badgeShape = TopicShape.GEM,
                                onCheckedChange = { updateNav(nav.copy(pulseHubShowRankingAndFollowingCard = it)) },
                                modifier = Modifier.weight(1f)
                            )
                            ExpressiveBentoToggleCard(
                                checked = nav.pulseHubShowStatsCard,
                                icon = Res.drawable.monitoring,
                                title = "今日趣味数据",
                                subtitle = "实时浏览/收藏数与下载队列",
                                badgeShape = TopicShape.SOFT_BURST,
                                onCheckedChange = { updateNav(nav.copy(pulseHubShowStatsCard = it)) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    item(key = "pulse-carousel-interval") {
                        val safeSec = nav.pulseHubCarouselIntervalSeconds.coerceIn(3, 60)
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "轮播时间",
                                        style = typography.labelLarge,
                                        color = colorScheme.primary
                                    )
                                    Text(
                                        if (nav.pulseHubAutoCarousel) "每 $safeSec 秒切换" else "仅手动切换",
                                        style = typography.labelMedium,
                                        color = colorScheme.onSurfaceVariant
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    FilterChip(
                                        selected = !nav.pulseHubAutoCarousel,
                                        onClick = { updateNav(nav.copy(pulseHubAutoCarousel = false)) },
                                        label = { Text("仅手动") },
                                        shape = CircleShape
                                    )
                                    listOf(4, 6, 10, 15, 30).forEach { sec ->
                                        FilterChip(
                                            selected = nav.pulseHubAutoCarousel && safeSec == sec,
                                            onClick = {
                                                updateNav(
                                                    nav.copy(
                                                        pulseHubAutoCarousel = true,
                                                        pulseHubCarouselIntervalSeconds = sec
                                                    )
                                                )
                                            },
                                            label = { Text("${sec}s") },
                                            shape = CircleShape
                                        )
                                    }
                                }
                                if (nav.pulseHubAutoCarousel) {
                                    Slider(
                                        value = safeSec.toFloat(),
                                        onValueChange = {
                                            updateNav(
                                                nav.copy(
                                                    pulseHubAutoCarousel = true,
                                                    pulseHubCarouselIntervalSeconds = it.toInt().coerceIn(3, 60)
                                                )
                                            )
                                        },
                                        valueRange = 3f..60f,
                                        steps = 56,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "top-notification-header") {
                    Text(
                        "顶栏悬浮通知与勿扰",
                        style = typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.primary,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }

                item(key = "top-notification-position") {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Text(
                                "弹出位置",
                                style = typography.labelLarge,
                                color = colorScheme.primary
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(
                                    TopNotificationPosition.TOP_BAR_OVERLAY to "覆盖顶栏居中",
                                    TopNotificationPosition.BELOW_TOP_BAR to "顶栏下方居中",
                                    TopNotificationPosition.TOP_END to "右上角浮层"
                                ).forEach { (pos, label) ->
                                    FilterChip(
                                        selected = nav.topNotificationPosition == pos,
                                        onClick = { updateNav(nav.copy(topNotificationPosition = pos)) },
                                        label = { Text(label) },
                                        shape = CircleShape
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "top-notification-duration") {
                    val durationSec = nav.topNotificationDurationSeconds
                    val isAutoDismiss = durationSec > 0
                    val safeDuration = if (isAutoDismiss) durationSec.coerceIn(3, 30) else 8
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "停留时长",
                                    style = typography.labelLarge,
                                    color = colorScheme.primary
                                )
                                Text(
                                    if (isAutoDismiss) "${safeDuration} 秒后自动收起" else "常驻直到手动关闭",
                                    style = typography.labelMedium,
                                    color = colorScheme.onSurfaceVariant
                                )
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = !isAutoDismiss,
                                    onClick = { updateNav(nav.copy(topNotificationDurationSeconds = 0)) },
                                    label = { Text("常驻") },
                                    shape = CircleShape
                                )
                                listOf(5, 8, 12, 20).forEach { sec ->
                                    FilterChip(
                                        selected = isAutoDismiss && safeDuration == sec,
                                        onClick = { updateNav(nav.copy(topNotificationDurationSeconds = sec)) },
                                        label = { Text("${sec}s") },
                                        shape = CircleShape
                                    )
                                }
                            }
                            if (isAutoDismiss) {
                                Slider(
                                    value = safeDuration.toFloat(),
                                    onValueChange = {
                                        updateNav(
                                            nav.copy(topNotificationDurationSeconds = it.toInt().coerceIn(3, 30))
                                        )
                                    },
                                    valueRange = 3f..30f,
                                    steps = 26,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }

                item(key = "top-notification-session-dnd") {
                    val muted = PtiloNotificationDndStore.mutedForSession
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (muted) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f).padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = "本次运行勿扰状态",
                                    style = typography.labelLarge,
                                    color = if (muted) colorScheme.onSecondaryContainer else colorScheme.primary
                                )
                                Text(
                                    text = if (muted) "已静音，本次应用运行期间不再弹出恢复通知" else "正常接收顶栏与侧栏恢复通知",
                                    style = typography.bodySmall,
                                    color = if (muted) colorScheme.onSecondaryContainer.copy(alpha = 0.85f) else colorScheme.onSurfaceVariant
                                )
                            }
                            if (muted) {
                                FilledTonalButton(
                                    onClick = { PtiloNotificationDndStore.unmuteForSession() },
                                    shape = CircleShape
                                ) {
                                    Text("重置本次勿扰")
                                }
                            } else {
                                TextButton(
                                    onClick = { PtiloNotificationDndStore.muteForSession() },
                                    shape = CircleShape
                                ) {
                                    Text("开启本次勿扰")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
