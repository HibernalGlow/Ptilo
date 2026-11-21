package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.PtiloSettings

private val previewIllustPortrait3P = IllustSummaryDto(
    id = 138211772L,
    title = "乘骑",
    authorId = 1001L,
    authorName = "上天入地小白狼",
    previewUrl = "",
    width = 1800,
    height = 2546,
    pageCount = 3,
    totalBookmarks = 1370,
    totalViews = 0,
    isBookmarked = true,
    isAi = false,
    isR18 = false,
    tags = listOf("白发", "兽耳", "机甲少女", "明日方舟", "原创", "紫瞳"),
    tagDetails = listOf(
        WorkTagDto("白发"),
        WorkTagDto("兽耳"),
        WorkTagDto("机甲少女"),
        WorkTagDto("明日方舟"),
        WorkTagDto("原创"),
        WorkTagDto("紫瞳")
    )
)

private val previewComments = listOf(
    IllustCommentDto(id = 1L, userId = 11L, userName = "清风拂晓", comment = "这个仰视构图和光影质感太顶了！", date = "2026-01-01"),
    IllustCommentDto(id = 2L, userId = 12L, userName = "Mika_99", comment = "3P 差分直接收藏了", date = "2026-01-02")
)

@Preview
@Composable
private fun PreviewScrollableSidebarNarrow() {
    TomatoTheme(darkTheme = true) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.width(430.dp).height(820.dp)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                ScrollableSidebarInspectorContent(
                    activeIllust = previewIllustPortrait3P,
                    availableWidthDp = 430f,
                    availableHeightDp = 820f,
                    pageUrls = listOf("", "", ""),
                    activePageIndex = 0,
                    resolvedSeries = null,
                    detailTags = previewIllustPortrait3P.tagDetails,
                    relatedItems = emptyList(),
                    comments = previewComments,
                    commentDraft = "",
                    postingComment = false,
                    bookmarked = true,
                    isWatchLater = false,
                    settings = PtiloSettings(),
                    userTopHeightRatio = null,
                    onChangeTopHeightRatio = {},
                    onSelectPage = {},
                    onOpenViewer = { _, _ -> },
                    onOpenArtist = {},
                    onOpenSeries = { _, _ -> },
                    onSelectRelated = {},
                    onTagClick = {},
                    onDownload = {},
                    onBookmark = {},
                    onDraftChange = {},
                    onSendComment = {},
                    onExpandFullComments = {},
                    onUpdateSettings = {},
                    onMessage = {}
                )
            }
        }
    }
}
