package org.nsh07.pomodoro.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetAccentRole
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetCardShell
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetDescriptor
import org.nsh07.pomodoro.ui.widgets.PtiloWidgetScope
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.WidgetSpan
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.favorite

internal fun favoriteTagsWidgetDescriptor(
    tags: List<String>,
    onSearch: (String) -> Unit,
    officialCatalog: @Composable () -> SearchOfficialTags = { SearchOfficialTags() }
) = PtiloWidgetDescriptor(
    id = SearchWidgetIds.FAVORITE_TAGS,
    title = "收藏标签",
    subtitle = "单击搜索，或多选后批量操作",
    defaultSpan = WidgetSpan.BANNER_4X1,
    supportedSpans = listOf(WidgetSpan.WIDE_2X1, WidgetSpan.WIDE_3X1, WidgetSpan.BANNER_4X1),
    accentRole = PtiloWidgetAccentRole.TERTIARY,
    flexibleHeight = true
) {
    FavoriteTagsWidget(this, tags, onSearch, officialCatalog = officialCatalog())
}

@Composable
internal fun FavoriteTagsWidget(
    scope: PtiloWidgetScope,
    tags: List<String>,
    onSearch: (String) -> Unit,
    initialSelectedTags: List<String> = emptyList(),
    batchActions: PtiloTagBatchActions? = null,
    officialCatalog: SearchOfficialTags = SearchOfficialTags()
) {
    val total = tags.size + officialCatalog.tags.size
    val workTags = remember(tags) { tags.map { WorkTagDto(it) } }
    PtiloWidgetCardShell(
        scope = scope,
        icon = Res.drawable.favorite,
        title = "收藏标签",
        badgeText = total.takeIf { it > 0 }?.toString(),
        accentRole = PtiloWidgetAccentRole.TERTIARY,
        index = 4
    ) {
        if (scope.isEditing) {
            Text("共 $total 个标签和分类", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            if (workTags.isNotEmpty()) {
                PtiloTagCollection(
                    tags = workTags,
                    onTagClick = onSearch,
                    showTitle = false,
                    initialExpanded = true,
                    initialSelectionMode = initialSelectedTags.isNotEmpty(),
                    initialSelectedTags = initialSelectedTags,
                    sectionTitle = "收藏标签",
                    maxExpandedHeight = 162.dp,
                    batchActions = batchActions
                )
            }
            if (officialCatalog.available || officialCatalog.tags.isNotEmpty()) {
                SearchOfficialTagSection(officialCatalog, onSearch)
            }
            if (total == 0 && !officialCatalog.loading && officialCatalog.retry == null) {
                Text(
                    if (officialCatalog.available) "可从作品标签的菜单选择「收藏此标签」，加入快捷搜索。"
                    else "可从作品标签的菜单添加快捷搜索；登录 Pixiv 后可查看收藏分类。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
