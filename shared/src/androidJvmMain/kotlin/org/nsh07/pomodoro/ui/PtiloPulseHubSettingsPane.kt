package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Switch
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
                // =====================================================================
                // 区块一：应用内通知（独立系统，不依赖任何脉搏中枢或底栏）
                // =====================================================================
                item(key = "notif-section-header") {
                    SettingsSectionHeader(
                        title = "应用内通知",
                        badge = "独立运行"
                    )
                }

                item(key = "notif-master") {
                    ExpressiveSwitchItem(
                        checked = nav.inAppNotificationsEnabled,
                        icon = Res.drawable.restore,
                        title = "启用应用内通知",
                        description = "独立负责所有应用内提醒；关闭下方脉搏中枢或底栏按钮时仍会正常弹出",
                        index = 0,
                        count = 1,
                        onCheckedChange = { updateNav(nav.copy(inAppNotificationsEnabled = it)) }
                    )
                }

                if (nav.inAppNotificationsEnabled) {
                    item(key = "notif-types") {
                        ExpressiveSwitchItem(
                            checked = nav.inAppNotifyResumeProgress,
                            icon = Res.drawable.restore,
                            title = "阅读进度恢复与跨设备接力",
                            description = "返回信息流或切换设备时提示一键恢复上次阅读位置",
                            index = 0,
                            count = 1,
                            onCheckedChange = { updateNav(nav.copy(inAppNotifyResumeProgress = it)) }
                        )
                    }

                    item(key = "notif-position-and-duration") {
                        val durationSec = nav.topNotificationDurationSeconds
                        val isAutoDismiss = durationSec > 0
                        val safeDuration = if (isAutoDismiss) durationSec.coerceIn(3, 30) else 8
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Text("独立弹窗位置", style = typography.labelLarge, color = colorScheme.primary)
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

                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("停留时长", style = typography.labelLarge, color = colorScheme.primary)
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

                    item(key = "notif-session-dnd") {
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
                                        text = "本次运行勿扰",
                                        style = typography.labelLarge,
                                        color = if (muted) colorScheme.onSecondaryContainer else colorScheme.primary
                                    )
                                    Text(
                                        text = if (muted) "已静音，本次应用运行期间暂停弹出恢复通知" else "正常接收应用内通知",
                                        style = typography.bodySmall,
                                        color = if (muted) colorScheme.onSecondaryContainer.copy(alpha = 0.85f) else colorScheme.onSurfaceVariant
                                    )
                                }
                                if (muted) {
                                    FilledTonalButton(
                                        onClick = { PtiloNotificationDndStore.unmuteForSession() },
                                        shape = CircleShape
                                    ) {
                                        Text("恢复提醒")
                                    }
                                } else {
                                    TextButton(
                                        onClick = { PtiloNotificationDndStore.muteForSession() },
                                        shape = CircleShape
                                    ) {
                                        Text("暂时静音")
                                    }
                                }
                            }
                        }
                    }
                }

                // =====================================================================
                // 区块二：脉搏信息中枢（纯可选展示容器，关闭对通知零影响）
                // =====================================================================
                item(key = "pulse-section-header") {
                    SettingsSectionHeader(
                        title = "脉搏信息中枢",
                        badge = "可选容器",
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }

                item(key = "pulse-master") {
                    ExpressiveSwitchItem(
                        checked = nav.pulseHubEnabled,
                        icon = Res.drawable.monitoring,
                        title = "启用脉搏信息中枢",
                        description = "在桌面侧栏或移动端顶栏轮播同步/预设/榜单/统计状态；关闭后零开销且不影响应用内通知",
                        index = 0,
                        count = 1,
                        onCheckedChange = { updateNav(nav.copy(pulseHubEnabled = it)) }
                    )
                }

                if (nav.pulseHubEnabled) {
                    item(key = "pulse-platform-row") {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ExpressiveBentoToggleCard(
                                checked = nav.pulseHubDesktopSidebarEnabled,
                                icon = Res.drawable.view_day,
                                title = "桌面侧栏中枢",
                                subtitle = "侧栏中部显示，窗口过矮自动隐藏",
                                badgeShape = TopicShape.ARCH,
                                onCheckedChange = { updateNav(nav.copy(pulseHubDesktopSidebarEnabled = it)) },
                                modifier = Modifier.weight(1f)
                            )
                            ExpressiveBentoToggleCard(
                                checked = nav.pulseHubMobileTopBarEnabled,
                                icon = Res.drawable.restore,
                                title = "移动端顶栏微胶囊",
                                subtitle = "默认关闭，开启后在顶栏轮播状态",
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
                                    subtitle = "顶栏出现微胶囊时搜索缩为图标",
                                    badgeShape = TopicShape.CLOVER_4_LEAF,
                                    onCheckedChange = { updateNav(nav.copy(pulseHubMobileCollapseSearchToButton = it)) },
                                    modifier = Modifier.weight(1f)
                                )
                                ExpressiveBentoToggleCard(
                                    checked = nav.pulseHubMobileStackButtonsWhenTight,
                                    icon = Res.drawable.monitoring,
                                    title = "空间不足时堆叠按钮",
                                    subtitle = "右侧工具按钮聚拢为紧凑叠层",
                                    badgeShape = TopicShape.COOKIE_9_SIDED,
                                    onCheckedChange = { updateNav(nav.copy(pulseHubMobileStackButtonsWhenTight = it)) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    item(key = "pulse-notification-bridge") {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(14.dp)
                            ) {
                                Text("与通知系统的联动", style = typography.labelLarge, color = colorScheme.primary)
                                PulseSettingSwitchRow(
                                    title = "在中枢中同步显示通知",
                                    subtitle = "将应用内通知抄送到中枢里展示（不影响独立通知系统）",
                                    checked = nav.pulseHubReceiveNotifications && nav.pulseHubShowResumeProgressCard,
                                    onCheckedChange = { enabled ->
                                        updateNav(
                                            nav.copy(
                                                pulseHubReceiveNotifications = enabled,
                                                pulseHubShowResumeProgressCard = enabled
                                            )
                                        )
                                    }
                                )
                                if (nav.pulseHubReceiveNotifications && nav.pulseHubShowResumeProgressCard) {
                                    PulseSettingSwitchRow(
                                        title = "中枢可见时自动收起重复弹窗",
                                        subtitle = "中枢在屏幕可见时不再重复弹出顶部悬浮条；中枢隐藏或关闭时自动恢复弹窗",
                                        checked = nav.pulseHubSuppressDuplicatePopupWhenVisible,
                                        onCheckedChange = { enabled ->
                                            updateNav(nav.copy(pulseHubSuppressDuplicatePopupWhenVisible = enabled))
                                        }
                                    )
                                }
                            }
                        }
                    }

                    item(key = "pulse-widgets-header") {
                        val enabledWidgetCount = listOf(
                            nav.pulseHubShowSyncCard,
                            nav.pulseHubShowPresetUpdatesCard,
                            nav.pulseHubShowRankingAndFollowingCard,
                            nav.pulseHubShowStatsCard
                        ).count { it }
                        SettingsSectionHeader(
                            title = "轮播状态小组件",
                            badge = "已启用 $enabledWidgetCount / 4 项"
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
                                    Text("轮播时间", style = typography.labelLarge, color = colorScheme.primary)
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
            }
        }
    }
}

@Composable
private fun SettingsSectionHeader(
    title: String,
    badge: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = colorScheme.primary
        )
        Surface(
            shape = CircleShape,
            color = colorScheme.secondaryContainer
        ) {
            Text(
                text = badge,
                style = typography.labelSmall,
                color = colorScheme.onSecondaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun PulseSettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.weight(1f).padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(title, style = typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(subtitle, style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
