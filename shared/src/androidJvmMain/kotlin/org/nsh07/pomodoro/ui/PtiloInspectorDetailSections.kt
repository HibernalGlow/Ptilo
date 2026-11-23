package org.nsh07.pomodoro.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.search

internal fun toggleComboSearchTag(selected: List<String>, tagName: String): List<String> {
    val trimmed = tagName.trim()
    if (trimmed.isEmpty()) return selected
    return if (trimmed in selected) selected.filterNot { it == trimmed } else selected + trimmed
}

internal fun buildComboSearchTagQuery(selected: List<String>): String =
    selected.map { it.trim() }.filter { it.isNotEmpty() }.distinct().joinToString(" ")

@Composable
internal fun HideSingleArtworkTabSetting(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text("只有一个作品标签页时自动隐藏", style = typography.bodyMedium)
            Text("打开多个作品时，可在详情标题栏切换标签页", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun DetailComboSearchToggleChip(
    active: Boolean,
    onToggle: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (active) colorScheme.primaryContainer else colorScheme.surfaceContainerHigh,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "detail_combo_toggle_bg"
    )
    val fgColor by animateColorAsState(
        targetValue = if (active) colorScheme.onPrimaryContainer else colorScheme.onSurfaceVariant,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "detail_combo_toggle_fg"
    )
    Surface(
        onClick = onToggle,
        shape = CircleShape,
        color = bgColor,
        contentColor = fgColor,
        modifier = Modifier.heightIn(min = 24.dp).semantics {
            contentDescription = if (active) "退出标签组合搜索" else "开启标签组合搜索"
        }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 2.dp)
        ) {
            Icon(
                painter = painterResource(Res.drawable.search),
                contentDescription = null,
                modifier = Modifier.size(12.dp)
            )
            Text(
                text = if (active) "完成" else "组合",
                style = typography.labelSmall
            )
        }
    }
}

