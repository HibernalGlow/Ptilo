package org.nsh07.pomodoro.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.theme.TomatoShapeDefaults
import org.ptilo.core.application.DownloadAndTaskUseCases
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.UserDetailDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.clear

/**
 * 迁移自 Pixiv-Shaft 的画师主页（User Profile）视图：
 * 支持展示画师简介、统计、关注/取消关注、TA 的插画 / TA 的收藏切换，以及一键批量下载画师作品。
 */
@Composable
fun PtiloArtistDialog(
    userId: Long,
    initialUserName: String,
    settings: PtiloSettings,
    pixivUseCases: PixivUseCases,
    downloadUseCases: DownloadAndTaskUseCases,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var profile by remember(userId) { mutableStateOf<UserDetailDto?>(null) }
    var tab by remember(userId) { mutableIntStateOf(0) } // 0 = 作品, 1 = 收藏
    var works by remember(userId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var bookmarks by remember(userId) { mutableStateOf<List<IllustSummaryDto>>(emptyList()) }
    var loading by remember(userId) { mutableStateOf(true) }
    var followBusy by remember(userId) { mutableStateOf(false) }

    LaunchedEffect(userId) {
        loading = true
        profile = pixivUseCases.getUserProfile(userId).data
        works = pixivUseCases.getUserIllustrations(userId, limit = 40).data?.items.orEmpty()
        loading = false
    }

    LaunchedEffect(userId, tab) {
        if (tab == 1 && bookmarks.isEmpty()) {
            loading = true
            bookmarks = pixivUseCases.getUserBookmarks(userId, limit = 40).data?.items.orEmpty()
            loading = false
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = shapes.extraLarge,
            color = colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(0.84f).fillMaxHeight(0.86f)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                // 头部：画师头像、昵称、统计、关注按钮与批量下载
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Box(modifier = Modifier.size(56.dp).clip(CircleShape)) {
                            PtiloAsyncImage(
                                url = profile?.avatarUrl.orEmpty(),
                                settings = settings,
                                contentDescription = profile?.name ?: initialUserName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(profile?.name ?: initialUserName, style = typography.titleLarge)
                            Text(
                                text = buildString {
                                    append("UID $userId")
                                    profile?.account?.takeIf { it.isNotBlank() }?.let { append(" • @$it") }
                                    profile?.let {
                                        append(" • 插画 ${it.totalIllusts} • 关注 ${it.totalFollowUsers}")
                                    }
                                },
                                style = typography.bodySmall,
                                color = colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        val isFollowed = profile?.isFollowed == true
                        Button(
                            onClick = {
                                if (followBusy) return@Button
                                followBusy = true
                                scope.launch {
                                    val res = if (isFollowed) pixivUseCases.unfollowUser(userId)
                                    else pixivUseCases.followUser(userId)
                                    if (res.ok) {
                                        profile = profile?.copy(isFollowed = !isFollowed)
                                        onShowMessage(if (!isFollowed) "已关注 ${profile?.name ?: initialUserName}" else "已取消关注")
                                    } else {
                                        onShowMessage(res.error?.message ?: "操作失败")
                                    }
                                    followBusy = false
                                }
                            },
                            enabled = !followBusy,
                            shape = CircleShape
                        ) {
                            Text(if (isFollowed) "已关注 ✓" else "+ 关注画师")
                        }

                        FilledTonalButton(
                            onClick = {
                                scope.launch {
                                    onShowMessage("开始批量下载画师 #$userId 作品...")
                                    val res = downloadUseCases.downloadUserIllustrations(userId, limit = 15)
                                    onShowMessage(if (res.ok) "已批量加入 ${res.data?.count ?: 0} 个下载任务" else (res.error?.message ?: "批量下载失败"))
                                }
                            },
                            shape = CircleShape
                        ) {
                            Icon(painterResource(Res.drawable.arrow_down), contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("批量下载")
                        }

                        FilledTonalIconButton(onClick = onDismiss, shapes = IconButtonDefaults.shapes()) {
                            Icon(painterResource(Res.drawable.clear), contentDescription = "关闭")
                        }
                    }
                }

                profile?.comment?.takeIf { it.isNotBlank() }?.let { comment ->
                    Text(
                        text = comment,
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("画师作品 (${works.size})") }, shape = CircleShape)
                    FilterChip(selected = tab == 1, onClick = { tab = 1 }, label = { Text("画师收藏 (${bookmarks.size})") }, shape = CircleShape)
                }

                val currentItems = if (tab == 0) works else bookmarks
                if (loading && currentItems.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else if (currentItems.isEmpty()) {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("暂无公开作品", color = colorScheme.onSurfaceVariant)
                    }
                } else {
                    LazyVerticalStaggeredGrid(
                        columns = StaggeredGridCells.Adaptive(minSize = 185.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalItemSpacing = 12.dp,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(currentItems, key = { it.id }) { illust ->
                            Surface(
                                shape = TomatoShapeDefaults.cardShape,
                                color = colorScheme.surfaceBright,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(TomatoShapeDefaults.cardShape)
                                    .clickable {
                                        onSelectIllust(illust)
                                        onDismiss()
                                    }
                            ) {
                                Column {
                                    Box(modifier = Modifier.fillMaxWidth().aspectRatio(0.85f)) {
                                        PtiloAsyncImage(
                                            url = illust.previewUrl,
                                            settings = settings,
                                            contentDescription = illust.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                    Column(modifier = Modifier.padding(10.dp)) {
                                        Text(illust.title.ifBlank { "无题" }, style = typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("♥ ${illust.totalBookmarks} · ${illust.pageCount}P", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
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
