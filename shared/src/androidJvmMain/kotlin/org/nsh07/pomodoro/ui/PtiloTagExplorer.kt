package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import org.ptilo.core.domain.PtiloSettings

@Composable
internal fun rememberTagExplorer(
    navigation: NovelNavigation?, novel: Boolean, restrict: String, enabled: Boolean,
    openIllust: ((IllustSummaryDto) -> Unit)?, onBrowse: (String) -> Unit
): TagExplorerSession {
    val account = navigation?.accountId
    val pixiv = navigation?.pixiv
    val settings = navigation?.settings ?: PtiloSettings()
    val scope = rememberCoroutineScope()
    val local by PtiloFavoriteTagStore.tags.collectAsState()
    val muted by PtiloMuteStore.mutedTags.collectAsState()
    val shelf = account?.let { OfficialTagShelf(it, novel, restrict) }
    val catalog = rememberOfficialTagShelf(pixiv, shelf, enabled)
    val official = remember(catalog.tags) { catalog.tags.map { ExplorerTag(it.name, it.count) } }
    var message by remember { mutableStateOf<String?>(null) }
    var undoTag by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var query by rememberSaveable(account) { mutableStateOf("") }
    var index by rememberSaveable { mutableStateOf(false) }
    var letter by rememberSaveable { mutableStateOf<String?>(null) }
    var selection by remember(account, novel, restrict, enabled) { mutableStateOf(setOf<String>()) }
    var edit by remember(account, novel, restrict, enabled) { mutableStateOf<Boolean?>(null) }
    var pendingDelete by remember(account, novel, restrict, enabled) { mutableStateOf<List<ExplorerTag>?>(null) }
    var inspect by remember(account, novel, restrict, enabled) { mutableStateOf<ExplorerTag?>(null) }
    val previews = remember(account, novel, restrict) { mutableStateMapOf<String, TagRepresentative?>() }
    val loadingPreviews = remember(account, novel, restrict) { mutableStateMapOf<String, Boolean>() }
    val requestedPreviews = remember(account, novel, restrict) { mutableSetOf<String>() }
    val all = remember(local, muted, official) {
        val mutedKeys = muted.mapTo(hashSetOf()) { normalizeTagKey(it.tag) }
        local.map { (key, name) -> ExplorerTag(name, isMuted = key in mutedKeys) } + official
    }
    val visible = remember(all, query) { filterExplorerTags(all, query) }
    val selected = remember(all, selection) { all.filter { it.key in selection } }
    val currentAccount by rememberUpdatedState(account)

    fun requestPreview(tag: ExplorerTag) {
        if (!enabled) return
        if (tag.key !in previews) {
            PtiloTagRepresentativeStore.peek(account, tag.name, tag.official, novel, restrict)?.let {
                previews[tag.key] = it
            }
        }
        if (!requestedPreviews.add(tag.key)) return
        loadingPreviews[tag.key] = true
        scope.launch {
            try {
                val resolved = PtiloTagRepresentativeStore.resolve(pixiv, account, tag.name, tag.official, novel, restrict)
                if (currentAccount == account) previews[tag.key] = resolved
            } catch (e: Exception) {
                ensureActive()
            } finally {
                loadingPreviews.remove(tag.key)
            }
        }
    }

    var work by remember(inspect) { mutableStateOf<TagRepresentative?>(inspect?.let { previews[it.key] }) }
    var resolving by remember(inspect) { mutableStateOf(inspect != null && previews[inspect?.key] == null) }
    LaunchedEffect(inspect, account, novel, restrict) {
        val tag = inspect ?: return@LaunchedEffect
        val existing = previews[tag.key]
        if (existing != null) {
            work = existing
            resolving = false
            return@LaunchedEffect
        }
        try {
            val resolved = PtiloTagRepresentativeStore.resolve(pixiv, account, tag.name, tag.official, novel, restrict)
            work = resolved
            if (currentAccount == account) previews[tag.key] = resolved
        } catch (e: Exception) {
            ensureActive()
        } finally {
            resolving = false
        }
    }

    fun applyEdits(tags: List<ExplorerTag>, renameTo: String?) {
        edit = null
        pendingDelete = null
        if (busy || tags.isEmpty()) return
        busy = true
        message = null
        undoTag = null
        scope.launch {
            val locals = tags.filterNot { it.official }
            val remote = tags.filter { it.official }
            val completed = mutableSetOf<String>()
            if (locals.isNotEmpty()) {
                PtiloFavoriteTagStore.setFavorite(locals.map { it.name }, false)
                completed += locals.map { it.key }
                if (locals.size == 1 && remote.isEmpty()) {
                    undoTag = locals.single().name
                }
            }
            try {
                var failures = 0
                for (tag in remote) {
                    if (pixiv == null || account == null || currentAccount != account) break
                    val result = pixiv.migrateBookmarkTag(
                        tag.name, renameTo, restrict,
                        workType = if (novel) "novel" else "illust", requestDelayMs = 200L,
                        isCancelled = { currentAccount != account }
                    ).data
                    ensureActive()
                    if (result == null || result.failed > 0 || result.cancelled) failures++
                    else completed += tag.key
                    runCatching { PtiloTagRepresentativeStore.forgetOfficial(account, novel, restrict, tag.name) }
                    previews.remove(tag.key)
                    requestedPreviews.remove(tag.key)
                }
                if (currentAccount == account) {
                    selection = selection - completed
                    if (inspect?.key in completed) inspect = null
                    message = when {
                        failures > 0 -> "$failures 个分类未完全更新，可重试。"
                        renameTo != null -> "已重命名分类"
                        remote.isEmpty() && locals.size == 1 -> "已取消收藏「${locals.single().name}」"
                        remote.isEmpty() -> "已取消收藏 ${locals.size} 个标签"
                        else -> "已删除 ${completed.size} 个标签"
                    }
                }
            } finally {
                if (shelf != null && remote.isNotEmpty()) invalidateOfficialTagShelf(shelf)
                busy = false
            }
        }
    }

    fun removeSingleTag(tag: ExplorerTag) {
        if (busy) return
        if (!tag.official) {
            // 1-tap immediate unfavorite for local favorite tags (with undo banner).
            applyEdits(listOf(tag), renameTo = null)
        } else {
            pendingDelete = listOf(tag)
        }
    }

    fun requestBatchEdit(rename: Boolean) {
        if (busy || selected.isEmpty()) return
        if (!rename && selected.all { !it.official }) {
            // Batch unfavorite local tags directly without redundant confirmation dialog.
            applyEdits(selected, renameTo = null)
        } else {
            edit = rename
        }
    }

    val dialogTags = pendingDelete ?: selected.takeIf { edit != null }
    if (enabled && dialogTags != null && dialogTags.isNotEmpty()) {
        val isRename = pendingDelete == null && edit == true
        ExplorerEditDialog(dialogTags, isRename, { edit = null; pendingDelete = null }) {
            applyEdits(dialogTags, it)
        }
    }
    if (enabled) inspect?.let { tag ->
        val uri = androidx.compose.ui.platform.LocalUriHandler.current
        ExplorerRepresentativeDialog(
            tag = tag,
            work = work,
            loading = resolving,
            settings = settings,
            onDismiss = { inspect = null },
            onOpenWork = { item ->
                val id = item.workId
                if (id != null && item.novel && navigation != null) {
                    inspect = null
                    navigation.open(id, null)
                } else if (id != null && pixiv != null && openIllust != null) {
                    inspect = null
                    scope.launch { pixiv.getIllustrationInfo(id).data?.let(openIllust) ?: run { message = "无法打开代表作品" } }
                } else if (id != null) uri.openUri("https://www.pixiv.net/${if (item.novel) "novel/show.php?id=" else "artworks/"}$id")
            },
            onBrowse = if (tag.official) {{ inspect = null; onBrowse(tag.name) }} else null,
            onRemove = {
                inspect = null
                removeSingleTag(tag)
            }
        )
    }
    return TagExplorerSession(
        visible = visible, query = query, index = index, letter = letter, selection = selection, selected = selected,
        total = all.size, maxCount = official.maxOfOrNull { it.count ?: 0 } ?: 0, busy = busy,
        status = message ?: when {
            catalog.loading -> "正在载入 Pixiv 分类…"
            catalog.retry != null -> "Pixiv 分类载入失败"
            else -> null
        },
        undoTag = undoTag,
        onUndoRemove = {
            val tagToRestore = undoTag
            if (tagToRestore != null) {
                PtiloFavoriteTagStore.setFavorite(listOf(tagToRestore), true)
                undoTag = null
                message = "已恢复收藏「$tagToRestore」"
            }
        },
        retry = catalog.retry,
        settings = settings,
        previews = previews,
        loadingPreviews = loadingPreviews.keys,
        onRequestPreview = ::requestPreview,
        onQuery = { query = it; letter = null }, onIndex = { index = it; letter = null }, onLetter = { letter = it },
        onSelect = { tag -> if (!busy) selection = if (tag.key in selection) selection - tag.key else selection + tag.key },
        onClear = { selection = emptySet() }, onInspect = { inspect = selected.singleOrNull() },
        onInspectTag = { if (!busy) inspect = it }, onRemoveTag = ::removeSingleTag,
        onEdit = ::requestBatchEdit
    )
}

