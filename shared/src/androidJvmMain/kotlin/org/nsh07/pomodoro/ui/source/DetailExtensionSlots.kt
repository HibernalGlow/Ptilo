package org.nsh07.pomodoro.ui.source

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.domain.source.ArtworkPool
import org.ptilo.core.domain.source.ArtworkTranslationNote

/**
 * 标准详情能力扩展槽（方案 B · B2）：
 * 详情面板不再用 `if (isPixiv)` 或查询内存旁路表，而是依据 [PtiloArtworkItem.capabilities]
 * 与结构化元数据按需生成扩展槽列表，新增任意图源只需声明能力即可自动渲染对应区块。
 */
internal sealed interface DetailExtensionSlot {
    val id: String

    // --- Pixiv 专属扩展槽 ---
    data class PixivSeriesSlot(
        val seriesId: Long,
        val seriesTitle: String
    ) : DetailExtensionSlot {
        override val id: String = "pixiv:series:$seriesId"
    }

    data class PixivUgoiraSlot(
        val illustId: Long
    ) : DetailExtensionSlot {
        override val id: String = "pixiv:ugoira:$illustId"
    }

    data class PixivDanmakuCommentsSlot(
        val enabled: Boolean
    ) : DetailExtensionSlot {
        override val id: String = "pixiv:danmaku"
    }

    // --- Booru / 多图源专属扩展槽 ---
    data class BooruMetadataSlot(
        val sourceDisplayName: String,
        val nativeId: String,
        val rating: ContentRating,
        val score: Int,
        val width: Int,
        val height: Int,
        val sourceUrl: String?
    ) : DetailExtensionSlot {
        override val id: String = "booru:meta:$nativeId"
    }

    data class BooruRelationsSlot(
        val parentId: String?,
        val hasChildren: Boolean
    ) : DetailExtensionSlot {
        override val id: String = "booru:relations:${parentId.orEmpty()}:$hasChildren"
    }

    data class BooruPoolsSlot(
        val pools: List<ArtworkPool>
    ) : DetailExtensionSlot {
        override val id: String = "booru:pools:${pools.size}"
    }

    data class BooruTranslationNotesSlot(
        val notes: List<ArtworkTranslationNote>
    ) : DetailExtensionSlot {
        override val id: String = "booru:notes:${notes.size}"
    }

    data class PixivOriginJumpSlot(
        val pixivIllustId: Long
    ) : DetailExtensionSlot {
        override val id: String = "booru:pixiv_origin:$pixivIllustId"
    }
}

