package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.CustomColors.listItemColors
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults.segmentedListItemShapes
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.application.getFollowingUsers
import org.ptilo.core.contracts.ErrorCode
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.PagedResult
import org.ptilo.core.contracts.PtiloResponse
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.ShaftAiMode
import org.ptilo.core.domain.ShaftSearchFilterV3
import org.ptilo.core.domain.ShaftSearchTarget
import org.ptilo.core.domain.ShaftSortType
import org.ptilo.core.domain.accepts
import org.ptilo.core.domain.acceptsDateRange
import java.time.LocalDate
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.add
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.search

private const val ARTIST_CURSOR_PREFIX = "artists_v1:"
private const val ARTIST_CURSOR_DONE = "__DONE__"

private fun decodeArtistCursors(cursor: String?): Map<Long, String?> {
    if (cursor.isNullOrBlank() || !cursor.startsWith(ARTIST_CURSOR_PREFIX)) return emptyMap()
    return cursor.removePrefix(ARTIST_CURSOR_PREFIX)
        .split(";")
        .mapNotNull { entry ->
            val sep = entry.indexOf('=')
            if (sep <= 0) return@mapNotNull null
            val uid = entry.substring(0, sep).toLongOrNull() ?: return@mapNotNull null
            val token = entry.substring(sep + 1)
            uid to token
        }
        .toMap()
}

private fun encodeArtistCursors(cursors: Map<Long, String>): String? {
    val hasMore = cursors.values.any { it.isNotBlank() && it != ARTIST_CURSOR_DONE }
    if (!hasMore) return null
    return ARTIST_CURSOR_PREFIX + cursors.entries.joinToString(";") { (uid, token) -> "$uid=$token" }
}

/**
 * 限定一个或多个画师的插画搜索执行器：
 * - 并发拉取各限定画师作品并维护复合分页游标
 * - 支持空关键词直接聚合浏览，或按关键词/排除词（-词）匹配标签与标题
 * - 本地应用 [ShaftSearchFilterV3] 过滤与排序规则
 */
internal suspend fun searchIllustrationsByArtists(
    pixiv: PixivUseCases,
    artists: List<SearchArtistFilter>,
    query: String,
    filter: ShaftSearchFilterV3,
    cursor: String?
): PtiloResponse<PagedResult<IllustSummaryDto>> {
    if (artists.isEmpty()) {
        return PtiloResponse.failure(ErrorCode.INVALID_ARGUMENT, "请至少指定一位画师")
    }
    val todayIso = LocalDate.now().toString()
    val prevCursors = decodeArtistCursors(cursor)
    val perArtistLimit = when {
        artists.size == 1 -> 60
        artists.size <= 3 -> 40
        else -> 25
    }

    return runCatching {
        val results = coroutineScope {
            artists.map { artist ->
                async {
                    val artistCursor = prevCursors[artist.userId]
                    if (artistCursor == ARTIST_CURSOR_DONE) {
                        artist.userId to PtiloResponse.success(PagedResult<IllustSummaryDto>(emptyList(), null))
                    } else {
                        val resp = pixiv.getUserIllustrations(
                            userId = artist.userId,
                            limit = perArtistLimit,
                            cursor = artistCursor?.takeIf { it.isNotBlank() }
                        )
                        artist.userId to resp
                    }
                }
            }.awaitAll()
        }

        val firstFailure = results.firstOrNull { !it.second.ok }?.second
        val collected = mutableListOf<IllustSummaryDto>()
        val nextCursors = linkedMapOf<Long, String>()

        results.forEach { (uid, resp) ->
            if (resp.ok && resp.data != null) {
                collected += resp.data!!.items
                val next = resp.data!!.nextCursor?.takeIf { it.isNotBlank() }
                nextCursors[uid] = next ?: ARTIST_CURSOR_DONE
            } else {
                nextCursors[uid] = prevCursors[uid] ?: ARTIST_CURSOR_DONE
            }
        }

        if (collected.isEmpty() && firstFailure != null) {
            return@runCatching PtiloResponse.failure(
                code = firstFailure.error?.code ?: ErrorCode.NETWORK_ERROR,
                message = firstFailure.error?.message ?: "拉取画师作品失败",
                retryable = true
            )
        }

        val filtered = collected
            .distinctBy { it.id }
            .filter { illust -> matchesArtistScopedSearch(illust, query, filter, todayIso) }
            .let { list -> sortArtistScopedIllusts(list, filter.sort) }

        PtiloResponse.success(
            PagedResult(
                items = filtered,
                nextCursor = encodeArtistCursors(nextCursors)
            )
        )
    }.getOrElse { err ->
        if (err is CancellationException) throw err
        PtiloResponse.failure(ErrorCode.NETWORK_ERROR, err.message ?: "限定画师搜索失败", retryable = true)
    }
}

