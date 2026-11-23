package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.withDockProfile
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.bolt
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.globe
import tomato.shared.generated.resources.info
import tomato.shared.generated.resources.menu
import tomato.shared.generated.resources.palette
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.view_day

@Composable
internal fun NavigationSettingsDetailPane(
    settings: PtiloSettings,
    bottomPadding: Dp,
    onBack: (() -> Unit)? = null,
    initialJumpItemIndex: Int? = null,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onOpenDockCustomize: () -> Unit
) {
    val s = LocalPtiloStrings.current
    val dockProfile = settings.activeDockProfile
    fun updateDockVisibility(tab: PtiloTab, visible: Boolean) {
        onUpdateSettings(settings.withDockProfile(ptiloDockPlatform, dockProfile.withTabVisibility(tab, visible)))
    }
    val gestureIndex = if (settings.navigation.specialPanelBubblesEnabled) 26 else 21
    val jumpSections = remember(gestureIndex) {
        listOf(
            SettingJumpSection("Dock 与快捷入口", 0, Res.drawable.menu),
            SettingJumpSection("顶部标题栏", 7, Res.drawable.view_day),
            SettingJumpSection("第三种气泡", 18, Res.drawable.bolt),
            SettingJumpSection("系统手势与返回", gestureIndex, Res.drawable.arrow_back)
        )
    }

    DetailPaneScaffold(
        title = "导航与气泡",
        subtitle = "Dock 布局、Tab 排序、顶部标题栏、第三种气泡与系统手势",
        bottomPadding = bottomPadding,
        onBack = onBack,
        sections = jumpSections,
        initialJumpItemIndex = initialJumpItemIndex
    ) {
        // 0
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
                shapes = segmentedListItemShapes(0, 1)
            )
        }
        // 1
        item {
            Text(
                "${ptiloDockPlatform.label} Dock 入口",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        // 2
        item {
            ExpressiveSwitchItem(
                checked = dockProfile.showsTab(PtiloTab.SEARCH),
                icon = Res.drawable.menu,
                title = "将「搜索」作为独立 Dock 入口",
                description = "关闭时默认在顶部标题栏常驻搜索框；开启后在 Dock 中显示搜索标签",
                index = 0,
                count = 4,
                onCheckedChange = { updateDockVisibility(PtiloTab.SEARCH, it) }
            )
        }
        // 3
        item {
            ExpressiveSwitchItem(
                checked = dockProfile.showsTab(PtiloTab.QUICK_REVIEW),
                icon = Res.drawable.refresh,
                title = "将「快速回顾」作为独立 Dock 入口",
                description = "开启后在 Dock 或侧栏直接显示快速回顾标签，与全站详情页并排联动",
                index = 1,
                count = 4,
                onCheckedChange = { updateDockVisibility(PtiloTab.QUICK_REVIEW, it) }
            )
        }
        // 4
        item {
            ExpressiveSwitchItem(
                checked = dockProfile.showsTab(PtiloTab.DOWNLOADS),
                icon = Res.drawable.download,
                title = "将「下载」作为独立 Dock 入口",
                description = "默认收起在「我的」页面中，开启后可从 Dock 或侧栏访问",
                index = 2,
                count = 4,
                onCheckedChange = { updateDockVisibility(PtiloTab.DOWNLOADS, it) }
            )
        }
        // 5
        item {
            ExpressiveSwitchItem(
                checked = dockProfile.showsTab(PtiloTab.SETTINGS),
                icon = Res.drawable.settings,
                title = "将「设置」作为独立 Dock 入口",
                description = "默认收起在「我的」页面中，开启后可从 Dock 或侧栏访问",
                index = 3,
                count = 4,
                onCheckedChange = { updateDockVisibility(PtiloTab.SETTINGS, it) }
            )
        }

        // 6
        item { Spacer(Modifier.height(12.dp)) }
        // 7
        item {
            Text(
                "顶部标题栏自定义",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        // 8
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarHideOnScroll,
                icon = Res.drawable.view_day,
                title = "允许标题栏跟随上滑",
                description = "手机端上滑浏览时自动收起顶部标题栏，并将已开启的工具收进底栏右上角（存在工作区气泡时自动融合）",
                index = 0,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarHideOnScroll = it))) }
            )
        }
        // 9
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowLogo,
                icon = Res.drawable.palette,
                title = "顶栏显示应用图标与名称",
                description = "在顶部标题栏左侧展示 Ptilo Expressive 徽标",
                index = 1,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowLogo = it))) }
            )
        }
        // 10
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowSearch,
                icon = Res.drawable.info,
                title = "顶栏显示搜索框",
                description = "搜索未作为独立 Tab 时，直接在顶部标题栏提供搜索输入",
                index = 2,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowSearch = it))) }
            )
        }
        // 11
        item {
            ExpressiveSwitchItem(
                checked = settings.navigation.topBarShowQuickReview,
                icon = Res.drawable.refresh,
                title = "顶栏显示「快速回顾」小图标",
                description = "在顶栏右侧展示快速回顾快捷按钮（按特殊气泡设置自动以气泡或独立页打开）",
                index = 3,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowQuickReview = it))) }
            )
        }
        // 12
        item {
            ExpressiveSwitchItem(
                checked = settings.navigation.topBarShowSync,
                icon = Res.drawable.backup,
                title = "固定「同步」快捷按钮",
                description = "在移动端顶部标题栏与桌面端下侧栏固定显示同步按钮，点击即可触发一次云端/阅读同步",
                index = 4,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowSync = it))) }
            )
        }
        // 13
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowDownloads,
                icon = Res.drawable.download,
                title = "顶栏显示「下载」小图标",
                description = "在顶栏右侧展示 Expressive 风格下载快捷图标与任务角标",
                index = 5,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowDownloads = it))) }
            )
        }
        // 14
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowSettings,
                icon = Res.drawable.settings,
                title = "顶栏显示「设置」小图标",
                description = "在顶栏右侧展示 Expressive 风格设置快捷图标",
                index = 6,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowSettings = it))) }
            )
        }
        // 15
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowAccount,
                icon = Res.drawable.bolt,
                title = "顶栏显示账号入口",
                description = "默认收起在「我的」页面中，开启后在顶栏右侧展示快捷账号按钮",
                index = 7,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowAccount = it))) }
            )
        }
        // 16
        item {
            ExpressiveSwitchItem(
                checked = settings.topBarShowHostBadge,
                icon = Res.drawable.globe,
                title = "顶栏显示图床状态徽章",
                description = "在平板/桌面端顶栏展示当前窗口档位与图床镜像状态",
                index = 8,
                count = 9,
                onCheckedChange = { onUpdateSettings(settings.copy(navigation = settings.navigation.copy(topBarShowHostBadge = it))) }
            )
        }

        // 16
        item { Spacer(Modifier.height(16.dp)) }
        // 17
        item {
            Text(
                "第三种气泡（特殊界面）",
                style = typography.titleMediumEmphasized,
                color = colorScheme.primary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        // 18
        item {
            val masterOn = settings.navigation.specialPanelBubblesEnabled
            ExpressiveSwitchItem(
                checked = masterOn,
                icon = Res.drawable.view_day,
                title = "启用特殊界面气泡",
                description = "将复杂或跨上下文页面作为第三种气泡打开，支持挂起保留进度，随时切回主信息流",
                index = 0,
                count = if (masterOn) 6 else 1,
                onCheckedChange = {
                    onUpdateSettings(settings.copy(navigation = settings.navigation.copy(specialPanelBubblesEnabled = it)))
                }
            )
        }
        if (settings.navigation.specialPanelBubblesEnabled) {
            // 19
            item {
                ExpressiveSwitchItem(
                    checked = settings.navigation.recommendedArtistsInBubble,
                    icon = Res.drawable.palette,
                    title = "推荐画师以特殊气泡打开",
                    description = "在关注页推荐画师栏点击「更多」时，以可挂起的特殊界面气泡展开",
                    index = 1,
                    count = 6,
                    onCheckedChange = {
                        onUpdateSettings(settings.copy(navigation = settings.navigation.copy(recommendedArtistsInBubble = it)))
                    }
                )
            }
            // 20
            item {
                ExpressiveSwitchItem(
                    checked = settings.navigation.quickReviewInBubble,
                    icon = Res.drawable.refresh,
                    title = "快速回顾以特殊气泡打开",
                    description = "从「我的」进入快速回顾时以气泡承载，可随时切回主界面刷图并保留回顾批次",
                    index = 2,
                    count = 6,
                    onCheckedChange = {
                        onUpdateSettings(settings.copy(navigation = settings.navigation.copy(quickReviewInBubble = it)))
                    }
                )
            }
            // 21
            item {
                ExpressiveSwitchItem(
                    checked = settings.navigation.searchInBubble,
                    icon = Res.drawable.query_stats,
                    title = "非 Dock 态搜索以特殊气泡打开",
                    description = "从顶栏、侧栏或标签点击搜索时，以可挂起的特殊界面气泡展开",
                    index = 3,
                    count = 6,
                    onCheckedChange = {
                        onUpdateSettings(settings.copy(navigation = settings.navigation.copy(searchInBubble = it)))
                    }
                )
            }
            // 22
            item {
                ExpressiveSwitchItem(
                    checked = settings.navigation.settingsInBubble,
                    icon = Res.drawable.settings,
                    title = "非 Dock 态设置以特殊气泡打开",
                    description = "从顶栏、侧栏或「我的」进入设置时以气泡承载，切回主信息流时保留设置进度",
                    index = 4,
                    count = 6,
                    onCheckedChange = {
                        onUpdateSettings(settings.copy(navigation = settings.navigation.copy(settingsInBubble = it)))
                    }
                )
            }
            // 23
            item {
                ExpressiveSwitchItem(
                    checked = settings.navigation.specialBubbleSingleInstance,
                    icon = Res.drawable.check,
                    title = "同类型特殊界面单实例复用",
                    description = "重复打开同一特殊界面时直接唤起并聚焦已有气泡，避免气泡栈重复堆叠",
                    index = 5,
                    count = 6,
                    onCheckedChange = {
                        onUpdateSettings(settings.copy(navigation = settings.navigation.copy(specialBubbleSingleInstance = it)))
                    }
                )
            }
        }

        // 24 (or 19)
        item { Spacer(Modifier.height(16.dp)) }
        // 25 (or 20)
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
    }
}