/** 根据作品模型与能力契约解析当前应挂载的详情扩展槽列表。 */
internal fun resolveDetailExtensionSlots(
    item: PtiloArtworkItem,
    resolvedSeries: Pair<Long, String>? = null,
    notes: List<ArtworkTranslationNote> = emptyList(),
    pools: List<ArtworkPool> = emptyList(),
    danmakuEnabled: Boolean = false
): List<DetailExtensionSlot> = buildList {
    val caps = item.capabilities
    val pixivMeta = item.pixivMeta
    val booruMeta = item.booruMeta

    if (pixivMeta != null) {
        val series = resolvedSeries ?: pixivMeta.seriesId?.let { sid ->
            sid to (pixivMeta.seriesTitle ?: "插画系列 #$sid")
        }
        if (series != null) {
            add(DetailExtensionSlot.PixivSeriesSlot(series.first, series.second))
        }
        if (caps.media.supportsUgoira && pixivMeta.isUgoira) {
            add(DetailExtensionSlot.PixivUgoiraSlot(pixivMeta.illustId))
        }
        if (caps.detail.supportsComments && danmakuEnabled) {
            add(DetailExtensionSlot.PixivDanmakuCommentsSlot(enabled = true))
        }
    }

    if (booruMeta != null) {
        add(
            DetailExtensionSlot.BooruMetadataSlot(
                sourceDisplayName = booruMeta.sourceDisplayName,
                nativeId = item.key.nativeId,
                rating = booruMeta.rating,
                score = booruMeta.score,
                width = item.width,
                height = item.height,
                sourceUrl = booruMeta.sourceUrl
            )
        )
        if (!booruMeta.parentId.isNullOrBlank() || booruMeta.hasChildren) {
            add(
                DetailExtensionSlot.BooruRelationsSlot(
                    parentId = booruMeta.parentId,
                    hasChildren = booruMeta.hasChildren
                )
            )
        }
        if (caps.detail.supportsPools && pools.isNotEmpty()) {
            add(DetailExtensionSlot.BooruPoolsSlot(pools = pools))
        }
        if (caps.detail.supportsTranslationNotes && notes.isNotEmpty()) {
            add(DetailExtensionSlot.BooruTranslationNotesSlot(notes = notes))
        }
        if (caps.detail.supportsSourceBacklink && booruMeta.pixivOriginIllustId != null) {
            add(DetailExtensionSlot.PixivOriginJumpSlot(pixivIllustId = booruMeta.pixivOriginIllustId))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailExtensionSlotsSection(
    slots: List<DetailExtensionSlot>,
    onOpenSeries: (Long, String) -> Unit,
    onOpenPixivOrigin: (Long) -> Unit,
    onOpenSourceUrl: (String) -> Unit,
    onSearchPoolTag: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    // 仅渲染面向非 Pixiv 扩展或显式直达卡片；Pixiv 系列的常规入口已在 Hero 卡片展示，避免重复
    val visibleSlots = slots.filter { slot ->
        slot is DetailExtensionSlot.BooruMetadataSlot ||
            slot is DetailExtensionSlot.BooruRelationsSlot ||
            slot is DetailExtensionSlot.BooruPoolsSlot ||
            slot is DetailExtensionSlot.BooruTranslationNotesSlot ||
            slot is DetailExtensionSlot.PixivOriginJumpSlot
    }
    if (visibleSlots.isEmpty()) return

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shapes.large,
        color = colorScheme.surfaceContainerHigh.copy(alpha = 0.78f),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            visibleSlots.forEach { slot ->
                when (slot) {
                    is DetailExtensionSlot.BooruMetadataSlot -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ExtensionInfoPill("${slot.sourceDisplayName} #${slot.nativeId}")
                            ExtensionInfoPill("分级 ${slot.rating.displayName}")
                            if (slot.width > 0 && slot.height > 0) {
                                ExtensionInfoPill("${slot.width}×${slot.height}")
                            }
                            if (slot.score != 0) {
                                ExtensionInfoPill("评分 ${slot.score}")
                            }
                        }
                        slot.sourceUrl?.takeIf { it.isNotBlank() && !it.contains("pixiv.net", ignoreCase = true) }?.let { url ->
                            AssistChip(
                                onClick = { onOpenSourceUrl(url) },
                                label = {
                                    Text(
                                        text = "原始出处：$url",
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                shape = CircleShape
                            )
                        }
                    }

                    is DetailExtensionSlot.PixivOriginJumpSlot -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Pixiv 原作 #${slot.pixivIllustId}",
                                style = typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            FilledTonalButton(
                                onClick = { onOpenPixivOrigin(slot.pixivIllustId) },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Text("在 Ptilo 打开原作", style = typography.labelMedium)
                            }
                        }
                    }

                    is DetailExtensionSlot.BooruRelationsSlot -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            slot.parentId?.takeIf { it.isNotBlank() }?.let { pid ->
                                ExtensionInfoPill("父作品 #$pid")
                            }
                            if (slot.hasChildren) {
                                ExtensionInfoPill("含差分/子作品")
                            }
                        }
                    }

                    is DetailExtensionSlot.BooruPoolsSlot -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "关联图集 Pool（${slot.pools.size}）",
                                style = typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurfaceVariant
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                slot.pools.take(6).forEach { pool ->
                                    AssistChip(
                                        onClick = { onSearchPoolTag("pool:${pool.id}") },
                                        label = {
                                            Text(
                                                text = pool.name.ifBlank { "Pool #${pool.id}" },
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        shape = CircleShape
                                    )
                                }
                            }
                        }
                    }

                    is DetailExtensionSlot.BooruTranslationNotesSlot -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "翻译便签 Notes（${slot.notes.size}）",
                                style = typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colorScheme.onSurfaceVariant
                            )
                            slot.notes.take(8).forEachIndexed { index, note ->
                                val body = note.body.trim()
                                if (body.isNotEmpty()) {
                                    Text(
                                        text = "${index + 1}. $body",
                                        style = typography.bodySmall,
                                        color = colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    is DetailExtensionSlot.PixivSeriesSlot -> {
                        AssistChip(
                            onClick = { onOpenSeries(slot.seriesId, slot.seriesTitle) },
                            label = { Text(slot.seriesTitle, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            shape = CircleShape
                        )
                    }

                    is DetailExtensionSlot.PixivUgoiraSlot,
                    is DetailExtensionSlot.PixivDanmakuCommentsSlot -> Unit
                }
            }
        }
    }
}

@Composable
private fun ExtensionInfoPill(text: String) {
    Surface(
        shape = CircleShape,
        color = colorScheme.secondaryContainer.copy(alpha = 0.72f),
        contentColor = colorScheme.onSecondaryContainer
    ) {
        Text(
            text = text,
            style = typography.labelSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
