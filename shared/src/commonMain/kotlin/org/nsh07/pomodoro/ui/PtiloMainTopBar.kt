package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.LocalAppFonts
import org.ptilo.core.contracts.AuthStatusDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.backup
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.download
import tomato.shared.generated.resources.pfp
import tomato.shared.generated.resources.play
import tomato.shared.generated.resources.search
import tomato.shared.generated.resources.settings
import tomato.shared.generated.resources.settings_filled

/**
 * Tomato + Material 3 Expressive 跨平台顶部标题栏：
 * - 品牌标题使用 Tomato `LocalAppFonts.current.topBarTitle` + `PtiloExpressiveLogo`（接入 `HERO_DECOR`）；
 * - 搜索入口采用 Tomato 柔和圆角层级容器与 `MEDIA_ACCENT` 图标微底；
 * - 右侧快捷动作收拢进 `PtiloExpressiveActionGroup`，告别普通并排圆形按钮，激活或存在下载任务时形变为 `FEATURE_BADGE`。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)
@Composable
fun PtiloMainTopBar(
    activeTab: PtiloTab,
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    effectiveSidebar: Boolean,
    authStatus: AuthStatusDto?,
    searchQuery: String,
    activeDownloadCount: Int = 0,
    showBackButton: Boolean = false,
    subPageTitle: String? = null,
    applyStatusBarsPadding: Boolean = true,
    onBack: () -> Unit = {},
    onSearchQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onOpenSearchPage: () -> Unit,
    isSyncing: Boolean = false,
    onTriggerSync: () -> Unit = {},
    onOpenQuickReview: () -> Unit = {},
    onOpenDownloads: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onAccountClick: () -> Unit,
    workspaceBubbleSlot: (@Composable () -> Unit)? = null,
    hasActiveWorkspaceBubble: Boolean = workspaceBubbleSlot != null
) {
    val strings = LocalPtiloStrings.current
    val appFonts = LocalAppFonts.current
    val provider = LocalExpressiveShapeProvider.current
    val isPhone = windowTier == PtiloWindowTier.PHONE
    val startPadding = when {
        effectiveSidebar -> 20.dp
        ptiloNeedsMacTrafficLightInset -> 74.dp
        isPhone -> 12.dp
        else -> 20.dp
    }
    val endPadding = if (isPhone) 12.dp else 20.dp
    val showTopSearch = settings.topBarShowSearch && !settings.activeDockProfile.showsTab(PtiloTab.SEARCH) && activeTab != PtiloTab.SEARCH

    val hasGroupedActions = !effectiveSidebar &&
        (settings.navigation.topBarShowQuickReview || settings.navigation.topBarShowSync || settings.topBarShowDownloads || settings.topBarShowSettings)
    val actionCount = if (hasGroupedActions) {
        listOf(
            settings.navigation.topBarShowQuickReview,
            settings.navigation.topBarShowSync,
            settings.topBarShowDownloads,
            settings.topBarShowSettings
        ).count { it }
    } else 0

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (applyStatusBarsPadding) Modifier.statusBarsPadding() else Modifier)
    ) {
        val brandVisibility = computeMobileTopBarBrandVisibility(
            totalWidth = maxWidth,
            isPhone = isPhone,
            effectiveSidebar = effectiveSidebar,
            showBackButton = showBackButton,
            subPageTitle = subPageTitle,
            showTopSearch = showTopSearch,
            showAccount = settings.topBarShowAccount,
            actionCount = actionCount,
            hasWorkspaceBubble = hasActiveWorkspaceBubble
        )
        val showBrandInTopBar = if (settings.topBarShowLogo) {
            (!effectiveSidebar || subPageTitle != null) &&
                (subPageTitle != null || brandVisibility.showLogo || brandVisibility.showTitle)
        } else {
            subPageTitle != null
        }
        val pulseHubHost = LocalPulseHubHost.current
        val canHostMobilePulse = isPhone && !effectiveSidebar && !showBackButton && subPageTitle == null
        val activePulseCard = if (canHostMobilePulse) pulseHubHost?.currentCard() else null
        val showMobilePulsePill = canHostMobilePulse && activePulseCard != null
        val hasVisibleContent = hasVisibleMainTopBarContent(
            isPhone = isPhone,
            effectiveSidebar = effectiveSidebar,
            showBackButton = showBackButton,
            showBrandInTopBar = showBrandInTopBar,
            showHostBadge = settings.topBarShowHostBadge,
            showTopSearch = showTopSearch,
            showMobilePulsePill = showMobilePulsePill,
            hasGroupedActions = hasGroupedActions,
            hasWorkspaceBubble = workspaceBubbleSlot != null && hasActiveWorkspaceBubble,
            showAccount = settings.topBarShowAccount
        )

        if (!hasVisibleContent) {
            val emptyTopHeight = when {
                isPhone -> 0.dp
                !effectiveSidebar && ptiloNeedsMacTrafficLightInset -> 36.dp
                else -> 12.dp
            }
            Spacer(Modifier.fillMaxWidth().height(emptyTopHeight))
            return@BoxWithConstraints
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = startPadding, end = endPadding, top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            val motion = motionScheme
            AnimatedVisibility(
                visible = showBackButton,
                enter = expandHorizontally(motion.fastSpatialSpec()) +
                    fadeIn(motion.fastEffectsSpec()) +
                    scaleIn(motion.fastSpatialSpec(), initialScale = 0.82f),
                exit = shrinkHorizontally(motion.fastSpatialSpec()) +
                    fadeOut(motion.fastEffectsSpec()) +
                    scaleOut(motion.fastSpatialSpec(), targetScale = 0.82f)
            ) {
                PtiloExpressiveIconAction(
                    icon = Res.drawable.arrow_back,
                    contentDescription = "返回",
                    tooltipText = "返回",
                    onClick = onBack,
                    size = 40.dp,
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurface,
                    morphGroupKey = "topbar_back"
                )
            }

            if (settings.topBarShowLogo) {
                // 侧栏已有品牌区；根页面隐藏顶栏品牌避免重复，子页面仍显示子页标题。
                // 移动端应用标题在空间紧张时优先让位，若空间仍不足最左侧 Logo 也隐藏让位。
                val showBrandRow = (!effectiveSidebar || subPageTitle != null) &&
                    (subPageTitle != null || brandVisibility.showLogo || brandVisibility.showTitle)
                AnimatedVisibility(
                    visible = showBrandRow,
                    enter = expandHorizontally(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                    exit = shrinkHorizontally(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
                ) {
                    PtiloWorkspaceSwitcherAnchor(
                        settings = settings,
                        onUpdateSettings = null
                    ) { activeWs ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AnimatedVisibility(
                                visible = !effectiveSidebar && !showBackButton && (!isPhone || brandVisibility.showLogo),
                                enter = expandHorizontally(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                                exit = shrinkHorizontally(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
                            ) {
                                PtiloExpressiveLogo(size = if (isPhone) 30.dp else 32.dp)
                            }
                            AnimatedVisibility(
                                visible = subPageTitle != null || (!isPhone || brandVisibility.showTitle),
                                enter = expandHorizontally(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                                exit = shrinkHorizontally(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec())
                            ) {
                                val rootTitle = activeWs?.name ?: "Ptilo"
                                AnimatedContent(
                                    targetState = subPageTitle ?: rootTitle,
                                    transitionSpec = {
                                        val enteringSub = targetState != rootTitle
                                        val dir = if (enteringSub) 1 else -1
                                        (fadeIn(motion.fastEffectsSpec()) + slideInVertically(motion.fastSpatialSpec()) { it / 3 * dir })
                                            .togetherWith(fadeOut(motion.fastEffectsSpec()) + slideOutVertically(motion.fastSpatialSpec()) { -it / 3 * dir })
                                    },
                                    label = "topbar_title_transition"
                                ) { titleText ->
                                    Text(
                                        text = titleText,
                                        style = (if (isPhone) typography.titleLargeEmphasized else typography.headlineSmallEmphasized)
                                            .copy(fontFamily = appFonts.topBarTitle),
                                        color = colorScheme.primary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = if (subPageTitle != null && isPhone) Modifier.widthIn(max = 160.dp) else Modifier
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                AnimatedVisibility(
                    visible = subPageTitle != null,
                    enter = fadeIn(motion.fastEffectsSpec()) + expandHorizontally(motion.fastSpatialSpec()),
                    exit = fadeOut(motion.fastEffectsSpec()) + shrinkHorizontally(motion.fastSpatialSpec())
                ) {
                    Text(
                        text = subPageTitle.orEmpty(),
                        style = typography.titleLargeEmphasized.copy(fontFamily = appFonts.topBarTitle),
                        color = colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = if (isPhone) Modifier.widthIn(max = 160.dp) else Modifier
                    )
                }
            }

        if (settings.topBarShowHostBadge && !isPhone) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f))
            ) {
                Text(
                    text = "${windowTier.label} · ${settings.imageHostMode.displayName}",
                    style = typography.labelSmall,
                    color = colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }

        val collapseSearchToButton = showTopSearch && showMobilePulsePill && settings.navigation.pulseHubMobileCollapseSearchToButton
        val stackTightButtons = showMobilePulsePill && settings.navigation.pulseHubMobileStackButtonsWhenTight &&
            (this@BoxWithConstraints.maxWidth < 430.dp || actionCount + (if (hasActiveWorkspaceBubble) 1 else 0) >= 3)

        if (showTopSearch && !collapseSearchToButton) {
            val searchIconShape = rememberRoleMorphShape(
                role = ExpressiveShapeRole.MEDIA_ACCENT,
                groupKey = "topbar_search_icon",
                index = 0
            )
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                Surface(
                    onClick = onOpenSearchPage,
                    shape = shapes.large,
                    color = colorScheme.surfaceContainerHigh,
                    border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.32f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(if (!isPhone) Modifier.widthIn(max = 540.dp) else Modifier)
                        .height(42.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxSize().padding(start = 8.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(28.dp)
                                .clip(if (provider.settings.shapeApplyMediaAccents) searchIconShape else RoundedCornerShape(10.dp))
                                .background(colorScheme.primaryContainer.copy(alpha = 0.62f))
                        ) {
                            Icon(
                                painter = painterResource(Res.drawable.search),
                                contentDescription = "搜索",
                                tint = colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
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
            }
        } else {
            if (collapseSearchToButton) {
                PtiloExpressiveIconAction(
                    icon = Res.drawable.search,
                    contentDescription = "搜索",
                    tooltipText = "搜索",
                    onClick = onOpenSearchPage,
                    size = 40.dp,
                    iconSize = 18.dp,
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onPrimaryContainer,
                    morphGroupKey = "topbar_search_collapsed"
                )
            }
            if (showMobilePulsePill && pulseHubHost != null && activePulseCard != null) {
                PtiloMobileTopBarPulsePill(
                    host = pulseHubHost,
                    card = activePulseCard,
                    onOpenSettings = onOpenSettings,
                    modifier = Modifier.weight(1f)
                )
            } else {
                Spacer(Modifier.weight(1f))
            }
        }

        // 侧栏存在时这些操作已合并进侧栏底部，顶栏不再重复显示。
        val compactActions = if (hasGroupedActions) buildList {
            if (settings.navigation.topBarShowQuickReview) {
                add(TopBarCompactActionItem(Res.drawable.play, strings.tabQuickReview, activeTab == PtiloTab.QUICK_REVIEW, 0, onOpenQuickReview))
            }
            if (settings.navigation.topBarShowSync) {
                add(TopBarCompactActionItem(Res.drawable.backup, if (isSyncing) "同步中…" else "立即同步", isSyncing, 0, onTriggerSync))
            }
            if (settings.topBarShowDownloads) {
                add(TopBarCompactActionItem(Res.drawable.download, strings.tabDownloads, activeTab == PtiloTab.DOWNLOADS || activeDownloadCount > 0, activeDownloadCount, onOpenDownloads))
            }
            if (settings.topBarShowSettings) {
                add(TopBarCompactActionItem(if (activeTab == PtiloTab.SETTINGS) Res.drawable.settings_filled else Res.drawable.settings, strings.tabSettings, activeTab == PtiloTab.SETTINGS, 0, onOpenSettings))
            }
        } else emptyList()

        if (stackTightButtons && compactActions.isNotEmpty()) {
            PtiloMobileTopBarStackedActions(
                actions = compactActions,
                workspaceBubbleSlot = workspaceBubbleSlot
            )
        } else {
            if (hasGroupedActions) {
                PtiloExpressiveActionGroup {
                    var actionIndex = 0
                    if (settings.navigation.topBarShowQuickReview) {
                        TopBarExpressiveIconAction(
                            icon = Res.drawable.play,
                            label = strings.tabQuickReview,
                            selected = activeTab == PtiloTab.QUICK_REVIEW,
                            badgeCount = 0,
                            morphIndex = actionIndex++,
                            onClick = onOpenQuickReview
                        )
                    }

                    if (settings.navigation.topBarShowSync) {
                        TopBarExpressiveIconAction(
                            icon = Res.drawable.backup,
                            label = if (isSyncing) "同步中…" else "立即同步",
                            selected = isSyncing,
                            badgeCount = 0,
                            morphIndex = actionIndex++,
                            onClick = onTriggerSync
                        )
                    }

                    if (settings.topBarShowDownloads) {
                        TopBarExpressiveIconAction(
                            icon = Res.drawable.download,
                            label = strings.tabDownloads,
                            selected = activeTab == PtiloTab.DOWNLOADS || activeDownloadCount > 0,
                            badgeCount = activeDownloadCount,
                            morphIndex = actionIndex++,
                            onClick = onOpenDownloads
                        )
                    }

                    if (settings.topBarShowSettings) {
                        TopBarExpressiveIconAction(
                            icon = if (activeTab == PtiloTab.SETTINGS) Res.drawable.settings_filled else Res.drawable.settings,
                            label = strings.tabSettings,
                            selected = activeTab == PtiloTab.SETTINGS,
                            badgeCount = 0,
                            morphIndex = actionIndex++,
                            onClick = onOpenSettings
                        )
                    }
                }
            }

            if (workspaceBubbleSlot != null) {
                workspaceBubbleSlot()
            }
        }

        if (settings.topBarShowAccount) {
            FilledTonalButton(
                onClick = onAccountClick,
                shape = shapes.large,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = colorScheme.surfaceContainerHigh,
                    contentColor = colorScheme.onSurface
                ),
                contentPadding = PaddingValues(horizontal = if (isPhone) 8.dp else 12.dp, vertical = 6.dp),
                modifier = Modifier.height(42.dp)
            ) {
                val activeAcc = authStatus?.activeAccount
                if (activeAcc != null) {
                    PtiloAuthorAvatar(
                        avatarUrl = activeAcc.avatarUrl,
                        authorName = activeAcc.userName,
                        settings = settings,
                        size = 24.dp,
                        groupKey = "topbar_account_avatar",
                        shapeIndex = 0
                    )
                } else {
                    Icon(painterResource(Res.drawable.pfp), contentDescription = null, modifier = Modifier.size(18.dp))
                }
                if (!isPhone) {
                    Spacer(Modifier.width(6.dp))
                    Text(activeAcc?.userName ?: strings.notLoggedIn, style = typography.labelLarge)
                }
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
    morphIndex: Int,
    onClick: () -> Unit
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
        PtiloExpressiveIconAction(
            icon = icon,
            contentDescription = label,
            tooltipText = label,
            onClick = onClick,
            selected = selected,
            size = 36.dp,
            iconSize = 18.dp,
            containerColor = colorScheme.surfaceContainerHighest.copy(alpha = 0.8f),
            contentColor = colorScheme.onSurfaceVariant,
            selectedContainerColor = colorScheme.primaryContainer,
            selectedContentColor = colorScheme.onPrimaryContainer,
            morphGroupKey = "topbar_actions",
            morphIndex = morphIndex
        )
    }
}