internal data class TagExplorerSession(
    val visible: List<ExplorerTag>, val query: String, val index: Boolean, val letter: String?,
    val selection: Set<String>, val selected: List<ExplorerTag>, val total: Int, val maxCount: Int,
    val busy: Boolean, val status: String?, val retry: (() -> Unit)?,
    val undoTag: String? = null,
    val onUndoRemove: () -> Unit = {},
    val settings: PtiloSettings = PtiloSettings(),
    val previews: Map<String, TagRepresentative?> = emptyMap(),
    val loadingPreviews: Set<String> = emptySet(),
    val onRequestPreview: (ExplorerTag) -> Unit = {},
    val onQuery: (String) -> Unit, val onIndex: (Boolean) -> Unit, val onLetter: (String?) -> Unit,
    val onSelect: (ExplorerTag) -> Unit, val onClear: () -> Unit, val onInspect: () -> Unit,
    val onInspectTag: (ExplorerTag) -> Unit = {}, val onRemoveTag: (ExplorerTag) -> Unit = {},
    val onEdit: (Boolean) -> Unit
)

internal fun LazyListScope.tagExplorer(session: TagExplorerSession) {
    item(key = "explorer-search") {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ExplorerSearchBar(session.query, session.onQuery, session.index, session.onIndex)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${session.visible.size} / ${session.total} 个 · 预览优先展示我的收藏，无则回退热门",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (session.index && session.visible.isNotEmpty()) ExplorerIndexMenu(
                        session.visible.map { explorerIndexKey(it.name) }.distinct().sorted(),
                        session.letter,
                        session.onLetter
                    )
                }
                if (session.status != null && session.visible.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = session.status,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (session.undoTag != null) {
                                TextButton(
                                    onClick = session.onUndoRemove,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.heightIn(min = 32.dp)
                                ) {
                                    Text("撤销", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (session.index) {
        explorerIndex(
            tags = session.visible.filter { session.letter == null || explorerIndexKey(it.name) == session.letter },
            selected = session.selection,
            onSelect = session.onSelect,
            previews = session.previews,
            loadingPreviews = session.loadingPreviews,
            settings = session.settings,
            onRequestPreview = session.onRequestPreview,
            onInspectTag = session.onInspectTag,
            onRemoveTag = session.onRemoveTag
        )
    } else {
        val (original, official) = session.visible.partition { !it.official }
        explorerCloudSection("original", "收藏的原始标签", original, session)
        explorerCloudSection("pixiv", "Pixiv 收藏分类", official.sortedByDescending { it.count }, session)
    }
    item(key = "explorer-status") {
        if (session.visible.isEmpty()) {
            val statusText = session.status ?: if (session.query.isNotBlank()) "没有匹配的标签" else "还没有收藏标签"
            ManagementStatus(statusText)
            if (session.undoTag != null) {
                TextButton(onClick = session.onUndoRemove) { Text("撤销取消收藏「${session.undoTag}」") }
            }
        }
        session.retry?.let { TextButton(onClick = it) { Text("重试") } }
    }
}

private fun LazyListScope.explorerCloudSection(id: String, title: String, tags: List<ExplorerTag>, session: TagExplorerSession) {
    if (tags.isEmpty()) return
    item(key = "cloud-title:$id") {
        ExplorerSectionHeader(title = title, count = tags.size)
    }
    items(tags.chunked(24), key = { "$id:${it.first().key}" }) { page ->
        ExplorerCloudPage(
            tags = page,
            maxCount = session.maxCount,
            selected = session.selection,
            onSelect = session.onSelect,
            previews = session.previews,
            loadingPreviews = session.loadingPreviews,
            settings = session.settings,
            onRequestPreview = session.onRequestPreview,
            onInspectTag = session.onInspectTag,
            onRemoveTag = session.onRemoveTag
        )
    }
}
