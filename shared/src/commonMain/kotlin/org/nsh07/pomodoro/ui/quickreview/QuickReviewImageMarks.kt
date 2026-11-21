package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalInspectionMode
import org.koin.compose.koinInject
import org.ptilo.core.application.statistics.StatisticsUseCases
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import org.nsh07.pomodoro.ui.novelfeed.LocalNovelNavigation
import org.nsh07.pomodoro.ui.resolveIllustMediaUrls
import org.ptilo.core.contracts.IllustSummaryDto

internal data class ReviewImageVisit(val workId: Long, val page: Int)

/** Only a focused, decoded image records a visit. Preloading and grid thumbnails never do. */
@Composable
internal fun RememberDisplayedReviewPage(workId: Long, page: Int, accountId: Long? = LocalNovelNavigation.current?.accountId) {
    if (LocalInspectionMode.current) return
    var retry by remember(accountId, workId, page) { mutableIntStateOf(0) }
    var failed by remember(accountId, workId, page) { mutableStateOf(false) }
    LaunchedEffect(accountId, workId, page, retry) {
        failed = false
        try { recordReviewImage(accountId, workId, page) }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { failed = true }
    }
    if (failed) TextButton(onClick = { retry++ }) { Text("已看标记未保存 · 重试") }
}

private val LocalFollowingBadges = compositionLocalOf<Map<String, String>> { emptyMap() }

internal fun followingImageBadges(works: List<IllustSummaryDto>, marks: Map<Long, QuickReviewWorkState>) = buildMap {
    for (work in works) {
        val saved = marks[work.id] ?: QuickReviewWorkState(work.id)
        if (saved.status == QuickReviewReadState.UNREAD && !work.isBookmarked) continue
        val state = if (work.isBookmarked && !saved.ignoreBookmarkRead) saved.withSeenPage(0) else saved
        val complete = state.firstUnseen(work) == null
        val urls = resolveIllustMediaUrls(work)
        fun badge(page: Int): String? = when {
            state.status == QuickReviewReadState.SKIPPED -> "已跳过"
            complete -> "已看完"
            page in state.seenPages || (page == 0 && state.seenPages.isEmpty() && state.status == QuickReviewReadState.VIEWED) -> "这张已看"
            else -> null
        }
        if (work.previewUrl.isNotBlank()) badge(0)?.let { put(work.previewUrl, it) }
        urls.forEachIndexed { page, url -> badge(page)?.let { put(url, it) } }
    }
}

@Composable
internal fun FollowingImageMarks(accountId: Long?, works: List<IllustSummaryDto>, content: @Composable () -> Unit) {
    if (accountId != null && !LocalInspectionMode.current) {
        val statistics = koinInject<StatisticsUseCases>()
        LaunchedEffect(accountId) {
            try { importHistoricalReviewMarks(accountId, statistics) }
            catch (e: CancellationException) { throw e }
            catch (_: Exception) { /* Retry on next entry; never guess from device-wide history. */ }
        }
    }
    if (LocalInspectionMode.current) { content(); return }
    val marks = rememberReviewMarks(accountId)
    val badges = remember(works, marks) { followingImageBadges(works, marks) }
    CompositionLocalProvider(LocalFollowingBadges provides badges, content = content)
}

@Composable
internal fun FollowingImageBadge(url: String, modifier: Modifier) {
    val text = LocalFollowingBadges.current[url] ?: return
    ReviewImageBadge(text, modifier)
}

@Composable
internal fun ReviewImageBadge(text: String, modifier: Modifier = Modifier) {
    Surface(modifier.padding(4.dp), shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Text(text, Modifier.padding(horizontal = 6.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall)
    }
}