internal fun matchesArtistScopedSearch(
    illust: IllustSummaryDto,
    query: String,
    filter: ShaftSearchFilterV3,
    todayIso: String
): Boolean {
    if (filter.bookmarkFilter && illust.isBookmarked) return false
    if (!filter.contentType.accepts(illust.type)) return false
    if (filter.ratioPattern != null && !filter.ratioPattern!!.accepts(illust.width, illust.height)) return false
    if (filter.resolutionBucket != null && !filter.resolutionBucket!!.accepts(illust.width, illust.height)) return false
    if (!filter.acceptsDateRange(illust.createDate, todayIso)) return false

    val minBookmarks = maxOf(filter.bookmarkRange?.min ?: 0, filter.keywordUsersBucket.min)
    val maxBookmarks = filter.bookmarkRange?.max
    if (illust.totalBookmarks < minBookmarks || (maxBookmarks != null && illust.totalBookmarks > maxBookmarks)) {
        return false
    }
    val xRestrict = if (illust.isR18) 1 else 0
    if (!filter.r18Mode.accepts(xRestrict)) return false
    if (filter.aiMode != ShaftAiMode.All) {
        val aiType = if (illust.isAi) 2 else 1
        if (!filter.aiMode.accepts(aiType)) return false
    }

    val tokens = query.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (tokens.isEmpty()) return true

    val allTagStrings = buildList {
        addAll(illust.tags)
        illust.tagDetails.forEach { detail ->
            add(detail.name)
            detail.translatedName?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
    }

    fun matchesTerm(term: String): Boolean {
        return when (filter.searchTarget) {
            ShaftSearchTarget.ExactMatchForTags -> allTagStrings.any { it.equals(term, ignoreCase = true) }
            ShaftSearchTarget.PartialMatchForTags -> allTagStrings.any { it.contains(term, ignoreCase = true) }
            else -> {
                illust.title.contains(term, ignoreCase = true) ||
                    allTagStrings.any { it.contains(term, ignoreCase = true) } ||
                    illust.authorName.contains(term, ignoreCase = true)
            }
        }
    }

    for (rawToken in tokens) {
        if (rawToken.startsWith("-") && rawToken.length > 1) {
            val excluded = rawToken.substring(1)
            if (matchesTerm(excluded)) return false
        } else {
            if (!matchesTerm(rawToken)) return false
        }
    }
    return true
}

private fun sortArtistScopedIllusts(
    items: List<IllustSummaryDto>,
    sort: String
): List<IllustSummaryDto> = when (ShaftSortType.sanitize(sort)) {
    ShaftSortType.DATE_ASC -> items.sortedBy { it.createDate.ifBlank { it.id.toString() } }
    ShaftSortType.POPULAR_DESC,
    ShaftSortType.POPULAR_MALE_DESC,
    ShaftSortType.POPULAR_FEMALE_DESC,
    ShaftSortType.POPULAR_PREVIEW -> items.sortedByDescending { it.totalBookmarks }
    else -> items.sortedByDescending { it.createDate.ifBlank { it.id.toString() } }
}

/**
 * 搜索页限定画师胶囊条：支持展示多个画师、单项移除、清空以及打开画师选择器。
 */
@Composable
internal fun SearchArtistScopeBar(
    artists: List<SearchArtistFilter>,
    settings: PtiloSettings,
    onAddClick: () -> Unit,
    onRemoveArtist: (Long) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.fillMaxWidth()
    ) {
        item(key = "add-artist-scope") {
            Surface(
                shape = CircleShape,
                color = if (artists.isNotEmpty()) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
                border = if (artists.isNotEmpty()) BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.45f)) else null,
                modifier = Modifier
                    .height(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onAddClick)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.padding(horizontal = 12.dp)
                ) {
                    Icon(
                        painterResource(Res.drawable.add),
                        contentDescription = null,
                        tint = if (artists.isNotEmpty()) colorScheme.onPrimaryContainer else colorScheme.primary,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = if (artists.isEmpty()) "限定画师" else "添加画师 (${artists.size})",
                        style = typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (artists.isNotEmpty()) colorScheme.onPrimaryContainer else colorScheme.onSurface
                    )
                }
            }
        }

        items(artists, key = { it.userId }) { artist ->
            Surface(
                shape = CircleShape,
                color = colorScheme.secondaryContainer,
                modifier = Modifier.height(34.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(start = 5.dp, end = 6.dp)
                ) {
                    PtiloAuthorAvatar(
                        avatarUrl = artist.avatarUrl,
                        authorName = artist.name,
                        settings = settings,
                        size = 24.dp
                    )
                    Text(
                        text = artist.name.ifBlank { "UID ${artist.userId}" },
                        style = typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = colorScheme.onSecondaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 120.dp)
                    )
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(20.dp)
                            .clip(CircleShape)
                            .background(colorScheme.onSecondaryContainer.copy(alpha = 0.14f))
                            .clickable { onRemoveArtist(artist.userId) }
                    ) {
                        Icon(
                            painterResource(Res.drawable.clear),
                            contentDescription = "移除限定画师 ${artist.name}",
                            tint = colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                }
            }
        }

        if (artists.size >= 2) {
            item(key = "clear-artist-scope") {
                TextButton(
                    onClick = onClearAll,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("清空画师", style = typography.labelMedium)
                }
            }
        }
    }
}

