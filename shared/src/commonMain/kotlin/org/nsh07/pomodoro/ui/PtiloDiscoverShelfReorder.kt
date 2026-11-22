package org.nsh07.pomodoro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.*

/**
 * Returns an expressive icon for each discover shelf module in reorder view.
 */
internal fun iconForDiscoverModule(module: DiscoverShelfModule): DrawableResource = when (module) {
    DiscoverShelfModule.HERO_ENTRY -> Res.drawable.palette
    DiscoverShelfModule.PIXIVISION -> Res.drawable.mobile_text
    DiscoverShelfModule.PRIME_TAGS -> Res.drawable.label
    DiscoverShelfModule.LATEST -> Res.drawable.clocks
    DiscoverShelfModule.RECENT_HOT -> Res.drawable.bolt
    DiscoverShelfModule.SITE_RECOMMEND -> Res.drawable.recommend
    DiscoverShelfModule.CATEGORIES -> Res.drawable.list_view
    DiscoverShelfModule.SHAFT_RANKS -> Res.drawable.monitoring
    DiscoverShelfModule.PLAZA -> Res.drawable.globe
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DiscoverModuleReorderBar(
    isModified: Boolean,
    onResetDefault: () -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = shapes.largeIncreased,
        color = colorScheme.primaryContainer.copy(alpha = 0.70f),
        contentColor = colorScheme.onPrimaryContainer,
        modifier = modifier.fillMaxWidth(),
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(Res.drawable.edit),
                    contentDescription = null,
                    tint = colorScheme.onPrimary,
                    modifier = Modifier.size(20.dp)
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "定制发现页小组件",
                    style = typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = colorScheme.onPrimaryContainer
                )
                Text(
                    text = "拖动卡片排序，点击顶部胶囊或拉动右下角调整尺寸，改动自动保存",
                    style = typography.bodySmall,
                    color = colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                )
            }
            if (isModified) {
                TextButton(
                    onClick = onResetDefault,
                    shape = CircleShape,
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp).semantics { role = Role.Button }
                ) {
                    Icon(
                        painter = painterResource(Res.drawable.restore_default),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("恢复默认", maxLines = 1, softWrap = false)
                }
            }
            Button(
                onClick = onDone,
                shape = CircleShape,
                modifier = Modifier.defaultMinSize(minHeight = 48.dp).semantics { role = Role.Button }
            ) {
                Text("完成", style = typography.labelLarge.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, softWrap = false)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DiscoverModuleReorderCard(
    module: DiscoverShelfModule,
    index: Int,
    totalCount: Int,
    onPinToTop: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isFirst = index == 0
    val isLast = index == totalCount - 1
    val moduleIcon = iconForDiscoverModule(module)

    Surface(
        shape = shapes.largeIncreased,
        color = if (isFirst) colorScheme.secondaryContainer.copy(alpha = 0.55f) else colorScheme.surfaceContainerLow,
        modifier = modifier.fillMaxWidth(),
        tonalElevation = if (isFirst) 2.dp else 1.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Index & icon badge
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(shapes.medium)
                    .background(if (isFirst) colorScheme.primary else colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(moduleIcon),
                    contentDescription = null,
                    tint = if (isFirst) colorScheme.onPrimary else colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "${index + 1}. ${module.title}",
                        style = typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isFirst) {
                        Surface(
                            shape = CircleShape,
                            color = colorScheme.primary.copy(alpha = 0.15f),
                            contentColor = colorScheme.primary
                        ) {
                            Text(
                                text = "置顶首位",
                                style = typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Text(
                    text = module.subtitle,
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                FilledTonalButton(
                    onClick = onPinToTop,
                    enabled = !isFirst,
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier
                        .defaultMinSize(minHeight = 44.dp)
                        .semantics { contentDescription = "置顶${module.title}" }
                ) {
                    Text("置顶", style = typography.labelMedium, maxLines = 1, softWrap = false)
                }

                FilledTonalIconButton(
                    onClick = onMoveUp,
                    enabled = !isFirst,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(44.dp)
                        .semantics { contentDescription = "上移${module.title}" }
                ) {
                    Text("↑", style = typography.titleMedium)
                }

                FilledTonalIconButton(
                    onClick = onMoveDown,
                    enabled = !isLast,
                    shape = CircleShape,
                    modifier = Modifier
                        .size(44.dp)
                        .semantics { contentDescription = "下移${module.title}" }
                ) {
                    Text("↓", style = typography.titleMedium)
                }
            }
        }
    }
}

@Composable
fun DiscoverReorderList(
    moduleOrder: List<DiscoverShelfModule>,
    bottomPadding: Dp,
    onUpdateModuleOrder: (List<DiscoverShelfModule>) -> Unit,
    modifier: Modifier = Modifier
) {
    val motion = motionScheme
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 4.dp, bottom = bottomPadding + 28.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        itemsIndexed(moduleOrder, key = { _, module -> module.name }) { index, module ->
            DiscoverModuleReorderCard(
                module = module,
                index = index,
                totalCount = moduleOrder.size,
                onPinToTop = { onUpdateModuleOrder(pinDiscoverModuleToTop(moduleOrder, index)) },
                onMoveUp = { onUpdateModuleOrder(moveDiscoverModule(moduleOrder, index, index - 1)) },
                onMoveDown = { onUpdateModuleOrder(moveDiscoverModule(moduleOrder, index, index + 1)) },
                modifier = Modifier.animateItem(placementSpec = motion.defaultSpatialSpec())
            )
        }
    }
}
