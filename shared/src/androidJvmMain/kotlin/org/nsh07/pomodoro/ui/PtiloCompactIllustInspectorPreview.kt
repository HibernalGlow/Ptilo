package org.nsh07.pomodoro.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustCommentDto
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.PtiloSettings

private val compactPreviewWork = IllustSummaryDto(
    id = 1L,
    title = "冬日列车以及一个会被省略号收起的超长标题",
    authorId = 2L,
    authorName = "綠色车窗",
    width = 1000,
    height = 2200,
    pageCount = 1,
    totalBookmarks = 42,
    totalViews = 120,
    isBookmarked = false,
    isAi = false,
    isR18 = false,
    tags = emptyList(),
    previewUrl = "",
    tagDetails = listOf(WorkTagDto("冬景"), WorkTagDto("原创"), WorkTagDto("列车车窗里的冬日长标签"), WorkTagDto("旅行"))
)

private val compactPreviewComments = listOf(
    IllustCommentDto(1L, "喜欢画面上方的天空和车窗，这是一段会被折叠成一行的长评论。", "", 2L, "林"),
    IllustCommentDto(2L, "配色真好看。", "", 3L, "Mika")
)

@Preview
@Composable
private fun PreviewCompactDetailPortraitDark() {
    CompactInspectorPreview(360.dp, 610.dp, true, CompactInspectorPlacement.Stacked)
}

@Preview
@Composable
private fun PreviewCompactDetailMultiPageDark() {
    CompactInspectorPreview(360.dp, 610.dp, true, CompactInspectorPlacement.Stacked, multiPage = true)
}

@Preview
@Composable
private fun PreviewCompactDetailLandscapeLight() {
    CompactInspectorPreview(660.dp, 256.dp, false, CompactInspectorPlacement.Beside)
}

@Preview
@Composable
private fun PreviewCompactDetailUltraWideDark() {
    CompactInspectorPreview(660.dp, 256.dp, true, CompactInspectorPlacement.Beside, ultraWide = true)
}

@Preview
@Composable
private fun PreviewCompactDetailSidebarDark() {
    CompactInspectorPreview(424.dp, 720.dp, true, CompactInspectorPlacement.Stacked, shortArtwork = true)
}

@Preview
@Composable
private fun PreviewCompactDetailComments() {
    TomatoTheme(darkTheme = true, dynamicColor = false) {
        Surface(Modifier.size(424.dp, 300.dp), color = colorScheme.surfaceContainerLow) {
            Column {
                InspectorCommentsHeader(compactPreviewComments.size, onBack = {}, requestFocus = false)
                HorizontalDivider()
                InspectorFullComments(
                    comments = compactPreviewComments,
                    status = InspectorLoadStatus.Ready,
                    initialCommentId = 2L,
                    onRetry = {},
                    commentDraft = "",
                    postingComment = false,
                    settings = PtiloSettings(),
                    onDraftChange = {},
                    onSendComment = {},
                    onBack = {},
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun CompactInspectorPreview(
    width: Dp,
    height: Dp,
    dark: Boolean,
    placement: CompactInspectorPlacement,
    shortArtwork: Boolean = false,
    ultraWide: Boolean = false,
    multiPage: Boolean = false
) {
    val showTitle = height >= 290.dp
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface(modifier = Modifier.size(width, height), color = colorScheme.surfaceContainerLow) {
            val settings = remember { PtiloSettings() }
            val work = when {
                ultraWide -> compactPreviewWork.copy(width = 2560, height = 860)
                placement == CompactInspectorPlacement.Beside -> compactPreviewWork.copy(width = 1600, height = 900, type = "ugoira")
                shortArtwork -> compactPreviewWork.copy(width = 1000, height = 680)
                multiPage -> compactPreviewWork.copy(pageCount = 3)
                else -> compactPreviewWork
            }
            val pageUrls = if (multiPage) List(work.pageCount) { "" } else listOf("")
            val ratio = work.width.toFloat() / work.height.toFloat()
            CompactIllustInspector(
                placement = placement,
                naturalMediaHeight = (width - 20.dp) / ratio,
                imageAspectRatio = ratio,
                media = { overlay ->
                    CompactInspectorMedia(
                        illust = work,
                        pageUrls = pageUrls,
                        activePageIndex = 0,
                        onSelectPage = {},
                        onOpenViewer = { _, _ -> },
                        overlay = overlay,
                        floatingTitle = {
                            CompactFloatingTitle(
                                illust = work,
                                singleLineRow = overlay == MediaLetterboxOverlay.TopBottomTitleAndActions,
                                onOpenArtist = {}
                            )
                        },
                        floatingActions = { vertical ->
                            CompactFloatingActions(
                                illust = work,
                                bookmarked = false,
                                vertical = vertical,
                                onDownload = {},
                                onBookmark = {}
                            )
                        }
                    ) { _, modifier, _ ->
                        SyntheticArtwork(work, modifier)
                    }
                },
                information = { overlay ->
                    if (overlay == MediaLetterboxOverlay.None || overlay == MediaLetterboxOverlay.SideActionsOnly) {
                        CompactInspectorHeading(
                            illust = work,
                            bookmarked = false,
                            onOpenArtist = {},
                            onDownload = {},
                            onBookmark = {},
                            showActions = overlay == MediaLetterboxOverlay.None
                        )
                    }
                    InspectorTagsModule(work, work.tagDetails, {}, showTitle = showTitle)
                    InspectorRelatedPreviewContent(
                        items = List(12) { index ->
                            work.copy(id = 3L + index, title = "相关作品 ${index + 1}", width = 600 + (index % 3) * 650, height = 900)
                        },
                        availableHeight = if (shortArtwork) 208.dp else 64.dp,
                        onSelect = {},
                        showTitle = showTitle
                    ) { related -> SyntheticArtwork(related, Modifier.fillMaxSize()) }
                    InspectorCommentStrip(compactPreviewComments, InspectorLoadStatus.Ready, settings, onOpenComments = { _ -> })
                }
            )
        }
    }
}

@Composable
private fun SyntheticArtwork(work: IllustSummaryDto, modifier: Modifier) {
    val base = colorScheme.tertiaryContainer
    val accent = colorScheme.tertiary
    val painter = remember(work.width, work.height, base, accent) {
        object : Painter() {
            override val intrinsicSize = Size(work.width.toFloat(), work.height.toFloat())

            override fun DrawScope.onDraw() {
                drawRect(base)
                drawCircle(accent, size.minDimension / 4f, center = Offset(size.width * .54f, size.height * .32f))
                drawRect(accent, Offset(0f, size.height * .78f), Size(size.width, size.height * .22f))
                drawRect(Color.White, size = Size(size.width, 3.dp.toPx()))
            }
        }
    }
    Image(painter, contentDescription = "预览用画作", contentScale = ContentScale.Fit, modifier = modifier)
}
