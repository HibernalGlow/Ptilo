package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import org.nsh07.pomodoro.ui.novelfeed.NovelNavigation
import org.ptilo.core.contracts.UserSummaryDto
import org.ptilo.core.domain.PtiloSettings

@Composable
internal fun PtiloFollowingUserRail(navigation: NovelNavigation, settings: PtiloSettings) {
    val accountId = navigation.accountId ?: return
    var users by remember(accountId) { mutableStateOf<List<UserSummaryDto>>(emptyList()) }
    var cursor by remember(accountId) { mutableStateOf<String?>(null) }
    var loading by remember(accountId) { mutableStateOf(false) }
    var error by remember(accountId) { mutableStateOf<String?>(null) }
    var request by remember(accountId) { mutableStateOf(0) }

    LaunchedEffect(accountId, request) {
        loading = true
        error = null
        val response = navigation.pixiv.getRecommendedUsers(cursor = if (request == 0) null else cursor)
        if (!currentCoroutineContext().isActive) return@LaunchedEffect
        if (response.ok) {
            val page = response.data
            users = (users + page?.items.orEmpty()).distinctBy { it.id }
            cursor = page?.nextCursor
        } else {
            error = response.error?.message ?: "推荐画师加载失败"
        }
        loading = false
    }

    if (users.isNotEmpty() || error != null) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("推荐画师", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                if (error != null || cursor != null) {
                    TextButton(onClick = { if (!loading) request++ }, enabled = !loading) {
                        Text(if (error != null) "重试" else "更多")
                    }
                }
            }
            if (error != null && users.isEmpty()) {
                Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(users, key = { it.id }) { user ->
                    Column(
                        modifier = Modifier.width(64.dp).clickable { navigation.author(user.id, user.name) },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        PtiloAsyncImage(
                            url = user.avatarUrl,
                            contentDescription = user.name,
                            contentScale = ContentScale.Crop,
                            settings = settings,
                            modifier = Modifier.size(48.dp).clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        )
                        Text(user.name, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
