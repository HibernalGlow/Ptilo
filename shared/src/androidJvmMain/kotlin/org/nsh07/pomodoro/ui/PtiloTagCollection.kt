package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.WorkTagDto

internal fun toggleComboSearchTag(selected: List<String>, tagName: String): List<String> {
    val trimmed = tagName.trim()
    if (trimmed.isEmpty()) return selected
    return if (trimmed in selected) selected.filterNot { it == trimmed } else selected + trimmed
}

internal fun buildComboSearchTagQuery(selected: List<String>): String =
    selected.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" ")

/** Shared by work details and the favorite-tag widget: tap a tag to open its action menu, or select tags for bulk actions. */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloTagCollection(
    tags: List<WorkTagDto>,
    onTagClick: (String) -> Unit,
    resetKey: Any? = null,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    initialExpanded: Boolean = false,
    initialSelectionMode: Boolean = false,
    initialSelectedTags: List<String> = emptyList(),
    sectionTitle: String = "作品标签",
    maxExpandedHeight: Dp? = null,
    batchActions: PtiloTagBatchActions? = null,
    onMenuSearchTag: ((String) -> Unit)? = null
) {
    if (tags.isEmpty()) return

    val actions = batchActions ?: if (LocalInspectionMode.current) {
        remember { PtiloTagBatchActions(emptySet(), emptySet()) { _, _ -> } }
    } else {
        rememberTagBatchActions()
    }
    var expanded by remember(resetKey) { mutableStateOf(initialExpanded) }
    var selectionMode by remember(resetKey) { mutableStateOf(initialSelectionMode) }
    var selection by remember(resetKey) { mutableStateOf(initialSelectedTags) }
    val displayTags = remember(tags, actions.mutedKeys, actions.favoriteKeys) {
        sortWorkTagsForDisplay(tags, actions.mutedKeys, actions.favoriteKeys) { it.name }
    }
    val availableTagNames = remember(tags) { tags.map { it.name.trim() }.toSet() }
    val selectedTagNames = selection.filter { it in availableTagNames }
    LaunchedEffect(availableTagNames) { selection = selection.filter { it in availableTagNames } }
    val canExpand = tags.size > 1
    val showFlowGrid = expanded || selectionMode

    val toggleSelectionMode: () -> Unit = {
        val next = !selectionMode
        selectionMode = next
        if (!next) selection = emptyList()
    }
    val selectionToggle: @Composable () -> Unit = {
        Surface(
            onClick = toggleSelectionMode,
            shape = CircleShape,
            color = if (selectionMode) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
            contentColor = if (selectionMode) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
            modifier = Modifier.heightIn(min = 24.dp)
        ) {
            Text(
                text = if (selectionMode) "完成" else "多选",
                style = typography.labelSmall,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp)
            )
        }
    }
    val expandToggle: @Composable () -> Unit = {
        DetailExpandToggleChip(
            expanded = expanded,
            onToggle = { expanded = !expanded },
            contentLabel = sectionTitle
        )
    }
    val tagChips: @Composable () -> Unit = {
        displayTags.forEach { tag ->
            key(tag.name) {
                val isSelected = selectionMode && tag.name.trim() in selectedTagNames
                DetailExpressiveTagChip(
                    minHeight = if (selectionMode) 40.dp else 0.dp,
                    tag = tag.displayName,
                    copyText = tag.name,
                    translatedName = tag.translatedName,
                    selectable = selectionMode,
                    selected = isSelected,
                    highlight = tagHighlightKind(normalizeTagKey(tag.name), actions.mutedKeys, actions.favoriteKeys),
                    onClick = {
                        if (selectionMode) {
                            selection = toggleComboSearchTag(selectedTagNames, tag.name)
                        } else {
                            onTagClick(tag.name)
                        }
                    },
                    onSearchTag = onMenuSearchTag,
                    onToggleSelection = {
                        selectionMode = true
                        selection = toggleComboSearchTag(selectedTagNames, tag.name)
                    }
                )
            }
        }
    }

    val actionChips: @Composable () -> Unit = {
        selectionToggle()
        if (!selectionMode && canExpand) expandToggle()
    }
    val scrollingTags: @Composable (Modifier) -> Unit = { rowModifier ->
        Row(
            modifier = rowModifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) { tagChips() }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = motionScheme.defaultSpatialSpec()),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (showTitle) {
            DetailSectionHeader(
                title = sectionTitle,
                badgeText = "${tags.size}",
                accentColor = colorScheme.primary,
                trailingAction = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        actionChips()
                    }
                }
            )
        }

        if (showFlowGrid) {
            FlowRow(
                modifier = if (maxExpandedHeight != null) {
                    Modifier.heightIn(max = maxExpandedHeight).verticalScroll(rememberScrollState())
                } else Modifier,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                if (!showTitle) {
                    actionChips()
                }
                tagChips()
            }
        } else if (!showTitle && maxExpandedHeight == null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                scrollingTags(Modifier.weight(1f))
                actionChips()
            }
        } else {
            scrollingTags(Modifier.fillMaxWidth())
        }

        AnimatedVisibility(
            visible = selectionMode,
            enter = fadeIn(motionScheme.fastEffectsSpec()) + expandVertically(motionScheme.fastSpatialSpec()),
            exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec())
        ) {
            val onSearchSelected: () -> Unit = {
                val query = buildComboSearchTagQuery(selectedTagNames)
                if (query.isNotEmpty()) {
                    selectionMode = false
                    selection = emptyList()
                    onTagClick(query)
                }
            }
            PtiloTagSelectionActions(selectedTagNames, { selection = emptyList() }, onSearchSelected, actions)
        }
    }
}
