package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.query_stats

/**
 * 极简且可自定义的跨平台顶部标题栏：
 * - 自动适配 Android `statusBarsPadding()`（不再延伸到系统状态栏下方）；
 * - 仅在 macOS 桌面端透明标题栏下预留左上角红绿灯边距；
 * - 默认只保留「应用图标」与「搜索栏」（当搜索未作为独立底部 Tab 时常驻顶栏）；
 * - 账号头像与图床徽章默认收起到「我的」与「设置」中，可在「设置 → 外观与布局」随时开关。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloMainTopBar(
    activeTab: PtiloTab,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    effectiveSidebar: Boolean,
    authStatus: AuthStatusDto?,
    snackbarMessage: String?,
    searchQuery: String,
    showBackButton: Boolean = false,
    subPageTitle: String? = null,
    onBack: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onOpenSearchPage: () -> Unit,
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
    val showTopSearch = settings.topBarShowSearch && !settings.searchAsTab

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(start = startPadding, end = endPadding, top = 8.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (showBackButton) {
            FilledTonalIconButton(
                onClick = onBack,
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.size(38.dp)
            ) {
                Icon(painterResource(Res.drawable.arrow_back), contentDescription = "返回")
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
                maxLines = 1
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
                shape = CircleShape,
                color = colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .weight(1f)
                    .height(40.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.query_stats),
                        contentDescription = "搜索",
                        tint = colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (searchQuery.isEmpty()) {
                            Text(
                                text = "搜索插画 / 画师 / 标签...",
                                style = typography.bodyMedium,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            singleLine = true,
                            textStyle = typography.bodyMedium.copy(color = colorScheme.onSurface),
                            cursorBrush = SolidColor(colorScheme.primary),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(
                                onSearch = {
                                    if (searchQuery.isNotBlank()) onSubmitSearch(searchQuery)
                                    else onOpenSearchPage()
                                }
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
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

        if (settings.topBarShowAccount) {
            FilledTonalButton(
                onClick = onAccountClick,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = if (isPhone) 10.dp else 14.dp, vertical = 8.dp)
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
