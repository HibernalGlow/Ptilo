package org.nsh07.pomodoro.ui.mirror

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.nsh07.pomodoro.ui.PtiloFeatureIsolator
import org.nsh07.pomodoro.ui.PtiloFollowedUser
import org.nsh07.pomodoro.ui.rememberPtiloSafeScope
import org.nsh07.pomodoro.ui.savePtiloTextFile
import org.nsh07.pomodoro.ui.theme.TomatoTheme
import org.ptilo.core.application.mirror.BookmarkMirrorMapper
import org.ptilo.core.application.mirror.BookmarkMirrorService
import org.ptilo.core.domain.mirror.BookmarkFilter
import org.ptilo.core.domain.mirror.MirrorRestrict
import kotlin.coroutines.coroutineContext

/**
 * 关注画师导出字段（1:1 对齐上游 Shaft `FollowingExportSheet.Field`）。
 */
enum class FollowingExportField(val label: String, val csvHeader: String) {
    ID("画师 UID", "uid"),
    NAME("画师昵称", "name"),
    ACCOUNT("画师账号 (@account)", "account")
}

enum class FollowingExportFormat(val label: String, val extension: String) {
    SHAFT_TEXT("Shaft 文本 (· 分隔)", "txt"),
    CSV("CSV 表格", "csv"),
    JSON("JSON 数据", "json")
}

data class FollowingExportRow(
    val userId: Long,
    val name: String,
    val account: String
)

/**
 * 纯函数格式化器（对齐 `upstream/pixiv-shaft` `FollowingExportSheet.formatRow` 语义，可跨平台单测）。
 */
object FollowingExportFormatter {

    private val prettyJson = Json { prettyPrint = true }

    fun formatRowText(row: FollowingExportRow, fields: List<FollowingExportField>): String =
        fields.joinToString(" · ") { field ->
            when (field) {
                FollowingExportField.ID -> row.userId.toString()
                FollowingExportField.NAME -> row.name.oneLine().ifEmpty { "—" }
                FollowingExportField.ACCOUNT -> row.account.oneLine().removePrefix("@")
                    .let { if (it.isEmpty()) "—" else "@$it" }
            }
        }

    fun formatAll(
        rows: List<FollowingExportRow>,
        fields: List<FollowingExportField>,
        format: FollowingExportFormat
    ): String {
        if (fields.isEmpty() || rows.isEmpty()) return ""
        return when (format) {
            FollowingExportFormat.SHAFT_TEXT ->
                rows.joinToString("\n") { formatRowText(it, fields) }
            FollowingExportFormat.CSV -> buildString {
                appendLine(fields.joinToString(",") { it.csvHeader })
                rows.forEach { row ->
                    appendLine(fields.joinToString(",") { field ->
                        val raw = when (field) {
                            FollowingExportField.ID -> row.userId.toString()
                            FollowingExportField.NAME -> row.name.oneLine()
                            FollowingExportField.ACCOUNT -> row.account.oneLine().removePrefix("@")
                        }
                        escapeCsv(raw)
                    })
                }
            }.trimEnd()
            FollowingExportFormat.JSON -> {
                val arr = buildJsonArray {
                    rows.forEach { row ->
                        add(buildJsonObject {
                            if (FollowingExportField.ID in fields) put("uid", row.userId)
                            if (FollowingExportField.NAME in fields) put("name", row.name.oneLine())
                            if (FollowingExportField.ACCOUNT in fields) put("account", row.account.oneLine().removePrefix("@"))
                        })
                    }
                }
                prettyJson.encodeToString(arr)
            }
        }
    }

    private fun String.oneLine(): String = trim().replace(Regex("\\s+"), " ")

    private fun escapeCsv(raw: String): String =
        if (raw.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"${raw.replace("\"", "\"\"")}\""
        } else {
            raw
        }
}

private const val EXPORT_PAGE_SIZE = 300

