package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.pages.BookmarkTagItem
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetScope
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetSizeClass
import org.ptilo.core.domain.WidgetSpan

private val sampleTags = listOf("夜空", "オリジナル", "具有较长名字的标签示例用于窄屏预览", "星光", "Blue Sky", "插画")

@Preview(name = "Favorite tags · narrow reading", widthDp = 360, heightDp = 480)
@Composable
private fun FavoriteTagsReadingPreview() = FavoriteTagsPreview(dark = false)

@Preview(name = "Favorite tags · Pixiv categories only", widthDp = 360, heightDp = 360)
@Composable
private fun FavoriteTagsOfficialOnlyPreview() = FavoriteTagsPreview(dark = true, tags = emptyList())

@Preview(name = "Favorite tags · narrow multi-select", widthDp = 360, heightDp = 430)
@Composable
private fun FavoriteTagsMultiSelectPreview() = FavoriteTagsPreview(dark = true, selected = sampleTags.take(2))

@Preview(name = "Favorite tags · phone editing", widthDp = 360, heightDp = 400)
@Composable
private fun FavoriteTagsEditingPreview() = FavoriteTagsPreview(dark = false, editing = true)

@Composable
internal fun FavoriteTagsPreview(
    dark: Boolean, editing: Boolean = false, selected: List<String> = emptyList(), tags: List<String> = sampleTags
) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        ProvideExpressiveShapes(settings = org.ptilo.core.domain.PtiloSettings()) {
            Surface(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    FavoriteTagsWidget(
                        scope = PtiloWidgetScope(
                            id = SearchWidgetIds.FAVORITE_TAGS,
                            effectiveSpan = WidgetSpan.WIDE_2X1,
                            declaredSpan = WidgetSpan.BANNER_4X1,
                            sizeClass = PtiloWidgetSizeClass.WIDE,
                            widthDp = 336.dp,
                            heightDp = 132.dp,
                            isEditing = editing,
                            flexibleHeight = true
                        ),
                        tags = tags,
                        onSearch = {},
                        initialSelectedTags = selected,
                        batchActions = PtiloTagBatchActions(sampleTags.map(::normalizeTagKey).toSet(), setOf("夜空")) { _, _ -> },
                        officialCatalog = SearchOfficialTags(
                            tags = listOf(BookmarkTagItem("构图参考", 24), BookmarkTagItem("风景", 8)), available = true
                        )
                    )
                }
            }
        }
    }
}
