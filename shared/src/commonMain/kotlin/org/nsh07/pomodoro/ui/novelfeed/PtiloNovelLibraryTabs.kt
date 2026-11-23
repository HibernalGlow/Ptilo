package org.nsh07.pomodoro.ui.novelfeed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.PtiloConnectedTabGroup

internal enum class NovelLibraryTab(val label: String, val source: NovelFeedSource?) {
    BOOKMARKS("我的收藏", NovelFeedSource.Bookmarks),
    RECOMMENDATION_HISTORY("推荐历史", null),
    HISTORY("浏览历史", NovelFeedSource.History),
    MARKERS("阅读书签", NovelFeedSource.Markers)
}

@Composable
internal fun NovelLibraryTabs(
    selected: NovelLibraryTab,
    onSelect: (NovelLibraryTab) -> Unit,
    contentSwitch: (@Composable () -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PtiloConnectedTabGroup(
            items = NovelLibraryTab.entries,
            selectedItem = selected,
            label = { it.label },
            onSelect = onSelect,
            scrollable = true,
            modifier = Modifier.weight(1f)
        )
        contentSwitch?.invoke()
    }
}
