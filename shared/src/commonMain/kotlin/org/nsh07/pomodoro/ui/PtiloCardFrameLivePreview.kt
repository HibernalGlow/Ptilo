package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.FeedLayoutMode
import org.ptilo.core.domain.PtiloSettings

private val cardPreviewIllust = IllustSummaryDto(
    id = 82, title = "夏夜星轨与海风", authorId = 83, authorName = "纸风车工作室",
    width = 480, height = 270, pageCount = 1, totalBookmarks = 4820, totalViews = 11625,
    isBookmarked = true, isAi = false, isR18 = false,
    tags = listOf("夜空", "风景", "原创"), previewUrl = "fixture:card-frame"
)

@Composable
internal fun CardFrameLivePreview(settings: PtiloSettings, layout: FeedLayoutMode) {
    CompositionLocalProvider(LocalInspectionMode provides true, LocalPtiloOpenArtist provides null) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = 300.dp)) {
                when (layout) {
                    FeedLayoutMode.MASONRY -> PtiloIllustMasonryCard(cardPreviewIllust, settings, false, {}, {})
                    FeedLayoutMode.SOCIAL -> PtiloSocialIllustPost(cardPreviewIllust, settings, false, {}, {})
                }
            }
        }
    }
}
