package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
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
import tomato.shared.generated.resources.bookmark_border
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

/**
 * 单行纯输入搜索框文本域：
 * 遵循 Material 3 SearchBar 规范，输入框专注负责单行键入，已选标签由下方独立的 [SearchTagChipsFlowRow] 承载，
 * 避免多标签在胶囊内换行导致搜索条变形臃肿。
 */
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
    val effectivePlaceholder = if (chips.isNotEmpty() && enableChips) "继续添加标签…" else placeholder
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
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 32.dp),
        decorationBox = { innerTextField ->
            Box(contentAlignment = Alignment.CenterStart) {
                if (draft.isEmpty()) {
                    Text(
                        text = effectivePlaceholder,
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

/**
 * Material 3 Expressive 搜索条件 Chip 区（FlowRow 自动换行）：
 * - 最左侧固定放置「存为预设」AssistChip（当 [onSavePreset] 可用时），在竖屏与多标签场景下始终清晰可点、绝不被遮挡；
 * - 其余已输入关键词以标准 Material 3 [InputChip] 展示，空间不足时自然换行而不压缩每个 Chip。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SearchTagChipsFlowRow(
    chips: List<String>,
    onRemoveChip: (String) -> Unit,
    onSavePreset: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    if (chips.isEmpty() && onSavePreset == null) return
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (onSavePreset != null) {
            AssistChip(
                onClick = onSavePreset,
                shape = CircleShape,
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = colorScheme.primaryContainer,
                    labelColor = colorScheme.onPrimaryContainer,
                    leadingIconContentColor = colorScheme.onPrimaryContainer,
                ),
                border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.28f)),
                leadingIcon = {
                    Icon(
                        painter = painterResource(Res.drawable.bookmark_border),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                label = {
                    Text(
                        text = "存为预设",
                        style = typography.labelLarge,
                        maxLines = 1,
                    )
                },
                modifier = Modifier.height(34.dp),
            )
        }
        chips.forEach { chip ->
            InputChip(
                selected = true,
                onClick = { onRemoveChip(chip) },
                shape = CircleShape,
                colors = InputChipDefaults.inputChipColors(
                    selectedContainerColor = colorScheme.secondaryContainer,
                    selectedLabelColor = colorScheme.onSecondaryContainer,
                    selectedTrailingIconColor = colorScheme.onSecondaryContainer,
                ),
                border = null,
                label = {
                    Text(
                        text = chip,
                        style = typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 180.dp),
                    )
                },
                trailingIcon = {
                    IconButton(
                        onClick = { onRemoveChip(chip) },
                        modifier = Modifier.size(20.dp),
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.clear),
                            contentDescription = "移除标签 $chip",
                            modifier = Modifier.size(13.dp),
                        )
                    }
                },
                modifier = Modifier.height(34.dp),
            )
        }
    }
}
