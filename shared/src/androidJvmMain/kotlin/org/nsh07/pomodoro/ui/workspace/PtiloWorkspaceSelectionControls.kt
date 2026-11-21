package org.nsh07.pomodoro.ui.workspace

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.shapes
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import org.ptilo.core.contracts.IllustSummaryDto
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.download
import java.time.LocalDate

internal enum class WorkspaceDatePreset(val label: String, val days: Long?) {
    ALL("全部时间", null),
    LAST_7_DAYS("近 7 天", 7),
    LAST_30_DAYS("近 30 天", 30),
    LAST_90_DAYS("近 90 天", 90),
    THIS_YEAR("今年", -1),
    CUSTOM("自定义时间段", -2)
}

internal fun resolveDateRange(
    preset: WorkspaceDatePreset,
    customStart: String,
    customEnd: String,
    today: LocalDate = LocalDate.now()
): Pair<String?, String?> = when (preset) {
    WorkspaceDatePreset.ALL -> null to null
    WorkspaceDatePreset.LAST_7_DAYS -> today.minusDays(6).toString() to today.toString()
    WorkspaceDatePreset.LAST_30_DAYS -> today.minusDays(29).toString() to today.toString()
    WorkspaceDatePreset.LAST_90_DAYS -> today.minusDays(89).toString() to today.toString()
    WorkspaceDatePreset.THIS_YEAR -> today.withDayOfYear(1).toString() to today.toString()
    WorkspaceDatePreset.CUSTOM -> {
        val s = customStart.trim().takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
        val e = customEnd.trim().takeIf { it.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) }
        s to e
    }
}

internal fun filterIllustsByDateAndCount(
    items: List<IllustSummaryDto>,
    startIso: String?,
    endIso: String?,
    limitCount: Int?
): List<IllustSummaryDto> {
    val dateFiltered = if (startIso == null && endIso == null) {
        items
    } else {
        items.filter { illust ->
            val datePart = illust.createDate.take(10)
            if (!datePart.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
                false
            } else {
                val afterStart = startIso == null || datePart >= startIso
                val beforeEnd = endIso == null || datePart <= endIso
                afterStart && beforeEnd
            }
        }
    }
    return if (limitCount != null && limitCount > 0) dateFiltered.take(limitCount) else dateFiltered
}

/**
 * 移植 Pixiv-Shaft 多选能力：支持按时间段与指定数量快速批量勾选。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PtiloWorkspaceRangeSelectPanel(
    allItems: List<IllustSummaryDto>,
    selectedIds: Set<Long>,
    onApplySelection: (Set<Long>) -> Unit,
    onClosePanel: () -> Unit,
    modifier: Modifier = Modifier
) {
    var preset by remember { mutableStateOf(WorkspaceDatePreset.ALL) }
    var customStart by remember { mutableStateOf("") }
    var customEnd by remember { mutableStateOf("") }
    var countText by remember { mutableStateOf("20") }
    var useAllCount by remember { mutableStateOf(false) }

    val (startIso, endIso) = resolveDateRange(preset, customStart, customEnd)
    val parsedLimit = if (useAllCount) null else countText.toIntOrNull()?.coerceAtLeast(1)
    val matched = remember(allItems, startIso, endIso, parsedLimit) {
        filterIllustsByDateAndCount(allItems, startIso, endIso, parsedLimit)
    }

    Surface(
        shape = shapes.large,
        color = colorScheme.surfaceContainerLow,
        tonalElevation = 4.dp,
        border = BorderStroke(1.dp, colorScheme.outlineVariant),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "按时间段与数量多选（已选 ${selectedIds.size} / 共 ${allItems.size}）",
                    style = typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colorScheme.primary
                )
                TextButton(onClick = onClosePanel, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)) {
                    Text("收起")
                }
            }

            // 时间段预设
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WorkspaceDatePreset.entries.forEach { option ->
                    FilterChip(
                        selected = preset == option,
                        onClick = { preset = option },
                        label = { Text(option.label, style = typography.labelSmall) }
                    )
                }
            }

            if (preset == WorkspaceDatePreset.CUSTOM) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customStart,
                        onValueChange = { customStart = it },
                        label = { Text("开始日期 (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = customEnd,
                        onValueChange = { customEnd = it },
                        label = { Text("结束日期 (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 数量快捷指定
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(10, 20, 50).forEach { n ->
                    FilterChip(
                        selected = !useAllCount && countText == n.toString(),
                        onClick = { useAllCount = false; countText = n.toString() },
                        label = { Text("前 $n 张", style = typography.labelSmall) }
                    )
                }
                FilterChip(
                    selected = useAllCount,
                    onClick = { useAllCount = true },
                    label = { Text("全部匹配", style = typography.labelSmall) }
                )
                OutlinedTextField(
                    value = if (useAllCount) "" else countText,
                    onValueChange = {
                        useAllCount = false
                        countText = it.filter { ch -> ch.isDigit() }.take(4)
                    },
                    placeholder = { Text("数量") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.width(84.dp)
                )
            }

            // 操作区：应用、反选、清空
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "当前条件匹配：${matched.size} 个作品",
                    style = typography.labelMedium,
                    color = colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(onClick = {
                        val allSet = allItems.map { it.id }.toSet()
                        onApplySelection(allSet - selectedIds)
                    }) { Text("反选") }
                    TextButton(onClick = { onApplySelection(emptySet()) }) { Text("清空") }
                    Button(
                        onClick = { onApplySelection(matched.map { it.id }.toSet()) },
                        enabled = matched.isNotEmpty(),
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("选中这 ${matched.size} 张", style = typography.labelMedium)
                    }
                }
            }
        }
    }
}

internal data class BatchDownloadConfirmState(
    val artistName: String,
    val illustIds: List<Long>,
    val scopeDescription: String
)

@Composable
internal fun PtiloBatchDownloadConfirmDialog(
    state: BatchDownloadConfirmState,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                painter = painterResource(Res.drawable.download),
                contentDescription = null,
                tint = colorScheme.primary,
                modifier = Modifier.size(26.dp)
            )
        },
        title = { Text("确认批量下载 ${state.illustIds.size} 个作品") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("画师：${state.artistName}", style = typography.bodyMedium)
                Text("范围：${state.scopeDescription}", style = typography.bodyMedium)
                Text(
                    text = "即将把 ${state.illustIds.size} 个作品加入下载队列并开始下载（多图作品按设置自动处理）。",
                    style = typography.bodySmall,
                    color = colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                shape = CircleShape
            ) {
                Icon(painterResource(Res.drawable.download), contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("确认下载 (${state.illustIds.size})")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}
