package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.settings_filled

/**
 * 极简且可自定义的 Material 3 Expressive 跨平台顶部标题栏：
 * - 自动适配 Android `statusBarsPadding()`（不再延伸到系统状态栏下方）；
 * - 仅在 macOS 桌面端透明标题栏下预留左上角红绿灯边距；
 * - 默认只保留「应用图标」与「搜索胶囊」，点击搜索胶囊直接跳转搜索界面（不再在顶栏强行弹输入法）；
 * - 支持按需将「下载」「设置」「账号」「图床徽章」作为 Expressive Tonal 小图标添加到顶栏右侧。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PtiloMainTopBar(
    activeTab: PtiloTab,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    effectiveSidebar: Boolean,
    authStatus: AuthStatusDto?,
    snackbarMessage: String?,
    searchQuery: String,
    activeDownloadCount: Int = 0,
    showBackButton: Boolean = false,
    subPageTitle: String? = null,
    onBack: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onOpenSearchPage: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onAccountClick: () -> Unit
) {
    val strings = LocalPtiloStrings.current
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val isDesktop = windowTier == PtiloWindowTier.DESKTOP
    val startPadding = when {
        effectiveSidebar -> 20.dp
        ptiloNeedsMacTrafficLightInset -> 74.dp
        isPhone -> 12.dp
        else -> 20.dp
    }
    val endPadding = if (isPhone) 12.dp else 20.dp
    // 已处于搜索页时隐藏顶栏重复搜索胶囊，避免与搜索页内部搜索框重叠
    val showTopSearch = settings.topBarShowSearch && !settings.searchAsTab && activeTab != PtiloTab.SEARCH

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = startPadding, end = endPadding, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (showBackButton) {
            FilledTonalIconButton(
                onClick = onBack,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurface
                ),
                modifier = Modifier.size(40.dp)
            ) {
                Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回", modifier = Modifier.size(20.dp))
            }
        }

        if (settings.topBarShowLogo) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (!effectiveSidebar && !showBackButton) {
                    PtiloExpressiveLogo(size = if (isPhone) 28.dp else 30.dp)
                }
                Text(
                    text = subPageTitle ?: "Ptilo",
                    style = if (isPhone) typography.titleLargeEmphasized else typography.headlineSmallEmphasized,
                    color = colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else if (subPageTitle != null) {
            Text(
                text = subPageTitle,
                style = typography.titleLargeEmphasized,
                color = colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (settings.topBarShowHostBadge && !isPhone) {
            Surface(shape = CircleShape, color = colorScheme.surfaceContainerHigh) {
                Text(
                    text = "${windowTier.label} · ${settings.imageHostMode.displayName}",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        if (showTopSearch) {
            Surface(
                onClick = onOpenSearchPage,
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.query_stats),
                        contentDescription = "搜索",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = searchQuery.ifBlank { "搜索插画 / 画师 / 标签..." },
                        style = typography.bodyMedium,
                        color = if (searchQuery.isBlank()) colorScheme.onSurfaceVariant else colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.size(24.dp)
                        ) {
                            Icon(
                                painterResource(Res.drawable.clear),
                                contentDescription = "清除",
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
        }

        if (isDesktop && snackbarMessage != null) {
            Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                Text(
                    text = snackbarMessage,
                    style = typography.labelSmall,
                    color = colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 220.dp).padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        if (settings.topBarShowDownloads) {
            TopBarExpressiveIconAction(
                icon = Res.drawable.arrow_down,
                label = strings.tabDownloads,
                selected = activeTab == PtiloTab.DOWNLOADS,
                badgeCount = activeDownloadCount,
                onClick = onOpenDownloads
            )
        }

        if (settings.topBarShowSettings) {
            TopBarExpressiveIconAction(
                icon = if (activeTab == PtiloTab.SETTINGS) Res.drawable.settings_filled else Res.drawable.settings,
                label = strings.tabSettings,
                selected = activeTab == PtiloTab.SETTINGS,
                badgeCount = 0,
                onClick = onOpenSettings
            )
        }

        if (settings.topBarShowAccount) {
            FilledTonalButton(
                onClick = onAccountClick,
                shape = CircleShape,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurface
                ),
                contentPadding = PaddingValues(horizontal = if (isPhone) 10.dp else 14.dp, vertical = 8.dp),
                modifier = Modifier.height(40.dp)
            ) {
                Icon(painterResource(Res.drawable.pfp), contentDescription = null, modifier = Modifier.size(18.dp))
                if (!isPhone) {
                    Spacer(Modifier.width(6.dp))
                    Text(authStatus?.activeAccount?.userName ?: strings.notLoggedIn, style = typography.labelLarge)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun TopBarExpressiveIconAction(
    icon: DrawableResource,
    label: String,
    selected: Boolean,
    badgeCount: Int,
    onClick: () -> Unit
) {
    val containerColor = if (selected) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh
    val contentColor = if (selected) colorScheme.onSecondaryContainer else colorScheme.onSurfaceVariant

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Below),
        tooltip = { PlainTooltip { Text(label) } },
        state = rememberTooltipState()
    ) {
        BadgedBox(
            badge = {
                if (badgeCount > 0) {
                    Badge(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary
                    ) {
                        Text(if (badgeCount > 99) "99+" else badgeCount.toString())
                    }
                }
            }
        ) {
            FilledTonalIconButton(
                onClick = onClick,
                shapes = IconButtonDefaults.shapes(),
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = containerColor,
                    contentColor = contentColor
                ),
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    painter = painterResource(icon),
                    contentDescription = label,
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
