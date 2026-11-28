package org.nsh07.pomodoro.ui.mirror

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import org.nsh07.pomodoro.ui.ExpressiveEmptyCard
import org.nsh07.pomodoro.ui.FollowingUserPreviewCard
import org.nsh07.pomodoro.ui.PtiloFollowedUser
import org.nsh07.pomodoro.ui.PtiloScrollAwayHeader
import org.nsh07.pomodoro.ui.PtiloUserPreviewThumb
import org.ptilo.core.application.mirror.BookmarkMirrorMapper
import org.ptilo.core.application.mirror.BookmarkMirrorService
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.mirror.BookmarkFilter
import org.ptilo.core.domain.mirror.BookmarkMirrorItem
import org.ptilo.core.domain.mirror.BookmarkShelf
import org.ptilo.core.domain.mirror.BookmarkSort
import org.ptilo.core.domain.mirror.MirrorContentType
import org.ptilo.core.domain.mirror.MirrorRestrict

private const val FOLLOWING_MIRROR_PAGE_SIZE = 50

/**
 * 「我的关注」本地镜像视图（移植自 Shaft v4.9.5 `FollowingLibraryFragment`）：
 * - 支持公开/悄悄关注双书架
 * - 支持按画师昵称、@账号、UID 以及近期预览作品标签进行全量纯本地搜索
 * - 支持按关注顺序（正/倒序）、最近投稿时间（活跃/久未更新）、昵称字典序与随机漫游排序
 * - 支持按最近投稿年份与近期作品标签云多维筛选
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloFollowingMirrorContent(
    accountId: Long,
    settings: PtiloSettings,
    isPhone: Boolean,
    onSelectUser: (Long, String) -> Unit,
    onTogglePrivate: (PtiloFollowedUser) -> Unit,
    onRequestUnfollow: (PtiloFollowedUser) -> Unit,
    onRefollow: (PtiloFollowedUser) -> Unit,
    onSwitchToOnline: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val mirrorService: BookmarkMirrorService = koinInject()
    val scope = rememberCoroutineScope()
    val profile = remember { PtiloMirrorProfile.of(MirrorContentType.USER) }

    var restrict by remember { mutableStateOf(MirrorRestrict.PUBLIC) }
    val shelf = remember(accountId, restrict) { BookmarkShelf(accountId, MirrorContentType.USER, restrict) }
    var filter by remember(shelf.key) { mutableStateOf(BookmarkFilter(shelfKey = shelf.key)) }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showExportSheet by remember { mutableStateOf(false) }

    val states by remember(accountId) { mirrorService.observeStates(accountId) }.collectAsState(emptyList())
    val ownerRowCount by remember(accountId) { mirrorService.observeOwnerCount(accountId) }.collectAsState(0)
    val activeShelfKey by mirrorService.activeShelfKey.collectAsState()
    val pruneVersions by mirrorService.reconcilePruneVersions.collectAsState()

    val shelfState = remember(states, shelf.key) { states.firstOrNull { it.shelfKey == shelf.key } }
    val isActiveSyncing = activeShelfKey == shelf.key
    val pruneVersion = pruneVersions[shelf.key] ?: 0L

    var rows by remember(shelf.key) { mutableStateOf<List<BookmarkMirrorItem>>(emptyList()) }
    var totalInShelf by remember(shelf.key) { mutableIntStateOf(0) }
    var matchedCount by remember(shelf.key) { mutableIntStateOf(0) }
    var isLoading by remember(shelf.key) { mutableStateOf(true) }
    var isLoadingMore by remember(shelf.key) { mutableStateOf(false) }

    LaunchedEffect(shelf) {
        mirrorService.ensureShelf(shelf)
    }

    LaunchedEffect(filter, ownerRowCount, pruneVersion, shelfState?.updatedAt) {
        if (rows.isEmpty()) isLoading = true
        totalInShelf = runCatching { mirrorService.countOf(shelf) }.getOrDefault(0)
        matchedCount = runCatching { mirrorService.queryCount(filter) }.getOrDefault(0)
        val keepSize = maxOf(rows.size, FOLLOWING_MIRROR_PAGE_SIZE)
        rows = runCatching { mirrorService.queryRows(filter, limit = keepSize, offset = 0) }.getOrDefault(emptyList())
        isLoading = false
    }

    fun loadMore() {
        if (isLoadingMore || rows.size >= matchedCount) return
        isLoadingMore = true
        scope.launch {
            val next = runCatching {
                mirrorService.queryRows(filter, limit = FOLLOWING_MIRROR_PAGE_SIZE, offset = rows.size)
            }.getOrDefault(emptyList())
            if (next.isNotEmpty()) {
                val existingIds = rows.mapTo(HashSet()) { it.targetId }
                rows = rows + next.filter { existingIds.add(it.targetId) }
            }
            isLoadingMore = false
        }
    }

    val users = remember(rows, restrict) {
        rows.map { row -> row.toFollowedUser(isPrivate = restrict == MirrorRestrict.PRIVATE) }
    }

    PtiloScrollAwayHeader(
        enabled = users.isNotEmpty() && !isLoading,
        resetKey = Triple(shelf.key, filter.hasAnyCondition, users.isEmpty()),
        modifier = modifier.fillMaxSize(),
        header = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 6.dp)) {
                PtiloMirrorControlBar(
                    profile = profile,
                    restrict = restrict,
                    filter = filter,
                    shelfState = shelfState,
                    isActiveSyncing = isActiveSyncing,
                    totalInShelf = totalInShelf,
                    matchedCount = matchedCount,
                    onSelectRestrict = { restrict = it },
                    onKeywordChange = { kw -> filter = filter.copy(keyword = kw) },
                    onQuickToggleReverse = {
                        val nextSort = if (filter.sort == BookmarkSort.BOOKMARK_NEWEST) {
                            BookmarkSort.BOOKMARK_OLDEST
                        } else {
                            BookmarkSort.BOOKMARK_NEWEST
                        }
                        filter = filter.copy(sort = nextSort)
                    },
                    onOpenFilterSheet = { showFilterSheet = true },
                    onClearFilter = { filter = BookmarkFilter(shelfKey = shelf.key, sort = filter.sort) },
                    onSyncNow = { mirrorService.syncNow(shelf) },
                    onRebuildShelf = { mirrorService.rebuildShelf(shelf) },
                    onSwitchToOnline = onSwitchToOnline
                )
                if (matchedCount > 0) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                        FilledTonalButton(
                            onClick = { showExportSheet = true },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                        ) {
                            Text("导出当前关注 ($matchedCount)")
                        }
                    }
                }
            }
        },
        content = {
            Box(modifier = Modifier.fillMaxSize()) {
                when {
                    isLoading && users.isEmpty() -> {
                        Box(Modifier.fillMaxSize(), Alignment.Center) {
                            ContainedLoadingIndicator(
                                modifier = Modifier.semantics { contentDescription = "正在加载关注本地镜像" }
                            )
                        }
                    }
                    users.isEmpty() -> {
                        ExpressiveEmptyCard(
                            title = if (filter.hasAnyCondition) profile.emptyFilteredTitle else profile.emptyTitle,
                            subtitle = when {
                                filter.hasAnyCondition -> "可以尝试清空筛选条件或更换画师名/标签关键词。"
                                isActiveSyncing -> "正在后台静默同步你的关注列表，稍候自动显示。"
                                else -> "点击「立即同步」将关注画师列表镜像到本地，支持按名字和作品标签极速搜索。"
                            },
                            actionLabel = if (filter.hasAnyCondition) "清空筛选" else "立即同步",
                            onAction = {
                                if (filter.hasAnyCondition) {
                                    filter = BookmarkFilter(shelfKey = shelf.key)
                                } else {
                                    mirrorService.syncNow(shelf)
                                }
                            }
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(users, key = { it.id }) { user ->
                                FollowingUserPreviewCard(
                                    user = user,
                                    settings = settings,
                                    isPhone = isPhone,
                                    onSelectUser = { onSelectUser(user.id, user.name) },
                                    onTogglePrivate = { onTogglePrivate(user) },
                                    onRequestUnfollow = { onRequestUnfollow(user) },
                                    onRefollow = { onRefollow(user) }
                                )
                            }
                            if (users.size < matchedCount) {
                                item(key = "mirror_load_more") {
                                    Box(
                                        modifier = Modifier.fillMaxWidth(),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        FilledTonalButton(
                                            onClick = ::loadMore,
                                            enabled = !isLoadingMore,
                                            shape = CircleShape,
                                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)
                                        ) {
                                            Text(if (isLoadingMore) "正在加载..." else "加载更多（已显示 ${users.size} / $matchedCount 位）")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    )

    if (showFilterSheet) {
        PtiloMirrorFilterSheet(
            profile = profile,
            initialFilter = filter,
            loadCount = { mirrorService.queryCount(it) },
            loadTagFacets = { mirrorService.queryTagFacets(it, limit = 60) },
            loadAuthorFacets = { emptyList() },
            loadYearFacets = { mirrorService.queryYearFacets(it) },
            onApply = { applied ->
                filter = applied
                showFilterSheet = false
            },
            onDismiss = { showFilterSheet = false }
        )
    }

    if (showExportSheet) {
        PtiloFollowingExportSheet(
            shelfLabel = restrict.exportShelfTitle(),
            isPartialSync = shelfState?.isFirstSyncDone != true,
            loadRows = { loadMirrorFollowingExportRows(mirrorService, filter) },
            onShowMessage = onShowMessage,
            onDismiss = { showExportSheet = false }
        )
    }
}

private fun BookmarkMirrorItem.toFollowedUser(isPrivate: Boolean): PtiloFollowedUser {
    val payload = BookmarkMirrorMapper.decodeUserPreviewPayload(payloadJson)
    if (payload != null) {
        return PtiloFollowedUser(
            id = payload.userId,
            name = payload.name.ifBlank { title },
            account = payload.account,
            avatarUrl = payload.avatarUrl,
            previewThumbs = payload.previewWorks.take(3).map { w ->
                PtiloUserPreviewThumb(
                    id = w.id,
                    title = w.title,
                    imageUrl = w.imageUrl,
                    isNovel = w.isNovel
                )
            },
            isFollowed = payload.isFollowed,
            isPrivate = isPrivate
        )
    }
    return PtiloFollowedUser(
        id = targetId,
        name = title,
        account = "id_$targetId",
        avatarUrl = "",
        isFollowed = true,
        isPrivate = isPrivate
    )
}
