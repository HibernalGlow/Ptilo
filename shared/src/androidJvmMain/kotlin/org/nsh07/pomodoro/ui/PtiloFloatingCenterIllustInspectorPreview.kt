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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.DetailPresentationStyle
import org.ptilo.core.domain.DetailSidebarSide
import org.ptilo.core.domain.PtiloSettings

private val previewIllustShortTitle = IllustSummaryDto(
    id = 140001L,
    title = "🦊🦊🦊",
    authorId = 9991L,
    authorName = "秋日小狐",
    previewUrl = "",
    width = 1200,
    height = 1800,
    pageCount = 1,
    totalBookmarks = 888,
    totalViews = 3200,
    isBookmarked = false,
    isAi = false,
    isR18 = false,
    tags = listOf("狐", "原创", "兽耳"),
    tagDetails = listOf(WorkTagDto("狐"), WorkTagDto("原创"), WorkTagDto("兽耳"))
)

private val previewIllustLongTitle = IllustSummaryDto(
    id = 140002L,
    title = "冬日列车以及一个会被自动换行的超长标题示例全景",
    authorId = 9992L,
    authorName = "绿色车窗与长名字画师",
    previewUrl = "",
    width = 1200,
    height = 1800,
    pageCount = 2,
    totalBookmarks = 1250,
    totalViews = 5600,
    isBookmarked = true,
    isAi = false,
    isR18 = false,
    tags = listOf("冬景", "原创", "列车"),
    tagDetails = listOf(WorkTagDto("冬景"), WorkTagDto("原创"), WorkTagDto("列车"))
)

@Composable
private fun FloatingInspectorPreviewContainer(
    illust: IllustSummaryDto,
    width: Dp,
    height: Dp,
    darkTheme: Boolean = true
) {
    TomatoTheme(darkTheme = darkTheme) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            modifier = Modifier.width(width).height(height)
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                FloatingCenterIllustInspector(
                    illust = illust,
                    detailTags = illust.tagDetails,
                    detailCaption = "预览测试说明文字",
                    pageUrls = listOf("https://example.com/p0.jpg"),
                    activePageIndex = 0,
                    resolvedSeries = null,
                    relatedItems = emptyList(),
                    relatedStatus = InspectorLoadStatus.Ready,
                    comments = emptyList(),
                    commentsStatus = InspectorLoadStatus.Ready,
                    bookmarked = illust.isBookmarked,
                    isWatchLater = false,
                    settings = PtiloSettings(),
                    isPhone = true,
                    presentationStyle = DetailPresentationStyle.FLOATING_CENTER,
                    sidebarSide = DetailSidebarSide.RIGHT,
                    artworkTabs = null,
                    onChangeStyle = { _, _ -> },
                    onSelectPage = {},
                    onOpenViewer = { _, _ -> },
                    onOpenArtist = {},
                    onOpenSeries = { _, _ -> },
                    onSelectRelated = {},
                    onRetryRelated = {},
                    onTagClick = {},
                    onBookmark = {},
                    onDownload = {},
                    onOpenComments = {},
                    onUpdateSettings = {},
                    onOpenFileWithProgram = { Result.success(Unit) },
                    onMessage = {},
                    onClose = {}
                )
            }
        }
    }
}

/** 360dp 基线（最严窄屏）+ 短标题：标题与作者同在一行，无挤压截断 */
@Preview
@Composable
private fun PreviewFloatingCenterShortTitleNarrowDark() {
    FloatingInspectorPreviewContainer(
        illust = previewIllustShortTitle,
        width = 360.dp,
        height = 760.dp,
        darkTheme = true
    )
}

/** 400dp 基线（主力测试机）+ 短标题：标题与作者同在一行 */
@Preview
@Composable
private fun PreviewFloatingCenterShortTitleStandardDark() {
    FloatingInspectorPreviewContainer(
        illust = previewIllustShortTitle,
        width = 400.dp,
        height = 890.dp,
        darkTheme = true
    )
}

/** 360dp 基线 + 长标题：标题独占行，作者另起一行完整显示 */
@Preview
@Composable
private fun PreviewFloatingCenterLongTitleNarrowDark() {
    FloatingInspectorPreviewContainer(
        illust = previewIllustLongTitle,
        width = 360.dp,
        height = 760.dp,
        darkTheme = true
    )
}

/** 400dp 基线 + 长标题浅色主题 */
@Preview
@Composable
private fun PreviewFloatingCenterLongTitleStandardLight() {
    FloatingInspectorPreviewContainer(
        illust = previewIllustLongTitle,
        width = 400.dp,
        height = 890.dp,
        darkTheme = false
    )
}
