package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import tomato.shared.generated.resources.clear
import tomato.shared.generated.resources.query_stats
import tomato.shared.generated.resources.refresh
import java.io.IOException

/**
 * 关注用户数据模型
 */
data class PtiloFollowedUser(
    val id: Long,
    val name: String,
    val account: String,
    val avatarUrl: String,
    val isFollowed: Boolean = true,
    val isPrivate: Boolean = false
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
    var searchQuery by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var followedUsers by remember { mutableStateOf<List<PtiloFollowedUser>>(emptyList()) }
    var pendingUnfollowUser by remember { mutableStateOf<PtiloFollowedUser?>(null) }

    val accountRepo: AccountRepository = koinInject()

    fun loadFollowingUsers() {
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

                    for (restrict in restricts) {
                        try {
                            val url = "https://app-api.pixiv.net/v1/user/following?user_id=${active.userId}&restrict=$restrict"
                            val req = Request.Builder().url(url).get().build()
                            client.newCall(req).execute().use { resp ->
                                if (resp.isSuccessful) {
                                    val body = resp.body?.string().orEmpty()
                                    val root = json.parseToJsonElement(body).jsonObject
                                    val previews = root["user_previews"]?.jsonArray
                                    if (previews != null) {
                                        for (item in previews) {
                                            val uObj = item.jsonObject["user"]?.jsonObject ?: continue
                                            val uid = uObj["id"]?.jsonPrimitive?.longOrNull ?: 0L
                                            if (uid != 0L) {
                                                usersList.add(
                                                    PtiloFollowedUser(
                                                        id = uid,
                                                        name = uObj["name"]?.jsonPrimitive?.content.orEmpty(),
                                                        account = uObj["account"]?.jsonPrimitive?.content.orEmpty(),
                                                        avatarUrl = uObj["profile_image_urls"]?.jsonObject?.get("medium")?.jsonPrimitive?.content.orEmpty(),
                                                        isFollowed = true,
                                                        isPrivate = restrict == "private"
                                                    )
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        } catch (e: Exception) {
                            // 单项加载失败降级
                        }
                    }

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
            } catch (e: Exception) {
                errorMessage = e.message ?: "加载关注列表失败"
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(selectedTab) {
        loadFollowingUsers()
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
        Surface(
            shape = shapes.extraLargeIncreased,
            color = colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            shadowElevation = 16.dp,
            modifier = Modifier
                .fillMaxWidth(0.78f)
                .fillMaxHeight(0.85f)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Top Header Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "关注的创作者",
                            style = typography.headlineSmallEmphasized,
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = "共关注 ${followedUsers.size} 位画师 · 支持快捷分类与公开/私密切换",
                            style = typography.bodySmall,
                            color = colorScheme.onSurfaceVariant
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(
                            onClick = { loadFollowingUsers() },
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(painterResource(Res.drawable.refresh), contentDescription = "刷新")
                        }
                        FilledTonalIconButton(
                            onClick = onDismiss,
                            shapes = IconButtonDefaults.shapes(),
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                        }
                    }
                }

                // Filter tabs & Search Bar Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.width(280.dp)) {
                        listOf("全部", "公开关注", "私密关注").forEachIndexed { idx, label ->
                            SegmentedButton(
                                selected = selectedTab == idx,
                                onClick = { selectedTab = idx },
                                shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                                label = { Text(label, maxLines = 1) }
                            )
                        }
                    }

                    // Search box
                    Surface(
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHighest,
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                painterResource(Res.drawable.query_stats),
                                contentDescription = null,
                                tint = colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            TextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text("搜索昵称或 ID...", style = typography.bodyMedium) },
                                singleLine = true,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }, modifier = Modifier.size(24.dp)) {
                                    Icon(painterResource(Res.drawable.clear), contentDescription = "清除搜索", modifier = Modifier.size(14.dp))
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Content list or state
                when {
                    isLoading -> {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            ContainedLoadingIndicator(modifier = Modifier.semantics { contentDescription = "正在加载关注画师" })
                        }
                    }
                    errorMessage != null -> {
                        ExpressiveEmptyCard(
                            title = "加载失败",
                            subtitle = errorMessage!!,
                            actionLabel = "重试",
                            onAction = { loadFollowingUsers() }
                        )
                    }
                    filteredList.isEmpty() -> {
                        ExpressiveEmptyCard(
                            title = if (searchQuery.isNotBlank()) "未匹配到画师" else "暂无关注的创作者",
                            subtitle = if (searchQuery.isNotBlank()) "换个昵称或关键词试试" else "去发现或排行榜页关注喜欢的画师吧",
                            actionLabel = null,
                            onAction = {}
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filteredList, key = { it.id }) { user ->
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = colorScheme.surfaceContainerHighest,
                                    tonalElevation = 1.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable {
                                            onSelectUser(user.id, user.name)
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            // Avatar
                                            Surface(
                                                shape = CircleShape,
                                                color = colorScheme.surfaceVariant,
                                                modifier = Modifier.size(46.dp)
                                            ) {
                                                if (user.avatarUrl.isNotBlank()) {
                                                    PtiloAsyncImage(
                                                        url = user.avatarUrl,
                                                        settings = settings,
                                                        contentDescription = user.name,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                            }

                                            // User info
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Text(
                                                        text = user.name,
                                                        style = typography.titleSmallEmphasized,
                                                        color = colorScheme.onSurface,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Surface(
                                                        shape = CircleShape,
                                                        color = if (user.isPrivate) colorScheme.tertiaryContainer else colorScheme.secondaryContainer
                                                    ) {
                                                        Text(
                                                            text = if (user.isPrivate) "私密关注" else "公开关注",
                                                            style = typography.labelSmall,
                                                            color = if (user.isPrivate) colorScheme.onTertiaryContainer else colorScheme.onSecondaryContainer,
                                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                                Text(
                                                    text = "@${user.account.ifBlank { "id_${user.id}" }} · UID #${user.id}",
                                                    style = typography.bodySmall,
                                                    color = colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        // Action buttons
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            // Toggle Private / Public
                                            FilledTonalButton(
                                                onClick = {
                                                    scope.launch {
                                                        val targetRestrict = if (user.isPrivate) "public" else "private"
                                                        val res = pixivUseCases.followUser(user.id, targetRestrict)
                                                        if (res.ok) {
                                                            followedUsers = followedUsers.map {
                                                                if (it.id == user.id) it.copy(isPrivate = !user.isPrivate) else it
                                                            }
                                                            onShowMessage(if (user.isPrivate) "已转为公开关注" else "已转为私密关注")
                                                        } else {
                                                            onShowMessage(res.error?.message ?: "切换状态失败")
                                                        }
                                                    }
                                                },
                                                shape = CircleShape,
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Text(
                                                    text = if (user.isPrivate) "转公开" else "转私密",
                                                    style = typography.labelMedium
                                                )
                                            }

                                            // Follow / Unfollow
                                            if (user.isFollowed) {
                                                OutlinedButton(
                                                    onClick = {
                                                        pendingUnfollowUser = user
                                                    },
                                                    shape = CircleShape,
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text("取消关注", style = typography.labelMedium)
                                                }
                                            } else {
                                                Button(
                                                    onClick = {
                                                        scope.launch {
                                                            val res = pixivUseCases.followUser(user.id, if (user.isPrivate) "private" else "public")
                                                            if (res.ok) {
                                                                followedUsers = followedUsers.map {
                                                                    if (it.id == user.id) it.copy(isFollowed = true) else it
                                                                }
                                                                onShowMessage("已关注画师 ${user.name}")
                                                            } else {
                                                                onShowMessage(res.error?.message ?: "关注失败")
                                                            }
                                                        }
                                                    },
                                                    shape = CircleShape,
                                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                ) {
                                                    Text("关注", style = typography.labelMedium)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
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