/**
 * 关注画师导出弹窗（移植自 Shaft `FollowingExportSheet`，Material 3 Expressive + 故障隔离）：
 * - 支持多选导出字段（UID / 昵称 / @账号）并上下调整字段顺序（至少保留一项）；
 * - 支持 Shaft 文本（`·` 分隔）、CSV、JSON 三种格式与实时样例预览；
 * - 支持从本地镜像按当前书架、筛选和排序全量分页导出，或导出当前在线列表。
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PtiloFollowingExportSheet(
    shelfLabel: String,
    isPartialSync: Boolean,
    loadRows: suspend () -> List<FollowingExportRow>,
    onShowMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val scope = rememberPtiloSafeScope("following:export", "关注画师导出")
    var fieldOrder by remember { mutableStateOf(FollowingExportField.entries.toList()) }
    var selectedFields by remember { mutableStateOf(FollowingExportField.entries.toSet()) }
    var format by remember { mutableStateOf(FollowingExportFormat.SHAFT_TEXT) }
    var exporting by remember { mutableStateOf(false) }
    var exportedText by remember { mutableStateOf<String?>(null) }
    var exportedCount by remember { mutableIntStateOf(0) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    val activeFields = remember(fieldOrder, selectedFields) {
        fieldOrder.filter { it in selectedFields }
    }
    val samplePreview = remember(activeFields, format) {
        val sample = listOf(
            FollowingExportRow(123456L, "示例画师 A", "artist_a"),
            FollowingExportRow(789012L, "示例画师 B", "artist_b")
        )
        FollowingExportFormatter.formatAll(sample, activeFields, format)
    }

    fun moveField(index: Int, delta: Int) {
        val target = index + delta
        if (target !in fieldOrder.indices) return
        val mutable = fieldOrder.toMutableList()
        val item = mutable.removeAt(index)
        mutable.add(target, item)
        fieldOrder = mutable
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = RoundedCornerShape(28.dp),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("导出关注画师", style = typography.titleLargeEmphasized)
                Text(shelfLabel, style = typography.labelMedium, color = colorScheme.primary)
            }
        },
        text = {
            PtiloFeatureIsolator("following:export", "关注画师导出", trackAsActive = false) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "只导出当前书架、当前筛选和排序结果。点选字段开关，点右侧按钮调整字段顺序。",
                        style = typography.bodySmall,
                        color = colorScheme.onSurfaceVariant
                    )
                    if (isPartialSync) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colorScheme.tertiaryContainer
                        ) {
                            Text(
                                text = "本地镜像尚未完成首次全量同步，当前导出仅包含已同步到的画师。",
                                style = typography.labelSmall,
                                color = colorScheme.onTertiaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // 格式选择胶囊
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FollowingExportFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = format == fmt,
                                onClick = { format = fmt },
                                label = { Text(fmt.label, style = typography.labelSmall, maxLines = 1) },
                                shape = CircleShape
                            )
                        }
                    }

                    // 字段选择与排序列表
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        fieldOrder.forEachIndexed { idx, field ->
                            val isSelected = field in selectedFields
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = if (isSelected) colorScheme.primaryContainer.copy(alpha = 0.55f) else colorScheme.surfaceContainerLow,
                                border = BorderStroke(1.dp, if (isSelected) colorScheme.primary.copy(alpha = 0.45f) else colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Checkbox(
                                        checked = isSelected,
                                        onCheckedChange = { checked ->
                                            if (!checked && selectedFields.size <= 1) {
                                                statusMsg = "至少需要保留一个导出字段"
                                            } else {
                                                statusMsg = null
                                                selectedFields = if (checked) selectedFields + field else selectedFields - field
                                            }
                                        }
                                    )
                                    Text(
                                        text = field.label,
                                        style = typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = { moveField(idx, -1) },
                                        enabled = idx > 0,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) { Text("上移", style = typography.labelSmall) }
                                    TextButton(
                                        onClick = { moveField(idx, 1) },
                                        enabled = idx < fieldOrder.lastIndex,
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp)
                                    ) { Text("下移", style = typography.labelSmall) }
                                }
                            }
                        }
                    }

                    // 实时输出格式预览
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colorScheme.surfaceContainerHighest,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = if (exportedText != null) "已生成 $exportedCount 位画师（预览前 5 行）" else "格式预览",
                                style = typography.labelSmall,
                                color = colorScheme.onSurfaceVariant
                            )
                            val previewBody = exportedText?.lines()?.take(5)?.joinToString("\n") ?: samplePreview
                            Text(
                                text = previewBody.ifBlank { "—" },
                                style = typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    statusMsg?.let {
                        Text(it, style = typography.labelMedium, color = colorScheme.primary)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !exporting && activeFields.isNotEmpty(),
                shape = CircleShape,
                onClick = {
                    scope.launch {
                        exporting = true
                        statusMsg = null
                        try {
                            val rows = withContext(Dispatchers.IO) { loadRows() }
                            if (rows.isEmpty()) {
                                statusMsg = "当前列表为空，没有可导出的画师"
                            } else {
                                val text = FollowingExportFormatter.formatAll(rows, activeFields, format)
                                exportedText = text
                                exportedCount = rows.size
                                val defaultName = "ptilo_following_${System.currentTimeMillis()}.${format.extension}"
                                val saveRes = savePtiloTextFile("导出关注画师列表", defaultName, text)
                                when {
                                    saveRes == null -> {
                                        statusMsg = "已整理 ${rows.size} 位画师（当前平台不支持直接弹窗保存，请先在预览或桌面端保存）"
                                    }
                                    saveRes.isSuccess -> {
                                        val path = saveRes.getOrNull().orEmpty()
                                        onShowMessage("已导出 ${rows.size} 位关注画师至 $path")
                                        onDismiss()
                                    }
                                    else -> {
                                        statusMsg = saveRes.exceptionOrNull()?.message ?: "保存文件失败"
                                    }
                                }
                            }
                        } catch (ce: CancellationException) {
                            throw ce
                        } catch (t: Throwable) {
                            statusMsg = t.message ?: "导出关注画师失败"
                        } finally {
                            exporting = false
                        }
                    }
                }
            ) {
                Text(if (exporting) "导出中..." else "导出到文件")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("关闭") }
        }
    )
}

/**
 * 从本地镜像按当前筛选条件全量分页拉取导出行（300 条/页，对齐 Shaft `FollowingExportSheet.buildExport`）。
 */