/** 默认单行横向滚动避免挤占详情空间；点击「展开」后用 FlowRow 平铺全部标签，支持「组合」多选搜索。 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun InspectorTagsModule(
    illust: IllustSummaryDto,
    detailTags: List<WorkTagDto>,
    onTagClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    initialExpanded: Boolean = false
) {
    val tags = remember(detailTags, illust.tagDetails, illust.tags) {
        detailTags.ifEmpty { illust.tagDetails }.ifEmpty { illust.tags.map { WorkTagDto(it) } }.distinctBy { it.name }
    }
    InspectorTagCollectionModule(
        tags = tags,
        onTagClick = onTagClick,
        resetKey = illust.id,
        modifier = modifier,
        showTitle = showTitle,
        initialExpanded = initialExpanded,
        sectionTitle = "作品标签"
    )
}

/** 可复用的详情页标签模块：支持单点即搜、展开平铺，以及开启「组合」模式多选多个标签合并搜索。 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun InspectorTagCollectionModule(
    tags: List<WorkTagDto>,
    onTagClick: (String) -> Unit,
    resetKey: Any? = null,
    modifier: Modifier = Modifier,
    showTitle: Boolean = true,
    initialExpanded: Boolean = false,
    initialComboMode: Boolean = false,
    initialSelectedTags: List<String> = emptyList(),
    sectionTitle: String = "作品标签"
) {
    if (tags.isEmpty()) return

    var expanded by remember(tags) { mutableStateOf(initialExpanded) }
    var comboMode by remember(resetKey) { mutableStateOf(initialComboMode) }
    var selectedTagNames by remember(resetKey) { mutableStateOf(initialSelectedTags) }
    val canExpand = tags.size > 1
    val canComboSearch = tags.size > 1
    val showFlowGrid = expanded || comboMode

    val toggleComboMode: () -> Unit = {
        val next = !comboMode
        comboMode = next
        if (!next) selectedTagNames = emptyList()
    }
    val comboToggle: @Composable () -> Unit = {
        DetailComboSearchToggleChip(active = comboMode, onToggle = toggleComboMode)
    }
    val expandToggle: @Composable () -> Unit = {
        DetailExpandToggleChip(
            expanded = expanded,
            onToggle = { expanded = !expanded },
            contentLabel = sectionTitle
        )
    }
    val tagChips: @Composable () -> Unit = {
        tags.forEach { tag ->
            key(tag.name) {
                val isSelected = comboMode && tag.name in selectedTagNames
                DetailExpressiveTagChip(
                    tag = tag.displayName,
                    copyText = tag.name,
                    translatedName = tag.translatedName,
                    selectable = comboMode,
                    selected = isSelected,
                    onClick = {
                        if (comboMode) {
                            selectedTagNames = toggleComboSearchTag(selectedTagNames, tag.name)
                        } else {
                            onTagClick(tag.name)
                        }
                    },
                    onSearchTag = onTagClick,
                    onToggleCombo = if (canComboSearch) {
                        { selectedTagNames = toggleComboSearchTag(selectedTagNames, tag.name) }
                    } else null
                )
            }
        }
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
                trailingAction = if (canExpand || canComboSearch) {
                    {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            if (canComboSearch) comboToggle()
                            if (!comboMode && canExpand) expandToggle()
                        }
                    }
                } else null
            )
        } else if (showFlowGrid && (canExpand || canComboSearch)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (canComboSearch) comboToggle()
                if (!comboMode && canExpand) expandToggle()
            }
        }

        if (showFlowGrid) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) { tagChips() }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tagChips()
                if (!showTitle) {
                    if (canComboSearch) comboToggle()
                    if (canExpand) expandToggle()
                }
            }
        }

        AnimatedVisibility(
            visible = comboMode,
            enter = fadeIn(motionScheme.fastEffectsSpec()) + expandVertically(motionScheme.fastSpatialSpec()),
            exit = fadeOut(motionScheme.fastEffectsSpec()) + shrinkVertically(motionScheme.fastSpatialSpec())
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (selectedTagNames.isEmpty()) "点选多个标签进行组合搜索"
                    else "已选 ${selectedTagNames.size} 个标签",
                    style = typography.labelSmall,
                    color = if (selectedTagNames.isEmpty()) colorScheme.onSurfaceVariant else colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (selectedTagNames.isNotEmpty()) {
                    Surface(
                        onClick = { selectedTagNames = emptyList() },
                        shape = CircleShape,
                        color = colorScheme.surfaceContainerHigh,
                        contentColor = colorScheme.onSurfaceVariant,
                        modifier = Modifier.heightIn(min = 30.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text("清空", style = typography.labelSmall)
                        }
                    }
                }
                Button(
                    onClick = {
                        val query = buildComboSearchTagQuery(selectedTagNames)
                        if (query.isNotEmpty()) {
                            comboMode = false
                            selectedTagNames = emptyList()
                            onTagClick(query)
                        }
                    },
                    enabled = selectedTagNames.isNotEmpty(),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colorScheme.primary,
                        contentColor = colorScheme.onPrimary
                    ),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 5.dp),
                    modifier = Modifier.heightIn(min = 30.dp)
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.search),
                        contentDescription = null,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (selectedTagNames.isEmpty()) "搜索" else "搜索 (${selectedTagNames.size})",
                        style = typography.labelSmall,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
internal fun InspectorRelatedModule(
    relatedItems: List<IllustSummaryDto>,
    settings: PtiloSettings,
    onSelectRelated: (IllustSummaryDto) -> Unit
) {
    InspectorRelatedGallery(relatedItems, onSelectRelated) { illust ->
        PtiloAsyncImage(
            url = illust.previewUrl,
            settings = settings,
            contentDescription = illust.title.ifBlank { "作品 #${illust.id}" },
            contentScale = ContentScale.Fit,
            backgroundColor = Color.Transparent,
            modifier = Modifier.fillMaxSize()
        )
    }
}

/** Complete thumbnail rows share the detail page's vertical scroll. */
@Composable
internal fun InspectorRelatedGallery(
    items: List<IllustSummaryDto>,
    onSelect: (IllustSummaryDto) -> Unit,
    image: @Composable (IllustSummaryDto) -> Unit
) {
    if (items.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val columns = relatedPreviewColumns(maxWidth.value)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DetailSectionHeader(title = "相关作品推荐", badgeText = "${items.size}", accentColor = colorScheme.secondary)
            Column(verticalArrangement = Arrangement.spacedBy(RELATED_PREVIEW_GAP_DP.dp)) {
                items.chunked(columns).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RELATED_PREVIEW_GAP_DP.dp)) {
                        row.forEach { illust ->
                            key(illust.id) {
                                Surface(
                                    onClick = { onSelect(illust) },
                                    shape = shapes.medium,
                                    color = colorScheme.surfaceContainerHighest,
                                    modifier = Modifier.weight(1f).height(76.dp)
                                ) {
                                    // Inset the fitted artwork so the card's rounded corners do not clip it.
                                    Box(Modifier.fillMaxSize().padding(5.dp), contentAlignment = Alignment.Center) { image(illust) }
                                }
                            }
                        }
                        repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}
