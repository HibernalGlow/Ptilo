package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.clear

/**
 * 搜索框的标签视图状态：[chips] 是 query 中所有空格分隔的词（最后一个词也算），
 * [draft] 是当前正在输入、尚未提交的词。
 */
internal data class SearchTagInputState(
    val chips: List<String>,
    val draft: String,
)

internal fun chipsFromSearchQuery(query: String): List<String> =
    query.split(' ').map { it.trim() }.filter { it.isNotEmpty() }

internal fun buildSearchTagQuery(chips: List<String>, draft: String): String = buildString {
    append(chips.joinToString(" "))
    if (draft.isNotEmpty()) {
        if (isNotEmpty()) append(' ')
        append(draft)
    }
}

/** 含空格的输入直接拆成标签（最后一个词也自动成为标签）；不含空格则只是草稿。 */
internal fun commitSearchTagDraft(current: SearchTagInputState, input: String): SearchTagInputState {
    if (!input.contains(' ')) return current.copy(draft = input)
    val tokens = input.split(' ').map { it.trim() }.filter { it.isNotEmpty() }
    val chips = buildList {
        addAll(current.chips)
        tokens.forEach { token -> if (token !in this) add(token) }
    }
    return SearchTagInputState(chips, "")
}

/** 提交时把输入框里最后一个词也自动变成标签，无需再敲空格。 */
internal fun commitDraftIntoChips(chips: List<String>, draft: String): List<String> {
    val token = draft.trim()
    if (token.isEmpty() || token in chips) return chips
    return chips + token
}

internal fun removeSearchTagChip(current: SearchTagInputState, chip: String): SearchTagInputState =
    current.copy(chips = current.chips.filterNot { it == chip })

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchTagInputField(
    chips: List<String>,
    draft: String,
    onDraftChange: (String) -> Unit,
    onChipsChange: (List<String>) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    imeAction: ImeAction = ImeAction.Search,
    enableChips: Boolean = true,
    onSearch: () -> Unit = {},
) {
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        chips.forEach { chip ->
            SearchTagChip(
                text = chip,
                onRemove = { onChipsChange(chips.filterNot { it == chip }) },
            )
        }
        BasicTextField(
            value = draft,
            onValueChange = { input ->
                if (enableChips) {
                    val next = commitSearchTagDraft(SearchTagInputState(chips, draft), input)
                    if (next.draft != draft) onDraftChange(next.draft)
                    if (next.chips != chips) onChipsChange(next.chips)
                } else {
                    onDraftChange(input)
                }
            },
            singleLine = true,
            textStyle = typography.bodyMedium.copy(color = colorScheme.onSurface),
            cursorBrush = SolidColor(colorScheme.primary),
            keyboardOptions = KeyboardOptions(imeAction = imeAction),
            keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            modifier = Modifier
                .heightIn(min = 32.dp)
                .weight(1f, fill = true)
                .widthIn(min = 72.dp),
            decorationBox = { innerTextField ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (draft.isEmpty() && chips.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    innerTextField()
                }
            },
        )
    }
}

@Composable
private fun SearchTagChip(
    text: String,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = CircleShape,
        color = colorScheme.secondaryContainer,
        contentColor = colorScheme.onSecondaryContainer,
        modifier = modifier.height(32.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(start = 12.dp, end = 3.dp),
        ) {
            Text(
                text = text,
                style = typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 160.dp),
            )
            Spacer(Modifier.width(4.dp))
            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(26.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.clear),
                    contentDescription = "移除标签 $text",
                    modifier = Modifier.size(13.dp),
                )
            }
        }
    }
}
