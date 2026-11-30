package org.nsh07.pomodoro.ui.source

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.ExpressiveEmptyCard
import org.nsh07.pomodoro.ui.FeedLayoutDestination
import org.nsh07.pomodoro.ui.LocalPtiloUpdateSettings
import org.nsh07.pomodoro.ui.PtiloArtworkFeedLayout
import org.nsh07.pomodoro.ui.PtiloCenteredStatusBox
import org.nsh07.pomodoro.ui.PtiloFeedLayoutSwitch
import org.nsh07.pomodoro.ui.PtiloScrollAwayHeader
import org.nsh07.pomodoro.ui.PtiloWindowTier
import org.nsh07.pomodoro.ui.booru.PtiloSubscriptionCenterDialog
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.domain.MuteFilterContext
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.source.BooruSiteConfig
import org.ptilo.infrastructure.booru.MultiSourceSubscriptionEngine
import org.ptilo.infrastructure.booru.UnifiedMultiSourceSearchEngine

/**
 * BooruFlow 多图源发现页（替代直接把搜索当主页）：
 * - 顶部用紧凑下拉列表切换图源（Yande.re / Konachan / Danbooru / AIBooru / Gelbooru / Wallhaven / Anime-Pictures）；
 * - 按当前站点真实能力（`capabilities.gallery.supportsPopular`）动态展示「最新」与「今日/本周/本月热门」频道；
 * - 下方直接复用共享 `PtiloArtworkFeedLayout`（以 `MediaKey` 为稳定键）、`PtiloSidePanelInspector` 与 `WorkspaceManager` 画师气泡。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SharedBooruDiscoverView(
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    selectedKey: MediaKey?,
    bottomPadding: Dp,
    onSelectArtwork: (PtiloArtworkItem) -> Unit,
    onQuickDownloadArtwork: (PtiloArtworkItem) -> Unit,
    feedProvider: (suspend (BooruSiteConfig, SharedDiscoverFeedMode, String?) -> SharedSourceSearchOutcome)? = null
) {
    val scope = rememberCoroutineScope()
    val enabledSites = remember(settings.ptiloExtensions.booru) {
        settings.ptiloExtensions.booru.enabledSites()
    }
    var activeSiteId by rememberSaveable(enabledSites.map { it.id }) {
        mutableStateOf(enabledSites.firstOrNull()?.id.orEmpty())
    }
    val activeSite = remember(activeSiteId, enabledSites) {
        enabledSites.firstOrNull { it.id == activeSiteId } ?: enabledSites.firstOrNull()
    }
    val capabilities = remember(activeSite) {
        activeSite?.let { SharedMultiSourceSearchAdapter.booruRegistry.capabilitiesFor(it) }
    }
    val availableModes = remember(capabilities) {
        if (capabilities?.gallery?.supportsPopular == true) {
            listOf(
                SharedDiscoverFeedMode.LATEST,
                SharedDiscoverFeedMode.POPULAR_DAY,
                SharedDiscoverFeedMode.POPULAR_WEEK,
                SharedDiscoverFeedMode.POPULAR_MONTH
            )
        } else {
            listOf(SharedDiscoverFeedMode.LATEST)
        }
    }
    var activeMode by remember(activeSite?.id, availableModes) {
        mutableStateOf(availableModes.first())
    }
    var items by remember(activeSite?.id, activeMode) { mutableStateOf<List<PtiloArtworkItem>>(emptyList()) }
    var nextCursor by remember(activeSite?.id, activeMode) { mutableStateOf<String?>(null) }
    var loading by remember(activeSite?.id, activeMode) { mutableStateOf(false) }
    var error by remember(activeSite?.id, activeMode) { mutableStateOf<String?>(null) }
    var warnings by remember(activeSite?.id, activeMode) { mutableStateOf<List<String>>(emptyList()) }

    fun load(reset: Boolean) {
        val site = activeSite ?: return
        if (loading) return
        scope.launch {
            loading = true
            error = null
            val cursor = if (reset) null else nextCursor
            val outcome = feedProvider?.invoke(site, activeMode, cursor)
                ?: SharedMultiSourceSearchAdapter.fetchDiscoverFeed(
                    site = site,
                    mode = activeMode,
                    cursor = cursor,
                    settings = settings,
                    limit = 30
                )
            if (outcome.response.ok) {
                val incoming = outcome.response.data?.items.orEmpty()
                items = if (reset) incoming else (items + incoming).distinctBy { it.canonicalKey }
                nextCursor = outcome.response.data?.nextCursor?.takeIf { it.isNotBlank() && it != cursor }
                warnings = outcome.warnings
            } else {
                error = outcome.response.error?.message ?: "加载失败"
            }
            loading = false
        }
    }

    LaunchedEffect(activeSite?.id, activeMode) {
        if (activeSite != null) load(reset = true)
    }

    val horizontalPad = when (windowTier) {
        PtiloWindowTier.PHONE -> 12.dp
        PtiloWindowTier.TABLET -> 18.dp
        PtiloWindowTier.DESKTOP -> 24.dp
    }
    val gridMinDp = when (windowTier) {
        PtiloWindowTier.PHONE -> settings.cardMinWidthDp.coerceIn(135, 165).dp
        PtiloWindowTier.TABLET -> settings.cardMinWidthDp.coerceIn(150, 200).dp
        PtiloWindowTier.DESKTOP -> settings.cardMinWidthDp.coerceIn(140, 320).dp
    }
    val spacing = when (windowTier) {
        PtiloWindowTier.PHONE -> 8.dp
        PtiloWindowTier.TABLET -> 10.dp
        PtiloWindowTier.DESKTOP -> 12.dp
    }

    if (activeSite == null) {
        ExpressiveEmptyCard(
            title = "暂无已启用的图源",
            subtitle = "请前往「设置 → 多图源、账号与网络」启用至少一个站点。",
            actionLabel = null,
            onAction = {}
        )
        return
    }

    PtiloScrollAwayHeader(
        enabled = true,
        resetKey = activeSite.id to activeMode,
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        header = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SharedSourceSelectorDropdown(
                        activeSourceId = activeSite.id,
                        includePixiv = false,
                        includeUnified = false,
                        enabledBooruSites = enabledSites,
                        onSelectSource = { activeSiteId = it }
                    )
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        items(availableModes, key = { it.name }) { mode ->
                            FilterChip(
                                selected = activeMode == mode,
                                onClick = { activeMode = mode },
                                label = { Text(mode.label, maxLines = 1) },
                                shape = CircleShape
                            )
                        }
                    }
                    PtiloFeedLayoutSwitch(FeedLayoutDestination.DISCOVER, settings)
                    FilledTonalButton(
                        onClick = { load(reset = true) },
                        enabled = !loading,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp)
                    ) { Text("刷新", style = typography.labelMedium) }
                }
                SharedSearchWarningsBanner(warnings = warnings)
            }
        },
        content = {
            Box(Modifier.fillMaxSize()) {
                when {
                    loading && items.isEmpty() -> PtiloCenteredStatusBox(bottomPadding = bottomPadding) {
                        ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载发现流" })
                    }
                    error != null && items.isEmpty() -> ExpressiveEmptyCard(
                        title = "${activeSite.displayName} 加载失败",
                        subtitle = error.orEmpty(),
                        actionLabel = "重试",
                        onAction = { load(reset = true) }
                    )
                    items.isEmpty() -> ExpressiveEmptyCard(
                        title = "暂无作品",
                        subtitle = "当前站点频道暂无可展示作品，可切换其他站点或频道。",
                        actionLabel = "刷新",
                        onAction = { load(reset = true) }
                    )
                    else -> PtiloArtworkFeedLayout(
                        items = items,
                        settings = settings,
                        layoutMode = settings.discoverFeedLayout,
                        selectedKey = selectedKey,
                        bottomPadding = bottomPadding,
                        hasMore = nextCursor != null,
                        isLoading = loading,
                        minCardWidth = gridMinDp,
                        spacing = spacing,
                        autoLoadMore = true,
                        onLoadMore = { load(reset = false) },
                        onSelectArtwork = onSelectArtwork,
                        onQuickDownload = onQuickDownloadArtwork,
                        loadMoreLabel = "加载更多作品",
                        muteContext = MuteFilterContext.DISCOVER
                    )
                }
            }
        }
    )
}

/**
 * BooruFlow 动态页（类 Pixiv 关注动态体验）：
 * - 聚合你关注的所有画师（在画师气泡点「关注」自动本地保存并随设置同步）与订阅标签的最新更新；
 * - 复用共享 `PtiloScrollAwayHeader` 与 `PtiloArtworkFeedLayout`，支持按关注对象筛选与管理。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun SharedBooruFollowingView(
    settings: PtiloSettings,
    windowTier: PtiloWindowTier,
    selectedKey: MediaKey?,
    bottomPadding: Dp,
    onSelectArtwork: (PtiloArtworkItem) -> Unit,
    onQuickDownloadArtwork: (PtiloArtworkItem) -> Unit,
    onOpenDiscover: () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val updateSettings = LocalPtiloUpdateSettings.current
    val enabledSites = remember(settings.ptiloExtensions.booru) {
        settings.ptiloExtensions.booru.enabledSites()
    }
    val subscriptions = settings.ptiloExtensions.subscriptions.subscriptions
    var selectedSubId by rememberSaveable { mutableStateOf<String?>(null) }
    var showManageDialog by remember { mutableStateOf(false) }

    val activeSubscriptions = remember(subscriptions, selectedSubId) {
        val id = selectedSubId
        if (id == null) subscriptions.filterNot { it.paused }
        else subscriptions.filter { it.id == id }
    }

    var items by remember { mutableStateOf<List<PtiloArtworkItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var warnings by remember { mutableStateOf<List<String>>(emptyList()) }

    fun refresh() {
        if (loading) return
        if (activeSubscriptions.isEmpty()) {
            items = emptyList()
            error = null
            warnings = emptyList()
            return
        }
        scope.launch {
            loading = true
            error = null
            val outcome = SharedMultiSourceSearchAdapter.fetchFollowingFeed(
                subscriptions = activeSubscriptions,
                settings = settings
            )
            if (outcome.response.ok) {
                items = outcome.response.data?.items.orEmpty()
                warnings = outcome.warnings
            } else {
                error = outcome.response.error?.message ?: "加载动态失败"
            }
            loading = false
        }
    }

    LaunchedEffect(activeSubscriptions.map { "${it.id}:${it.query}:${it.paused}" }) {
        refresh()
    }

    val horizontalPad = when (windowTier) {
        PtiloWindowTier.PHONE -> 12.dp
        PtiloWindowTier.TABLET -> 18.dp
        PtiloWindowTier.DESKTOP -> 24.dp
    }
    val gridMinDp = when (windowTier) {
        PtiloWindowTier.PHONE -> settings.cardMinWidthDp.coerceIn(135, 165).dp
        PtiloWindowTier.TABLET -> settings.cardMinWidthDp.coerceIn(150, 200).dp
        PtiloWindowTier.DESKTOP -> settings.cardMinWidthDp.coerceIn(140, 320).dp
    }
    val spacing = when (windowTier) {
        PtiloWindowTier.PHONE -> 8.dp
        PtiloWindowTier.TABLET -> 10.dp
        PtiloWindowTier.DESKTOP -> 12.dp
    }

    PtiloScrollAwayHeader(
        enabled = true,
        resetKey = selectedSubId,
        modifier = Modifier.fillMaxSize().padding(horizontal = horizontalPad),
        header = {
            Column(
                modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "关注动态",
                            style = typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "共 ${subscriptions.size} 个关注 · 不支持云端关注的站点由本地持久化并随配置同步",
                            style = typography.labelSmall,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    PtiloFeedLayoutSwitch(FeedLayoutDestination.FOLLOWING, settings)
                    AssistChip(
                        onClick = { showManageDialog = true },
                        label = { Text("管理关注", maxLines = 1) },
                        shape = CircleShape
                    )
                    FilledTonalButton(
                        onClick = { refresh() },
                        enabled = !loading && activeSubscriptions.isNotEmpty(),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier.height(36.dp)
                    ) { Text("刷新", style = typography.labelMedium) }
                }

                if (subscriptions.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        item(key = "all_following") {
                            FilterChip(
                                selected = selectedSubId == null,
                                onClick = { selectedSubId = null },
                                label = { Text("全部关注 (${subscriptions.count { !it.paused }})", maxLines = 1) },
                                shape = CircleShape
                            )
                        }
                        items(subscriptions, key = { it.id }) { sub ->
                            FilterChip(
                                selected = selectedSubId == sub.id,
                                onClick = { selectedSubId = sub.id },
                                label = { Text(sub.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                shape = CircleShape
                            )
                        }
                    }
                }
                SharedSearchWarningsBanner(warnings = warnings)
            }
        },
        content = {
            Box(Modifier.fillMaxSize()) {
                when {
                    subscriptions.isEmpty() -> ExpressiveEmptyCard(
                        title = "还没有关注的画师或标签",
                        subtitle = "在发现页点开任意画师气泡并点击「关注」，或点击下方按钮添加关注订阅，最新作品会自动汇聚到这里（不支持云端关注的站点会由本地保存并随配置同步）。",
                        actionLabel = "添加关注 / 订阅",
                        onAction = { showManageDialog = true }
                    )
                    loading && items.isEmpty() -> PtiloCenteredStatusBox(bottomPadding = bottomPadding) {
                        ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载关注动态" })
                    }
                    error != null && items.isEmpty() -> ExpressiveEmptyCard(
                        title = "加载动态失败",
                        subtitle = error.orEmpty(),
                        actionLabel = "重试",
                        onAction = { refresh() }
                    )
                    items.isEmpty() -> ExpressiveEmptyCard(
                        title = "暂无最新动态",
                        subtitle = "当前关注的画师或标签暂无匹配作品，可刷新或去发现页逛逛。",
                        actionLabel = "去发现页",
                        onAction = onOpenDiscover
                    )
                    else -> PtiloArtworkFeedLayout(
                        items = items,
                        settings = settings,
                        layoutMode = settings.followingFeedLayout,
                        selectedKey = selectedKey,
                        bottomPadding = bottomPadding,
                        hasMore = false,
                        isLoading = loading,
                        minCardWidth = gridMinDp,
                        spacing = spacing,
                        onSelectArtwork = onSelectArtwork,
                        onQuickDownload = onQuickDownloadArtwork,
                        muteContext = MuteFilterContext.FOLLOWING
                    )
                }
            }
        }
    )

    if (showManageDialog) {
        val siteById = remember(enabledSites) { enabledSites.associateBy { it.id } }
        val subEngine = remember {
            MultiSourceSubscriptionEngine(
                unifiedSearchEngine = UnifiedMultiSourceSearchEngine(
                    booruRegistry = SharedMultiSourceSearchAdapter.booruRegistry
                )
            )
        }
        PtiloSubscriptionCenterDialog(
            settings = settings,
            availableSourceIds = enabledSites.map { it.id },
            siteById = siteById,
            subscriptionEngine = subEngine,
            onUpdateSettings = { updated -> updateSettings?.invoke(updated) },
            onOpenSubscriptionQuery = { showManageDialog = false },
            onDismiss = { showManageDialog = false }
        )
    }
}
