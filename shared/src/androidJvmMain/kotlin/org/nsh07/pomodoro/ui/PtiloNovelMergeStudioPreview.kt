package org.nsh07.pomodoro.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.domain.NovelMergeCandidate

private val sampleNovelMergeCandidates = listOf(
    NovelMergeCandidate(
        novelId = 1001L,
        title = "序章 星夜下的约定",
        authorName = "林雾",
        seriesId = 11L,
        seriesTitle = "星夜物语",
        textLength = 3400,
        totalBookmarks = 420
    ),
    NovelMergeCandidate(
        novelId = 1002L,
        title = "第2章 拂晓列车",
        authorName = "林雾",
        seriesId = 11L,
        seriesTitle = "星夜物语",
        textLength = 6200,
        totalBookmarks = 510
    ),
    NovelMergeCandidate(
        novelId = 2001L,
        title = "白塔巡检日志 · 上篇",
        authorName = "白鸮",
        seriesId = 22L,
        seriesTitle = "白塔档案",
        textLength = 4800,
        totalBookmarks = 290
    ),
    NovelMergeCandidate(
        novelId = 3001L,
        title = "独立短篇：雨夜咖啡馆",
        authorName = "千羽",
        seriesId = null,
        seriesTitle = null,
        textLength = 2100,
        totalBookmarks = 180
    )
)

@Preview(name = "Novel Merge Studio Phone 360dp", widthDp = 360, heightDp = 760)
@Composable
private fun PtiloNovelMergeStudioPhonePreview() {
    TomatoTheme {
        PtiloNovelMergeStudioContent(
            candidates = sampleNovelMergeCandidates,
            onDismiss = {},
            onConfirm = {}
        )
    }
}

@Preview(name = "Novel Merge Studio Desktop Dark", widthDp = 720, heightDp = 760)
@Composable
private fun PtiloNovelMergeStudioDesktopDarkPreview() {
    TomatoTheme(darkTheme = true) {
        PtiloNovelMergeStudioContent(
            candidates = sampleNovelMergeCandidates,
            onDismiss = {},
            onConfirm = {}
        )
    }
}
