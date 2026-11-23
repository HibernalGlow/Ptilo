package org.nsh07.pomodoro.ui.quickreview

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.NovelSummaryDto

@Preview(name = "Quick Review — compact light", widthDp = 360, heightDp = 720)
@Composable
private fun QuickReviewCompactPreview() = ReviewPreview(
    dark = false,
    state = sampleReviewState,
    windowTier = org.nsh07.pomodoro.ui.PtiloWindowTier.PHONE,
    asSpecialPanel = true
)

@Preview(name = "Quick Review — compact dark", widthDp = 360, heightDp = 720)
@Composable
private fun QuickReviewCompactDarkPreview() = ReviewPreview(
    dark = true,
    state = sampleReviewState,
    windowTier = org.nsh07.pomodoro.ui.PtiloWindowTier.PHONE,
    asSpecialPanel = true
)

@Preview(name = "Quick Review — expanded dark", widthDp = 1024, heightDp = 760)
@Composable
private fun QuickReviewExpandedPreview() = ReviewPreview(
    dark = true,
    state = sampleReviewState.copy(preferences = QuickReviewPreferences(layout = QuickReviewLayout.FOCUSED)),
    asSpecialPanel = true
)

@Preview(name = "Following image — partially viewed", widthDp = 200, heightDp = 140)
@Composable
private fun FollowingImageBadgePreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface(color = colorScheme.tertiaryContainer) {
            Box(contentAlignment = Alignment.TopEnd) { ReviewImageBadge("这张已看") }
        }
    }
}

@Preview(name = "Quick Review — settings", widthDp = 360, heightDp = 780)
@Composable
private fun QuickReviewSettingsPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            QuickReviewSettingsContent(QuickReviewPreferences(), hasAccount = true, onSave = {}, Modifier.padding(24.dp))
        }
    }
}

@Preview(name = "Quick Review — new batch", widthDp = 360, heightDp = 640)
@Composable
private fun QuickReviewStartPreview() = ReviewPreview(
    dark = false,
    state = QuickReviewPageState(),
    windowTier = org.nsh07.pomodoro.ui.PtiloWindowTier.PHONE,
    asSpecialPanel = true
)

@Preview(name = "Quick Review — restart required", widthDp = 360, heightDp = 640)
@Composable
private fun QuickReviewRestartPreview() = ReviewPreview(
    dark = true,
    state = QuickReviewPageState(error = QUICK_REVIEW_RESTART_MESSAGE, requiresRestart = true)
)

@Composable
private fun ReviewPreview(
    dark: Boolean,
    state: QuickReviewPageState,
    windowTier: org.nsh07.pomodoro.ui.PtiloWindowTier = org.nsh07.pomodoro.ui.PtiloWindowTier.DESKTOP,
    asSpecialPanel: Boolean = false
) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface {
            QuickReviewPage(
                state = state,
                settings = org.ptilo.core.domain.PtiloSettings(),
                windowTier = windowTier,
                selectedIllustId = null,
                bottomPadding = if (asSpecialPanel) 0.dp else 24.dp,
                hasAccount = true,
                accountId = null,
                onAction = {},
                onSelectIllust = {},
                onQuickDownload = {},
                onOpenNovel = {},
                onMinimize = if (asSpecialPanel) ({}) else null,
                onClose = if (asSpecialPanel) ({}) else null,
                isBubble = asSpecialPanel,
                onTogglePresentation = {}
            )
        }
    }
}

private val sampleWork = IllustSummaryDto(
    id = 1,
    title = "入夜后的树影与穿过街道的风",
    authorId = 1,
    authorName = "示例画师",
    width = 900,
    height = 1200,
    pageCount = 3,
    totalBookmarks = 0,
    totalViews = 0,
    isBookmarked = false,
    isAi = false,
    isR18 = false,
    tags = emptyList(),
    previewUrl = "preview-1",
    pageUrls = listOf("preview-1", "preview-2", "preview-3")
)

private val sampleReviewState = QuickReviewPageState(
    batch = QuickReviewBatchSnapshot(
        id = "preview",
        accountId = null,
        createdAt = 0L,
        workIds = listOf(1L, 2L, 3L),
        works = listOf(sampleWork, sampleWork.copy(id = 2), sampleWork.copy(id = 3)),
        currentIndex = 1,
        lastPageByWork = mapOf(2L to 1)
    ),
    status = QuickReviewReadState.VIEWED,
    reviewedCount = 1,
    canUndo = true,
    statuses = mapOf(1L to QuickReviewReadState.READ, 2L to QuickReviewReadState.VIEWED)
)

@Preview(name = "Quick Review — focused novel", widthDp = 400, heightDp = 740)
@Composable
private fun QuickReviewNovelPreview() = ReviewPreview(
    dark = true,
    state = QuickReviewPageState(
        batch = QuickReviewBatchSnapshot(
            id = "novel-preview", accountId = 1, createdAt = 0L, workIds = listOf(1L), works = emptyList(),
            novels = listOf(NovelSummaryDto(
                id = 1, title = "穿过街道的风", authorId = 1, authorName = "示例作者", textLength = 3000,
                totalBookmarks = 0, isBookmarked = false, tags = emptyList(), coverUrl = "novel-cover"
            ))
        ),
        preferences = QuickReviewPreferences(layout = QuickReviewLayout.FOCUSED, media = QuickReviewMedia.NOVELS)
    )
)
