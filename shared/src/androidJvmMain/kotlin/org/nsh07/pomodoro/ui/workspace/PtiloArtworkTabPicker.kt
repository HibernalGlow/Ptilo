package org.nsh07.pomodoro.ui.workspace

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.motionScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.nsh07.pomodoro.ui.PtiloAsyncImage
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_down
import tomato.shared.generated.resources.check
import tomato.shared.generated.resources.clear

/**
 * 详情标题栏里的作品标签页切换器（Material 3 Expressive）：
 * - 触发器是药丸形 Surface，直接显示当前作品的缩略图与标题，按住/悬停时容器色随弹簧过渡变化；
 * - 菜单里每个标签页都带一张缩略图，单靠标题无法辨认画作时也能识别；
 * - 箭头用 spatial 令牌旋转，关闭按钮用 expressive 形变图标按钮，保持与详情其他控件同一套动势。
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ArtworkTabPicker(
    tabs: List<IllustSummaryDto>,
    activeId: Long,
    settings: PtiloSettings = PtiloSettings(),
    onSelect: (IllustSummaryDto) -> Unit,
    onClose: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val active = tabs.firstOrNull { it.id == activeId } ?: return
    var expanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hovered by interactionSource.collectIsHoveredAsState()
    val containerColor by animateColorAsState(
        targetValue = if (pressed || hovered || expanded) colorScheme.secondaryContainer else colorScheme.surfaceContainerHigh,
        animationSpec = motionScheme.fastEffectsSpec(),
        label = "artwork_tab_trigger_container"
    )
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = motionScheme.fastSpatialSpec(),
        label = "artwork_tab_trigger_arrow"
    )

    Box(modifier) {
        Surface(
            onClick = { expanded = true },
            interactionSource = interactionSource,
            shape = CircleShape,
            color = containerColor,
            contentColor = colorScheme.onSurface,
            modifier = Modifier.heightIn(min = 48.dp).semantics {
                contentDescription = "作品标签页，${tabs.size} 个，当前：${active.tabTitle}"
            }
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(start = 6.dp, end = 12.dp)
            ) {
                ArtworkTabThumbnail(tab = active, settings = settings, size = 30.dp)
                Text(
                    text = active.tabTitle,
                    style = typography.titleSmallEmphasized,
                    color = colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Surface(
                    shape = CircleShape,
                    color = colorScheme.primary,
                    contentColor = colorScheme.onPrimary
                ) {
                    Text(
                        text = "${tabs.size}",
                        style = typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Icon(
                    painter = painterResource(Res.drawable.arrow_down),
                    contentDescription = null,
                    modifier = Modifier.size(14.dp).graphicsLayer { rotationZ = arrowRotation }
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.widthIn(max = 380.dp),
            shape = shapes.largeIncreased
        ) {
            tabs.forEach { tab ->
                key(tab.id) {
                    val isActive = tab.id == activeId
                    DropdownMenuItem(
                        modifier = Modifier.semantics { selected = isActive },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = tab.tabTitle,
                                        style = typography.labelLarge,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (isActive) {
                                        Icon(
                                            painter = painterResource(Res.drawable.check),
                                            contentDescription = "当前标签页",
                                            modifier = Modifier.size(14.dp),
                                            tint = colorScheme.primary
                                        )
                                    }
                                }
                                Text(
                                    text = tab.authorName.ifBlank { "画师未知" },
                                    style = typography.labelSmall,
                                    color = colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        leadingIcon = {
                            ArtworkTabThumbnail(tab = tab, settings = settings, size = 40.dp, active = isActive)
                        },
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    expanded = false
                                    onClose(tab.id)
                                },
                                shapes = IconButtonDefaults.shapes(),
                                modifier = Modifier.size(40.dp)
                            ) {
                                Icon(
                                    painter = painterResource(Res.drawable.clear),
                                    contentDescription = "关闭标签页：${tab.tabTitle}",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        },
                        colors = MenuDefaults.itemColors(
                            textColor = if (isActive) colorScheme.primary else colorScheme.onSurface,
                            leadingIconColor = colorScheme.onSurfaceVariant,
                            trailingIconColor = colorScheme.onSurfaceVariant
                        ),
                        onClick = {
                            expanded = false
                            onSelect(tab)
                        }
                    )
                }
            }
        }
    }
}

/** 标签页缩略图：用作品预览图，网络不可用时仍保留一个语义色块，不会变成空白方块。 */
@Composable
private fun ArtworkTabThumbnail(
    tab: IllustSummaryDto,
    settings: PtiloSettings,
    size: Dp,
    active: Boolean = false
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(if (active) CircleShape else RoundedCornerShape(10.dp))
            .background(colorScheme.surfaceContainerHighest)
    ) {
        if (tab.previewUrl.isNotBlank()) {
            PtiloAsyncImage(
                url = tab.previewUrl,
                settings = settings,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private val IllustSummaryDto.tabTitle: String
    get() = title.ifBlank { "作品 #$id" }

@Preview(name = "Artwork tabs — light", widthDp = 360, heightDp = 88)
@Composable
private fun ArtworkTabPickerLightPreview() = ArtworkTabPickerPreview(dark = false)

@Preview(name = "Artwork tabs — dark", widthDp = 360, heightDp = 88)
@Composable
private fun ArtworkTabPickerDarkPreview() = ArtworkTabPickerPreview(dark = true)

@Composable
private fun ArtworkTabPickerPreview(dark: Boolean) {
    TomatoTheme(darkTheme = dark, dynamicColor = false) {
        Surface(color = colorScheme.surfaceContainerLow) {
            Box(Modifier.padding(14.dp)) {
                ArtworkTabPicker(
                    tabs = listOf(
                        IllustSummaryDto(
                            id = 1L,
                            title = "海边的灯塔与漫长的夏日黄昏",
                            authorId = 10L,
                            authorName = "望月けい",
                            width = 1200,
                            height = 800,
                            pageCount = 1,
                            totalBookmarks = 100,
                            totalViews = 1000,
                            isBookmarked = false,
                            isAi = false,
                            isR18 = false,
                            tags = emptyList(),
                            previewUrl = "https://example.invalid/preview/1.jpg"
                        ),
                        IllustSummaryDto(
                            id = 2L,
                            title = "作品 #2",
                            authorId = 11L,
                            authorName = "mystery artist",
                            width = 800,
                            height = 1200,
                            pageCount = 3,
                            totalBookmarks = 20,
                            totalViews = 200,
                            isBookmarked = true,
                            isAi = false,
                            isR18 = false,
                            tags = emptyList(),
                            previewUrl = "https://example.invalid/preview/2.jpg"
                        )
                    ),
                    activeId = 1L,
                    onSelect = {},
                    onClose = {}
                )
            }
        }
    }
}
