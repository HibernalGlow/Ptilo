package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.pages.BookmarkTagItem
import org.nsh07.pomodoro.ui.workspace.LocalWorkspaceActive
import org.ptilo.core.application.PixivUseCases
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.folder

internal data class SearchOfficialTags(
    val tags: List<BookmarkTagItem> = emptyList(),
    val novel: Boolean = false,
    val available: Boolean = false,
    val loading: Boolean = false,
    val retry: (() -> Unit)? = null
)

@Composable
internal fun rememberSearchOfficialTags(pixiv: PixivUseCases?, account: Long?, novel: Boolean): SearchOfficialTags {
    val enabled = LocalWorkspaceActive.current && !LocalInspectionMode.current
    val available = pixiv != null && account != null
    val publicShelf = rememberOfficialTagShelf(pixiv, account?.let { OfficialTagShelf(it, novel, "public") }, enabled)
    val privateShelf = rememberOfficialTagShelf(pixiv, account?.let { OfficialTagShelf(it, novel, "private") }, enabled)
    val tags = remember(publicShelf.tags, privateShelf.tags) { mergeOfficialTagShelves(publicShelf.tags, privateShelf.tags) }
    val retry = listOfNotNull(publicShelf.retry, privateShelf.retry)
    return SearchOfficialTags(tags, novel, available, publicShelf.loading || privateShelf.loading,
        if (retry.isEmpty()) null else {{ retry.forEach { it() } }})
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchOfficialTagSection(catalog: SearchOfficialTags, onSearch: (String) -> Unit) {
    val kind = if (catalog.novel) "小说" else "插画"
    Text("Pixiv 收藏分类 · $kind", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (catalog.tags.isNotEmpty()) {
        FlowRow(
            Modifier.heightIn(max = 120.dp).verticalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            catalog.tags.forEach { tag ->
                AssistChip(
                    onClick = { onSearch(tag.name) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics {
                        stateDescription = "Pixiv 收藏分类，按分类名搜索"
                    },
                    shape = MaterialTheme.shapes.small,
                    leadingIcon = { Icon(painterResource(Res.drawable.folder), null, Modifier.size(16.dp)) },
                    label = { Text(tag.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                )
            }
        }
    }
    when {
        catalog.loading -> Text("正在读取收藏分类…", style = MaterialTheme.typography.bodySmall)
        catalog.retry != null -> TextButton(onClick = catalog.retry) { Text("分类读取不完整，重试") }
        catalog.tags.isEmpty() -> Text("暂无${kind}收藏分类", style = MaterialTheme.typography.bodySmall)
    }
}