/**
 * Expressive 多画师选择器弹窗：
 * 支持通过名称或纯数字 UID 实时检索 Pixiv 画师，同时自动列出已关注画师供一键多选。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloSearchArtistPickerDialog(
    initialSelected: List<SearchArtistFilter>,
    pixivUseCases: PixivUseCases?,
    accountId: Long?,
    settings: PtiloSettings,
    onDismiss: () -> Unit,
    onConfirm: (List<SearchArtistFilter>) -> Unit
) {
    val scope = rememberCoroutineScope()
    var selected by remember(initialSelected) { mutableStateOf(initialSelected) }
    var keyword by remember { mutableStateOf("") }
    var results by remember { mutableStateOf<List<UserSummaryDto>>(emptyList()) }
    var followingUsers by remember { mutableStateOf<List<UserSummaryDto>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(pixivUseCases, accountId) {
        if (pixivUseCases != null && accountId != null) {
            followingUsers = pixivUseCases.getFollowingUsers(accountId, "public", limit = 30).data?.items.orEmpty()
        }
    }

    fun toggleUser(user: UserSummaryDto) {
        val exists = selected.any { it.userId == user.id }
        selected = if (exists) {
            selected.filterNot { it.userId == user.id }
        } else {
            selected + SearchArtistFilter(user.id, user.name, user.avatarUrl)
        }
    }

    fun runSearch() {
        val trimmed = keyword.trim()
        if (trimmed.isBlank() || pixivUseCases == null) return
        searching = true
        errorMsg = null
        scope.launch {
            try {
                val uid = trimmed.toLongOrNull()
                if (uid != null && uid > 0L) {
                    val profileResp = pixivUseCases.getUserProfile(uid)
                    val p = profileResp.data
                    if (profileResp.ok && p != null) {
                        results = listOf(UserSummaryDto(p.id, p.name, p.account, p.avatarUrl, p.isFollowed))
                    } else {
                        results = emptyList()
                        errorMsg = profileResp.error?.message ?: "未找到 UID $uid 对应画师"
                    }
                } else {
                    val resp = pixivUseCases.searchUsers(trimmed, limit = 25)
                    if (resp.ok) {
                        results = resp.data?.items.orEmpty()
                        if (results.isEmpty()) errorMsg = "未找到匹配「$trimmed」的画师"
                    } else {
                        errorMsg = resp.error?.message ?: "搜索画师失败"
                    }
                }
            } finally {
                searching = false
            }
        }
    }

    PtiloExpressiveDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) { entrance ->
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 560.dp)
                .heightIn(max = 680.dp)
                .then(entrance)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth().padding(18.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("限定搜索画师（支持多选）", style = typography.titleLargeEmphasized)
                        Text(
                            "可按画师名称或纯数字 UID 检索，指定后将在所选画师作品中搜索",
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }
                    FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                        Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                    }
                }

                // 胶囊搜索框
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(1f).height(42.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp)
                        ) {
                            Icon(
                                painterResource(Res.drawable.search),
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (keyword.isEmpty()) {
                                    Text(
                                        "输入画师名称或 UID...",
                                        style = typography.bodyMedium,
                                        color = colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                BasicTextField(
                                    value = keyword,
                                    onValueChange = { keyword = it },
                                    singleLine = true,
                                    textStyle = typography.bodyMedium.copy(color = colorScheme.onSurface),
                                    cursorBrush = SolidColor(colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = { runSearch() }),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (keyword.isNotEmpty()) {
                                IconButton(
                                    onClick = { keyword = ""; results = emptyList(); errorMsg = null },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(painterResource(Res.drawable.clear), contentDescription = "清除", modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                    FilledTonalButton(
                        onClick = { runSearch() },
                        enabled = keyword.isNotBlank() && !searching,
                        shape = CircleShape,
                        modifier = Modifier.height(42.dp)
                    ) {
                        Text("查找")
                    }
                }

                // 已选画师实时胶囊行
                if (selected.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                        items(selected, key = { it.userId }) { artist ->
                            Surface(shape = CircleShape, color = colorScheme.primaryContainer) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(start = 6.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
                                ) {
                                    PtiloAuthorAvatar(artist.avatarUrl, artist.name, settings, size = 20.dp)
                                    Text(artist.name, style = typography.labelMedium, color = colorScheme.onPrimaryContainer)
                                    Icon(
                                        painterResource(Res.drawable.clear),
                                        contentDescription = "移除",
                                        tint = colorScheme.onPrimaryContainer,
                                        modifier = Modifier
                                            .size(14.dp)
                                            .clip(CircleShape)
                                            .clickable { selected = selected.filterNot { it.userId == artist.userId } }
                                    )
                                }
                            }
                        }
                    }
                }

                val displayUsers = if (results.isNotEmpty()) results else followingUsers
                val sectionTitle = if (results.isNotEmpty()) "搜索结果 (${results.size})" else "已关注画师 (${followingUsers.size})"

                Box(modifier = Modifier.weight(1f, fill = false).heightIn(min = 180.dp, max = 360.dp).fillMaxWidth()) {
                    when {
                        searching -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            ContainedLoadingIndicator()
                        }
                        errorMsg != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(errorMsg.orEmpty(), style = typography.bodyMedium, color = colorScheme.onSurfaceVariant)
                        }
                        displayUsers.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text("输入画师名称或 UID 查找，或登录后从已关注画师中快速勾选", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
                        }
                        else -> LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(key = "picker-section-title") {
                                Text(
                                    text = sectionTitle,
                                    style = typography.labelLarge,
                                    color = colorScheme.primary,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                            itemsIndexed(displayUsers, key = { _, u -> u.id }) { idx, user ->
                                val isPicked = selected.any { it.userId == user.id }
                                SegmentedListItem(
                                    onClick = { toggleUser(user) },
                                    selected = isPicked,
                                    leadingContent = {
                                        PtiloAuthorAvatar(user.avatarUrl, user.name, settings, size = 38.dp)
                                    },
                                    trailingContent = {
                                        if (isPicked) {
                                            Icon(
                                                painterResource(Res.drawable.check),
                                                contentDescription = "已选",
                                                tint = colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    },
                                    supportingContent = {
                                        Text("@${user.account} · UID ${user.id}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    },
                                    colors = listItemColors,
                                    shapes = segmentedListItemShapes(idx, displayUsers.size)
                                ) {
                                    Text(user.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { selected = emptyList() }, enabled = selected.isNotEmpty()) {
                        Text("清空已选")
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) { Text("取消") }
                        Button(onClick = { onConfirm(selected) }, shape = CircleShape) {
                            Text(if (selected.isEmpty()) "不限画师" else "应用 (${selected.size} 位画师)")
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SearchUserResultsList(
    userItems: List<UserSummaryDto>,
    artistFilters: List<SearchArtistFilter>,
    settings: PtiloSettings,
    bottomPadding: androidx.compose.ui.unit.Dp,
    onOpenArtist: (UserSummaryDto) -> Unit,
    onAddArtistScope: (List<SearchArtistFilter>) -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(bottom = bottomPadding),
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(userItems, key = { _, u -> u.id }) { index, user ->
            SegmentedListItem(
                onClick = { onOpenArtist(user) },
                leadingContent = {
                    PtiloAuthorAvatar(
                        avatarUrl = user.avatarUrl,
                        authorName = user.name,
                        settings = settings,
                        size = 46.dp,
                        groupKey = "search_user_results",
                        shapeIndex = index
                    )
                },
                content = { Text(user.name) },
                supportingContent = { Text("@${user.account} • UID ${user.id}") },
                trailingContent = {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(
                            onClick = {
                                val next = artistFilters.filterNot { it.userId == user.id } +
                                    SearchArtistFilter(user.id, user.name, user.avatarUrl)
                                onAddArtistScope(next)
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("限定搜图", style = typography.labelSmall)
                        }
                        Text(if (user.isFollowed) "已关注" else "主页 >", color = colorScheme.primary, style = typography.labelMedium)
                    }
                },
                colors = listItemColors,
                shapes = segmentedListItemShapes(index, userItems.size)
            )
        }
    }
}
