package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.novelfeed.NovelNavigation
import org.ptilo.core.application.migrateBookmarkTag
import org.ptilo.core.contracts.IllustSummaryDto

@Composable
internal fun rememberTagExplorer(
    navigation: NovelNavigation?, novel: Boolean, restrict: String, enabled: Boolean,
    openIllust: ((IllustSummaryDto) -> Unit)?, onBrowse: (String) -> Unit
): TagExplorerSession {
    val account = navigation?.accountId
    val pixiv = navigation?.pixiv
    val scope = rememberCoroutineScope()
    val local by PtiloFavoriteTagStore.tags.collectAsState()
    val muted by PtiloMuteStore.mutedTags.collectAsState()
    var official by remember(account, novel, restrict) { mutableStateOf(emptyList<ExplorerTag>()) }
    var refresh by remember { mutableIntStateOf(0) }
    var fetching by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var query by rememberSaveable(account) { mutableStateOf("") }
    var index by rememberSaveable { mutableStateOf(false) }
    var letter by rememberSaveable { mutableStateOf<String?>(null) }
    var selection by remember(account, novel, restrict, enabled) { mutableStateOf(setOf<String>()) }
    var edit by remember(account, novel, restrict, enabled) { mutableStateOf<Boolean?>(null) }
    var inspect by remember(account, novel, restrict, enabled) { mutableStateOf<ExplorerTag?>(null) }
    val all = remember(local, muted, official) {
        val mutedKeys = muted.mapTo(hashSetOf()) { normalizeTagKey(it.tag) }
        local.map { (key, name) -> ExplorerTag(name, isMuted = key in mutedKeys) } + official
    }
    val visible = remember(all, query) { filterExplorerTags(all, query) }
    val selected = remember(all, selection) { all.filter { it.key in selection } }
    val currentAccount by rememberUpdatedState(account)
    LaunchedEffect(enabled, account, novel, restrict, refresh) {
        if (enabled && account != null && pixiv != null) {
            fetching = true
            loadError = false
            try {
                official = pixiv.readOfficialTagCatalog(if (novel) "novel" else "illust", restrict)
                    .map { ExplorerTag(it.name, it.count) }
            } catch (e: Exception) {
                ensureActive()
                loadError = true
            } finally {
                fetching = false
            }
        }
    }
    var work by remember(inspect) { mutableStateOf<TagRepresentative?>(null) }
    var resolving by remember(inspect) { mutableStateOf(inspect != null) }
    LaunchedEffect(inspect, account, novel, restrict) {
        val tag = inspect ?: return@LaunchedEffect
        try {
            work = PtiloTagRepresentativeStore.resolve(pixiv, account, tag.name, tag.official, novel, restrict)
        } catch (e: Exception) {
            ensureActive()
        } finally {
            resolving = false
        }
    }
    fun applyEdits(tags: List<ExplorerTag>, renameTo: String?) {
        edit = null
        if (busy) return
        busy = true
        message = null
        scope.launch {
            val locals = tags.filterNot { it.official }
            val remote = tags.filter { it.official }
            val completed = mutableSetOf<String>()
            if (locals.isNotEmpty()) {
                PtiloFavoriteTagStore.setFavorite(locals.map { it.name }, false)
                completed += locals.map { it.key }
            }
            try {
                var failures = 0
                for (tag in remote) {
                    if (pixiv == null || account == null || currentAccount != account) break
                    val result = pixiv.migrateBookmarkTag(tag.name, renameTo, restrict,
                        workType = if (novel) "novel" else "illust", requestDelayMs = 200L,
                        isCancelled = { currentAccount != account }).data
                    ensureActive()
                    if (result == null || result.failed > 0 || result.cancelled) failures++
                    else completed += tag.key
                    runCatching { PtiloTagRepresentativeStore.forgetOfficial(account, novel, restrict, tag.name) }
                }
                if (currentAccount == account) {
                    selection = selection - completed
                    if (remote.isNotEmpty()) refresh++
                    message = if (failures > 0) "$failures 个分类未完全更新，可重试。"
                        else if (renameTo != null) "已重命名" else "已删除 ${completed.size} 个标签"
                }
            } finally {
                busy = false
            }
        }
    }
    if (enabled && edit != null && selected.isNotEmpty()) ExplorerEditDialog(selected, edit == true, { edit = null }) {
        applyEdits(selected, it)
    }
    if (enabled) inspect?.let { tag ->
        val uri = androidx.compose.ui.platform.LocalUriHandler.current
        ExplorerRepresentativeDialog(tag, work, resolving, navigation?.settings ?: org.ptilo.core.domain.PtiloSettings(),
            onDismiss = { inspect = null }, onOpenWork = { item ->
                val id = item.workId
                if (id != null && item.novel && navigation != null) {
                    inspect = null
                    navigation.open(id, null)
                } else if (id != null && pixiv != null && openIllust != null) {
                    inspect = null
                    scope.launch { pixiv.getIllustrationInfo(id).data?.let(openIllust) ?: run { message = "无法打开代表作品" } }
                } else if (id != null) uri.openUri("https://www.pixiv.net/${if (item.novel) "novel/show.php?id=" else "artworks/"}$id")
            }, onBrowse = if (tag.official) {{ inspect = null; onBrowse(tag.name) }} else null)
    }
    return TagExplorerSession(
        visible = visible, query = query, index = index, letter = letter, selection = selection, selected = selected,
        total = all.size, maxCount = official.maxOfOrNull { it.count ?: 0 } ?: 0, busy = busy,
        status = message ?: when { fetching -> "正在载入 Pixiv 分类…"; loadError -> "Pixiv 分类载入失败"; else -> null },
        retry = if (loadError) {{ refresh++ }} else null,
        onQuery = { query = it; letter = null }, onIndex = { index = it; letter = null }, onLetter = { letter = it },
        onSelect = { tag -> if (!busy) selection = if (tag.key in selection) selection - tag.key else selection + tag.key },
        onClear = { selection = emptySet() }, onInspect = { inspect = selected.singleOrNull() }, onEdit = { edit = it }
    )
}

