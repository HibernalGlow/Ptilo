package org.nsh07.pomodoro.ui

import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.novelfeed.NovelNavigation
import org.ptilo.core.application.*
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse

internal enum class OfficialFavoriteTab(val label: String) { TAGS("标签"), ARTISTS("画师"), WORKS("作品") }

internal data class OfficialFavoriteRow(
    val key: String,
    val title: String,
    val subtitle: String,
    val open: (() -> Unit)? = null,
    val remove: (suspend () -> PtiloResponse<*>)? = null
)

@Composable
internal fun PtiloOfficialFavoritesPane(bottomPadding: Dp, onBack: (() -> Unit)?, header: @Composable () -> Unit) {
    val navigation = LocalNovelNavigation.current
    val openIllust = LocalOpenManagedBookmark.current
    val accountId = navigation?.accountId
    var tab by rememberSaveable(accountId) { mutableStateOf(OfficialFavoriteTab.TAGS) }
    var novel by rememberSaveable(accountId) { mutableStateOf(false) }
    var privateShelf by rememberSaveable(accountId) { mutableStateOf(false) }
    var tag by rememberSaveable(accountId) { mutableStateOf("") }
    val restrict = if (privateShelf) "private" else "public"

    val explorer = rememberTagExplorer(navigation, novel, restrict, tab == OfficialFavoriteTab.TAGS, openIllust) {
        tag = it
        tab = OfficialFavoriteTab.WORKS
    }
    val page = key(accountId, tab, restrict, if (tab == OfficialFavoriteTab.ARTISTS) false else novel, tag) {
        rememberOfficialFavoritesPage(
            enabled = tab != OfficialFavoriteTab.TAGS && accountId != null && navigation != null,
            load = { cursor ->
                loadOfficialFavorites(checkNotNull(navigation), tab, novel, restrict, tag, cursor, openIllust)
            }
        )
    }

    val selectionBar: (@Composable () -> Unit)? = if (tab == OfficialFavoriteTab.TAGS && explorer.selected.isNotEmpty()) {{
        ExplorerSelectionBar(explorer.selected, explorer.busy, explorer.onClear, explorer.onInspect, explorer.onEdit)
    }} else null
    DetailPaneScaffold(
        title = if (tab == OfficialFavoriteTab.TAGS) "标签探索器" else LocalPtiloStrings.current.catMuteTitle,
        subtitle = if (tab == OfficialFavoriteTab.TAGS) "收藏标签的个人索引" else "Pixiv 账号收藏",
        bottomPadding = bottomPadding,
        onBack = onBack,
        footer = selectionBar
    ) {
        item(key = "management-header") { header() }
        item(key = "favorite-filters") {
            OfficialFavoriteFilters(
                tab, novel, privateShelf, tag,
                onTab = { if (!explorer.busy) { tab = it; tag = "" } },
                onNovel = { novel = it; tag = "" },
                onPrivate = { privateShelf = it; tag = "" },
                onClearTag = { tag = "" },
                filterEnabled = accountId != null && !explorer.busy
            )
        }
        if (tab == OfficialFavoriteTab.TAGS) {
            tagExplorer(explorer)
            if (accountId == null && navigation != null) item(key = "official-tags-login") {
                TextButton(onClick = navigation.login) { Text("登录后查看 Pixiv 分类") }
            }
        } else if (accountId == null || navigation == null) {
            item {
                ManagementStatus("登录 Pixiv 后即可管理收藏")
                if (navigation != null) Button(onClick = navigation.login) { Text("登录 Pixiv") }
            }
        } else {
            items(page.rows, key = { it.key }) { row ->
                OfficialFavoriteListItem(
                    row = row,
                    actionLabel = if (tab == OfficialFavoriteTab.ARTISTS) "取消关注" else "取消收藏",
                    allowRemoval = !page.busy,
                    onRemove = { page.remove(row) }
                )
            }
            item(key = "favorite-status") {
                when {
                    page.busy -> ManagementStatus("处理中…")
                    page.error != null -> {
                        ManagementStatus(page.error.orEmpty())
                        if (page.canLoad) TextButton(onClick = page.loadMore) { Text("重试加载") }
                    }
                    page.rows.isEmpty() && !page.canLoad -> ManagementStatus("暂无${tab.label}")
                    page.canLoad -> TextButton(onClick = page.loadMore) { Text("加载更多") }
                }
            }
        }
    }

}

