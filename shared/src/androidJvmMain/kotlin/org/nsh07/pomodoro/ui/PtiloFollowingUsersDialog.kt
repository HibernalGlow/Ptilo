package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import okhttp3.Request
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.koinInject
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.domain.AccountRepository
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.network.PixivNetworkFactory
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh

private const val FOLLOWING_PAGE_SIZE = 30

data class PtiloUserPreviewThumb(
    val id: Long,
    val title: String,
    val imageUrl: String,
    val isNovel: Boolean = false
)

/**
 * 关注用户数据模型（对齐 Shaft UserPreview：含头像 + 最多 3 张近期插画/小说封面预览）
 */
data class PtiloFollowedUser(
    val id: Long,
    val name: String,
    val account: String,
    val avatarUrl: String,
    val previewThumbs: List<PtiloUserPreviewThumb> = emptyList(),
    val isFollowed: Boolean = true,
    val isPrivate: Boolean = false
)

private data class FollowingPageFetchResult(
    val users: List<PtiloFollowedUser>,
    val hasNextPage: Boolean,
    val totalFollowUsers: Int?
)

/**
 * 我的关注创作者管理弹窗（Material 3 Expressive 规范）：
 * - 查看全部关注的画师/创作者 (`v1/user/following`)
 * - 支持按画师昵称或账号实时搜索过滤
 * - 支持公开关注 (public) 与私密关注 (private) 标签分类
 * - 支持一键切换公开/私密关注状态
 * - 支持一键取消关注与重新关注
 * - 点击卡片直接唤起画师作品集
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloFollowingUsersDialog(
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    onSelectUser: (Long, String) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = 全部, 1 = 公开, 2 = 私密
    var currentPage by remember { mutableIntStateOf(1) }
    var pageJumpInput by remember { mutableStateOf("1") }
    var hasNextPage by remember { mutableStateOf(false) }
    var totalFollowUsers by remember { mutableStateOf<Int?>(null) }
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var followedUsers by remember { mutableStateOf<List<PtiloFollowedUser>>(emptyList()) }
    var pendingUnfollowUser by remember { mutableStateOf<PtiloFollowedUser?>(null) }
    var useLocalMirror by remember(settings.shaftNative.bookmarkMirrorEnabled) {
        mutableStateOf(settings.shaftNative.bookmarkMirrorEnabled)
    }

    val accountRepo: AccountRepository = koinInject()
    val mirrorService: org.ptilo.core.application.mirror.BookmarkMirrorService = koinInject()
    val activeAccountId = remember(accountRepo) { accountRepo.getActiveAccount()?.userId ?: 0L }

    fun loadFollowingUsers(page: Int = currentPage) {
        val safePage = page.coerceAtLeast(1)
        currentPage = safePage
        pageJumpInput = safePage.toString()
        isLoading = true
        errorMessage = null
        scope.launch {
            try {
                val active = accountRepo.getActiveAccount()
                if (active == null) {
                    errorMessage = "请先登录 Pixiv 账号以查看关注创作者"
                    isLoading = false
                    return@launch
                }

                val results = withContext(Dispatchers.IO) {
                    val usersList = mutableListOf<PtiloFollowedUser>()
                    val json = Json { ignoreUnknownKeys = true }
                    val client = PixivNetworkFactory.createApiClient(
                        settings = settings,
                        bearerTokenProvider = { accountRepo.getActiveAccount()?.accessToken },
                        onRefreshToken = { null }
                    )

                    // 加载公开关注与私密关注
                    val restricts = when (selectedTab) {
                        1 -> listOf("public")
                        2 -> listOf("private")
                        else -> listOf("public", "private")
                    }

                    var anyHasNext = false
                    val offset = (safePage - 1) * FOLLOWING_PAGE_SIZE
                    for (restrict in restricts) {
                        try {
                            val url = "https://app-api.pixiv.net/v1/user/following?user_id=${active.userId}&restrict=$restrict&offset=$offset"
                            val req = Request.Builder().url(url).get().build()
                            client.newCall(req).execute().use { resp ->
                                if (resp.isSuccessful) {
                                    val body = resp.body?.string().orEmpty()
                                    val root = json.parseToJsonElement(body).jsonObject
                                    if (!root["next_url"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()) anyHasNext = true
                                    val previews = root["user_previews"]?.jsonArray
                                    if (previews != null) {
                                        for (item in previews) {
                                            val previewObj = item.jsonObject
                                            val uObj = previewObj["user"]?.jsonObject ?: continue
                                            val uid = uObj["id"]?.jsonPrimitive?.longOrNull ?: 0L
                                            if (uid != 0L) {
                                                usersList.add(
                                                    PtiloFollowedUser(
                                                        id = uid,
                                                        name = uObj["name"]?.jsonPrimitive?.content.orEmpty(),
                                                        account = uObj["account"]?.jsonPrimitive?.content.orEmpty(),
                                                        avatarUrl = uObj["profile_image_urls"]?.jsonObject?.get("medium")?.jsonPrimitive?.content.orEmpty(),
                                                        previewThumbs = parseUserPreviewThumbs(previewObj),
                                                        isFollowed = true,
                                                        isPrivate = restrict == "private"
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (_: Exception) {
                        }
                    }
                    hasNextPage = anyHasNext

                    // 如果 API 获取为空，降级通过关注作品流反查画师
                    if (usersList.isEmpty()) {
                        val feed = pixivUseCases.getFollowingFeed(limit = 40).data?.items.orEmpty()
                        feed.distinctBy { it.authorId }.forEach {
                            usersList.add(
                                PtiloFollowedUser(
                                    id = it.authorId,
                                    name = it.authorName,
                                    account = "id_${it.authorId}",
                                    avatarUrl = it.previewUrl,
                                    isFollowed = true,
                                    isPrivate = false
                                )
                            )
                        }
                    }

                    usersList.distinctBy { it.id }
                }

                followedUsers = results
                val allPreviewUrls = results.flatMap { u -> listOf(u.avatarUrl) + u.previewThumbs.map { it.imageUrl } }.filter { it.isNotBlank() }
                PtiloDesktopImageCache.prefetch(allPreviewUrls, settings, maxCount = 36)
            } catch (e: Exception) {
                errorMessage = e.message ?: "加载关注列表失败"
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(selectedTab) {
        loadFollowingUsers(page = 1)
    }

    fun jumpToPageFromInput() {
        val target = pageJumpInput.trim().toIntOrNull()
        if (target == null || target < 1) { onShowMessage("请输入有效页码（>= 1）"); return }
        loadFollowingUsers(page = target)
    }

    val filteredList = remember(followedUsers, searchQuery, selectedTab) {
        followedUsers.filter { user ->
            val matchQuery = searchQuery.isBlank() ||
                user.name.contains(searchQuery, ignoreCase = true) ||
                user.account.contains(searchQuery, ignoreCase = true)
            val matchTab = when (selectedTab) {
                1 -> !user.isPrivate
                2 -> user.isPrivate
                else -> true
            }
            matchQuery && matchTab
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val isPhone = maxWidth < 600.dp
            Surface(
                shape = shapes.extraLargeIncreased,
                color = colorScheme.surfaceContainerHigh,
                tonalElevation = 6.dp,
                shadowElevation = 16.dp,
                modifier = Modifier
                    .fillMaxWidth(if (isPhone) 0.95f else 0.84f)
                    .widthIn(max = 1040.dp)
                    .fillMaxHeight(if (isPhone) 0.9f else 0.88f)
                    .expressiveDialogEntrance()
            ) {
                Column(
                    modifier = Modifier.fillMaxSize().padding(if (isPhone) 16.dp else 24.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("关注的创作者", style = if (isPhone) typography.titleLargeEmphasized else typography.headlineSmallEmphasized, color = colorScheme.onSurface)
                            Text(
                                text = if (useLocalMirror && activeAccountId > 0L) "本地镜像 · 支持按昵称、账号和作品标签全量筛选" else "本页 ${followedUsers.size} 位画师 · 支持作品预览与跳页",
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            if (activeAccountId > 0L && settings.shaftNative.bookmarkMirrorEnabled && !useLocalMirror) {
                                FilledTonalButton(
                                    onClick = { useLocalMirror = true },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text("本地镜像", style = typography.labelMedium)
                                }
                            }
                            if (!useLocalMirror) {
                                FilledTonalIconButton(onClick = { loadFollowingUsers(page = currentPage) }, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(38.dp)) {
                                    Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新", modifier = Modifier.size(20.dp))
                                }
                            }
                            FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(38.dp)) {
                                Icon(painterResource(Res.drawable.clear), contentDescription = "关闭", modifier = Modifier.size(20.dp))
                            }
                        }
                    }
                    if (useLocalMirror && activeAccountId > 0L && settings.shaftNative.bookmarkMirrorEnabled) {
                        org.nsh07.pomodoro.ui.mirror.PtiloFollowingMirrorContent(
                            accountId = activeAccountId,
                            settings = settings,
                            isPhone = isPhone,
                            onSelectUser = onSelectUser,
                            onTogglePrivate = { user ->
                                scope.launch {
                                    val targetRestrict = if (user.isPrivate) "public" else "private"
                                    val res = pixivUseCases.followUser(user.id, targetRestrict)
                                    if (res.ok) {
                                        mirrorService.onUserFollowed(
                                            userId = user.id,
                                            name = user.name,
                                            account = user.account,
                                            avatarUrl = user.avatarUrl,
                                            restrict = org.ptilo.core.domain.mirror.MirrorRestrict.ofApiValue(targetRestrict)
                                        )
                                        onShowMessage(if (user.isPrivate) "已转为公开关注" else "已转为私密关注")
                                    } else onShowMessage(res.error?.message ?: "切换状态失败")
                                }
                            },
                            onRequestUnfollow = { pendingUnfollowUser = it },
                            onRefollow = { user ->
                                scope.launch {
                                    val restrictVal = if (user.isPrivate) "private" else "public"
                                    val res = pixivUseCases.followUser(user.id, restrictVal)
                                    if (res.ok) {
                                        mirrorService.onUserFollowed(
                                            userId = user.id,
                                            name = user.name,
                                            account = user.account,
                                            avatarUrl = user.avatarUrl,
                                            restrict = org.ptilo.core.domain.mirror.MirrorRestrict.ofApiValue(restrictVal)
                                        )
                                        onShowMessage("已关注画师 ${user.name}")
                                    } else onShowMessage(res.error?.message ?: "关注失败")
                                }
                            },
                            onSwitchToOnline = { useLocalMirror = false },
                            modifier = Modifier.weight(1f)
                        )
                    } else {
                    if (isPhone) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            FollowingFilterRow(selectedTab = selectedTab, onSelect = { selectedTab = it }, modifier = Modifier.fillMaxWidth())
                            FollowingSearchCapsule(searchQuery = searchQuery, onQueryChange = { searchQuery = it }, modifier = Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            FollowingFilterRow(selectedTab = selectedTab, onSelect = { selectedTab = it }, modifier = Modifier.width(280.dp))
                            FollowingSearchCapsule(searchQuery = searchQuery, onQueryChange = { searchQuery = it }, modifier = Modifier.weight(1f))
                        }
                    }
                    HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    when {
                        isLoading -> Box(Modifier.fillMaxSize(), Alignment.Center) {
                            ContainedLoadingIndicator(Modifier.semantics { contentDescription = "正在加载关注画师" })
                        }
                        errorMessage != null -> ExpressiveEmptyCard("加载失败", errorMessage!!, "重试", { loadFollowingUsers(page = currentPage) })
                        filteredList.isEmpty() -> ExpressiveEmptyCard(
                            title = if (searchQuery.isNotBlank()) "未匹配到画师" else "本页暂无关注的创作者",
                            subtitle = if (searchQuery.isNotBlank()) "换个昵称或关键词试试" else if (currentPage > 1) "可点击下方回到上一页或首页" else "去发现或排行榜页关注喜欢的画师吧",
                            actionLabel = if (currentPage > 1) "回到第 1 页" else null,
                            onAction = { loadFollowingUsers(page = 1) }
                        )
                        else -> LazyColumn(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(filteredList, key = { it.id }) { user ->
                                FollowingUserPreviewCard(
                                    user = user, settings = settings, isPhone = isPhone,
                                    onSelectUser = { onSelectUser(user.id, user.name) },
                                    onTogglePrivate = {
                                        scope.launch {
                                            val targetRestrict = if (user.isPrivate) "public" else "private"
                                            val res = pixivUseCases.followUser(user.id, targetRestrict)
                                            if (res.ok) {
                                                followedUsers = followedUsers.map { if (it.id == user.id) it.copy(isPrivate = !user.isPrivate) else it }
                                                onShowMessage(if (user.isPrivate) "已转为公开关注" else "已转为私密关注")
                                            } else onShowMessage(res.error?.message ?: "切换状态失败")
                                        }
                                    },
                                    onRequestUnfollow = { pendingUnfollowUser = user },
                                    onRefollow = {
                                        scope.launch {
                                            val res = pixivUseCases.followUser(user.id, if (user.isPrivate) "private" else "public")
                                            if (res.ok) {
                                                followedUsers = followedUsers.map { if (it.id == user.id) it.copy(isFollowed = true) else it }
                                                onShowMessage("已关注画师 ${user.name}")
                                            } else onShowMessage(res.error?.message ?: "关注失败")
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                FollowingPaginationBar(
                    currentPage = currentPage, totalPagesEstimate = null, hasNextPage = hasNextPage,
                    isLoading = isLoading, isPhone = isPhone, pageJumpInput = pageJumpInput,
                    onPageJumpInputChange = { raw -> pageJumpInput = raw.filter { it.isDigit() }.take(4) },
                    onPrevPage = { if (currentPage > 1) loadFollowingUsers(page = currentPage - 1) },
                    onNextPage = { if (hasNextPage) loadFollowingUsers(page = currentPage + 1) },
                    onFirstPage = { loadFollowingUsers(page = 1) },
                    onJumpSubmit = ::jumpToPageFromInput
                )
                    }
            }
        }
        }
    }

    // Unfollow Confirmation Dialog
    pendingUnfollowUser?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingUnfollowUser = null },
            title = { Text("确认取消关注？") },
            text = { Text("确定要取消关注创作者「${target.name}」吗？") },
            confirmButton = {
                Button(
                    onClick = {
                        val uid = target.id
                        pendingUnfollowUser = null
                        scope.launch {
                            val res = pixivUseCases.unfollowUser(uid)
                            if (res.ok) {
                                mirrorService.onUnbookmarked(org.ptilo.core.domain.mirror.MirrorContentType.USER, uid)
                                followedUsers = followedUsers.map {
                                    if (it.id == uid) it.copy(isFollowed = false) else it
                                }
                                onShowMessage("已取消关注「${target.name}」")
                            } else {
                                onShowMessage(res.error?.message ?: "取消关注失败")
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colorScheme.error)
                ) {
                    Text("确定取消关注")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingUnfollowUser = null }) {
                    Text("保留关注")
                }
            }
        )
    }
}