internal data class TagExplorerSession(
    val visible: List<ExplorerTag>, val query: String, val index: Boolean, val letter: String?,
    val selection: Set<String>, val selected: List<ExplorerTag>, val total: Int, val maxCount: Int,
    val busy: Boolean, val status: String?, val retry: (() -> Unit)?,
    val onQuery: (String) -> Unit, val onIndex: (Boolean) -> Unit, val onLetter: (String?) -> Unit,
    val onSelect: (ExplorerTag) -> Unit, val onClear: () -> Unit, val onInspect: () -> Unit, val onEdit: (Boolean) -> Unit
)

internal fun LazyListScope.tagExplorer(session: TagExplorerSession) {
    item(key = "explorer-search") {
        ExplorerSearchBar(session.query, session.onQuery, session.index, session.onIndex)
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${session.visible.size} / ${session.total} 个 · 原始标签与 Pixiv 收藏分类",
                modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis
            )
            if (session.index && session.visible.isNotEmpty()) ExplorerIndexMenu(
                session.visible.map { explorerIndexKey(it.name) }.distinct().sorted(), session.letter, session.onLetter)
        }
    }
    if (session.index) {
        explorerIndex(session.visible.filter { session.letter == null || explorerIndexKey(it.name) == session.letter },
            session.selection, session.onSelect)
    } else {
        val (original, official) = session.visible.partition { !it.official }
        explorerCloudSection("original", "收藏的原始标签", original, session)
        explorerCloudSection("pixiv", "Pixiv 收藏分类", official.sortedByDescending { it.count }, session)
    }
    item(key = "explorer-status") {
        session.status?.let { ManagementStatus(it) }
        session.retry?.let { TextButton(onClick = it) { Text("重试") } }
        if (session.visible.isEmpty() && session.status == null) {
            ManagementStatus(if (session.query.isNotBlank()) "没有匹配的标签" else "还没有收藏标签")
        }
    }
}


private fun LazyListScope.explorerCloudSection(id: String, title: String, tags: List<ExplorerTag>, session: TagExplorerSession) {
    if (tags.isEmpty()) return
    item(key = "cloud-title:$id") {
        Text(title, modifier = Modifier.padding(top = 12.dp, bottom = 2.dp),
            style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    items(tags.chunked(24), key = { "$id:${it.first().key}" }) { page ->
        ExplorerCloudPage(page, session.maxCount, session.selection, session.onSelect)
    }
}
