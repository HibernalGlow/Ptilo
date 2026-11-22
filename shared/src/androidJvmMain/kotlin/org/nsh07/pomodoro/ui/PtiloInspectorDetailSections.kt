package org.nsh07.pomodoro.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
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
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.contracts.WorkTagDto
import org.ptilo.core.domain.PtiloSettings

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

/** 默认单行横向滚动避免挤占详情空间；点击「展开」后用 FlowRow 平铺全部标签。 */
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
    if (tags.isEmpty()) return

    var expanded by remember(tags) { mutableStateOf(initialExpanded) }
    val canExpand = tags.size > 1
    val expandToggle: @Composable () -> Unit = {
        DetailExpandToggleChip(
            expanded = expanded,
            onToggle = { expanded = !expanded },
            contentLabel = "作品标签"
        )
    }
    val tagChips: @Composable () -> Unit = {
        tags.forEach { tag ->
            key(tag.name) {
                DetailExpressiveTagChip(tag = tag.displayName, onClick = { onTagClick(tag.name) })
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = motionScheme.defaultSpatialSpec()),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (showTitle) {
            DetailSectionHeader(
                title = "作品标签",
                badgeText = "${tags.size}",
                accentColor = colorScheme.primary,
                trailingAction = if (canExpand) expandToggle else null
            )
        } else if (expanded && canExpand) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) { expandToggle() }
        }

        if (expanded) {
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
                if (!showTitle && canExpand) expandToggle()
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