private data class OfficialFavoritesPage(
    val rows: List<OfficialFavoriteRow>, val busy: Boolean, val error: String?, val canLoad: Boolean,
    val loadMore: () -> Unit, val remove: (OfficialFavoriteRow) -> Unit
)

@Composable
private fun rememberOfficialFavoritesPage(
    enabled: Boolean,
    load: suspend (String?) -> PagedResult<OfficialFavoriteRow>
): OfficialFavoritesPage {
    val latestLoad by rememberUpdatedState(load)
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf(emptyList<OfficialFavoriteRow>()) }
    var cursor by remember { mutableStateOf<String?>(null) }
    val seen = remember { mutableSetOf<String>() }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var canLoad by remember { mutableStateOf(true) }

    fun loadMore() {
        if (!enabled || busy || !canLoad) return
        busy = true
        error = null
        scope.launch {
            try {
                val page = latestLoad(cursor)
                ensureActive()
                rows = (rows + page.items).distinctBy { it.key }
                cursor = page.nextCursor?.takeIf { seen.add(it) }
                canLoad = cursor != null
            } catch (e: Exception) {
                ensureActive()
                error = e.message ?: "加载失败"
            } finally {
                busy = false
            }
        }
    }

    LaunchedEffect(enabled) { loadMore() }
    return OfficialFavoritesPage(rows, busy, error, canLoad, ::loadMore) { row ->
        val remove = row.remove
        if (!busy && remove != null) {
            busy = true
            error = null
            scope.launch {
                try {
                    val response = remove()
                    ensureActive()
                    if (response.ok) rows = rows.filterNot { it.key == row.key }
                    else error = response.error?.message ?: "操作失败"
                } catch (e: Exception) {
                    ensureActive()
                    error = e.message ?: "操作失败"
                } finally {
                    busy = false
                }
            }
        }
    }
}

private suspend fun loadOfficialFavorites(
    navigation: NovelNavigation,
    tab: OfficialFavoriteTab,
    novel: Boolean,
    restrict: String,
    tag: String,
    cursor: String?,
    openIllust: ((org.ptilo.core.contracts.IllustSummaryDto) -> Unit)?
): PagedResult<OfficialFavoriteRow> {
    val pixiv = navigation.pixiv
    return when (tab) {
        OfficialFavoriteTab.TAGS -> PagedResult(emptyList())
        OfficialFavoriteTab.ARTISTS -> pixiv.getFollowingUsers(navigation.accountId, restrict, cursor = cursor).mapPage {
            OfficialFavoriteRow("artist:${it.id}", it.name, "@${it.account}",
                open = { navigation.author(it.id, it.name) }, remove = { pixiv.unfollowUser(it.id) })
        }
        OfficialFavoriteTab.WORKS -> if (novel) {
            pixiv.listOfficialNovelBookmarks(restrict, tag, cursor = cursor).mapPage {
                OfficialFavoriteRow("novel:${it.id}", it.title, it.authorName,
                    open = { navigation.open(it.id, null) }, remove = { pixiv.removeNovelBookmark(it.id) })
            }
        } else {
            pixiv.listOfficialIllustBookmarks(restrict, tag, cursor = cursor).mapPage {
                OfficialFavoriteRow("illust:${it.id}", it.title, it.authorName,
                    open = openIllust?.let { open -> { open(it) } }, remove = { pixiv.removeBookmark(it.id) })
            }
        }
    }
}

private fun <T> PtiloResponse<PagedResult<T>>.mapPage(transform: (T) -> OfficialFavoriteRow): PagedResult<OfficialFavoriteRow> {
    val page = data ?: error(error?.message ?: "无法读取 Pixiv 数据")
    return PagedResult(page.items.map(transform), page.nextCursor)
}