suspend fun loadMirrorFollowingExportRows(
    mirrorService: BookmarkMirrorService,
    filter: BookmarkFilter
): List<FollowingExportRow> {
    val result = mutableListOf<FollowingExportRow>()
    var offset = 0
    do {
        coroutineContext.ensureActive()
        val page = mirrorService.queryRows(filter, limit = EXPORT_PAGE_SIZE, offset = offset)
        page.forEach { item ->
            val payload = BookmarkMirrorMapper.decodeUserPreviewPayload(item.payloadJson)
            val uid = payload?.userId?.takeIf { it > 0L } ?: item.targetId
            if (uid > 0L) {
                result.add(
                    FollowingExportRow(
                        userId = uid,
                        name = payload?.name?.ifBlank { item.title } ?: item.title,
                        account = payload?.account.orEmpty()
                    )
                )
            }
        }
        offset += page.size
    } while (page.size == EXPORT_PAGE_SIZE)
    return result
}

fun List<PtiloFollowedUser>.toFollowingExportRows(): List<FollowingExportRow> =
    map { FollowingExportRow(userId = it.id, name = it.name, account = it.account) }

fun MirrorRestrict.exportShelfTitle(): String = when (this) {
    MirrorRestrict.PUBLIC -> "公开关注书架"
    MirrorRestrict.PRIVATE -> "悄悄关注书架"
}

@Preview(name = "关注画师导出弹窗 · 360dp", widthDp = 360, heightDp = 520)
@Composable
private fun PtiloFollowingExportSheetPreview() {
    TomatoTheme {
        PtiloFollowingExportSheet(
            shelfLabel = "公开关注书架",
            isPartialSync = true,
            loadRows = { emptyList() },
            onShowMessage = {},
            onDismiss = {}
        )
    }
}
