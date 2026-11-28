package org.nsh07.pomodoro.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.ptilo.core.domain.FullscreenImageViewerMode
import org.ptilo.core.domain.ImageReaderMode
import org.ptilo.core.domain.PtiloSettings

/**
 * 阅读器与操作顶部常驻双栏实时预览舞台：
 * 左卡展示多图/漫画 V3 翻页方向与排版示意，右卡实时渲染小说正文字号、行距与卡片标签效果。
 */
@Composable
internal fun ReaderLivePreviewStage(
    settings: PtiloSettings,
    modifier: Modifier = Modifier
) {
    val isRtl = settings.ptiloExtensions.readerReadingDirection == 2
    val viewerBadge = when (settings.ptiloExtensions.defaultImageViewerMode) {
        FullscreenImageViewerMode.NATIVE -> "原生"
        FullscreenImageViewerMode.COMIC_V3 -> "漫画 V3"
        FullscreenImageViewerMode.AUTO_COMIC_FOR_MULTI_PAGE -> "多图自动 V3"
    }
    val readerModeBadge = when (settings.ptiloExtensions.imageReaderMode) {
        ImageReaderMode.PAGED -> "分页"
        ImageReaderMode.ADAPTIVE -> "自适应"
        ImageReaderMode.ENGINE -> "引擎"
    }
    val previewFontSp = (settings.novelFontSize.coerceIn(12, 32) * 0.62f).coerceIn(9.5f, 17f)
    val previewLineHeightSp = previewFontSp * settings.novelLineSpacing.coerceIn(1.2f, 2.4f)

    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier.fillMaxWidth().height(126.dp)
    ) {
        // 左卡：多图与漫画阅读预览
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.primaryContainer.copy(alpha = 0.72f),
            border = BorderStroke(1.dp, colorScheme.primary.copy(alpha = 0.25f)),
            modifier = Modifier.weight(1f).fillMaxHeight()
        ) {
            Column(
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxSize().padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = viewerBadge,
                        style = typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.onPrimaryContainer
                    )
                    Surface(shape = CircleShape, color = colorScheme.primary) {
                        Text(
                            text = if (isRtl) "← RTL" else "LTR →",
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                // 微缩翻页布局示意
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    modifier = Modifier.fillMaxWidth().height(46.dp)
                ) {
                    if (settings.ptiloExtensions.imageReaderMode == ImageReaderMode.ADAPTIVE) {
                        repeat(3) { idx ->
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(colorScheme.surface.copy(alpha = if (idx == 1) 0.85f else 0.55f))
                            ) {
                                Text(
                                    "${if (isRtl) 3 - idx else idx + 1}",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colorScheme.primary
                                )
                            }
                        }
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(0.26f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colorScheme.surface.copy(alpha = 0.35f))
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(10.dp))
                                .background(colorScheme.surface.copy(alpha = 0.88f))
                        ) {
                            Text(
                                text = if (isRtl) "2  ←  1" else "1  →  2",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = colorScheme.primary
                            )
                        }
                        Box(
                            modifier = Modifier
                                .weight(0.26f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(8.dp))
                                .background(colorScheme.surface.copy(alpha = 0.35f))
                        )
                    }
                }

                Text(
                    text = "$readerModeBadge · ${if (isRtl) "右开日漫" else "左开常规"}",
                    style = typography.labelSmall,
                    color = colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                    maxLines = 1
                )
            }
        }

        // 右卡：小说实时排版样张
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, colorScheme.outlineVariant.copy(alpha = 0.35f)),
            modifier = Modifier.weight(1f).fillMaxHeight()
        ) {
            Column(
                verticalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxSize().padding(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "小说排版",
                        style = typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = colorScheme.primary
                    )
                    Text(
                        text = "${settings.novelFontSize}sp · ${"%.1f".format(settings.novelLineSpacing)}×",
                        style = typography.labelSmall,
                        color = colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = "晚风吹过旧书页，微光落满窗台与未读章节。",
                    fontSize = previewFontSp.sp,
                    lineHeight = previewLineHeightSp.sp,
                    color = colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (settings.showNovelCardTags) {
                        Surface(shape = CircleShape, color = colorScheme.secondaryContainer) {
                            Text(
                                text = "#奇幻",
                                fontSize = 8.sp,
                                lineHeight = 10.sp,
                                color = colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Surface(shape = CircleShape, color = colorScheme.tertiaryContainer) {
                        Text(
                            text = if (settings.novelListDirectToReader) "直达正文" else "先看简介",
                            fontSize = 8.sp,
                            lineHeight = 10.sp,
                            color = colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }
}
