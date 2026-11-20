package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.vinceglb.filekit.name
import io.github.vinceglb.filekit.readBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.nsh07.pomodoro.ui.settingsScreen.screens.backupRestore.rememberFilePickerLauncher
import org.ptilo.core.application.PixivUseCases
import org.ptilo.core.contracts.IllustSummaryDto
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.domain.RecommendationBatch
import org.ptilo.core.domain.RecommendationHistoryItem
import org.ptilo.core.domain.RecommendationStatus
import org.ptilo.infrastructure.storage.ShaftCacheImportResult
import org.ptilo.infrastructure.storage.ShaftRecommendationCacheAdapter
import org.ptilo.infrastructure.storage.ShaftRecommendationCacheSource
import kotlin.time.Instant

@OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
fun RecommendationHistoryPage(
    accountId: Long?,
    settings: PtiloSettings,
    pixiv: PixivUseCases,
    shaftSource: ShaftRecommendationCacheSource,
    bottomPadding: Dp,
    detailOpen: Boolean,
    onBack: () -> Unit,
    onSelectIllust: (IllustSummaryDto) -> Unit,
    onQuickDownload: (IllustSummaryDto) -> Unit,
    onUpdateSettings: (PtiloSettings) -> Unit
) {
    val history = pixiv.recommendationHistory
    if (accountId == null || history == null) {
        Column(Modifier.fillMaxSize().padding(16.dp)) {
            TextButton(onClick = onBack) { Text("返回") }
            Text("登录后可查看此账号的推荐历史。")
        }
        PtiloPlatformBackHandler(enabled = !detailOpen, onBack = onBack)
        return
    }
    val scope = rememberCoroutineScope()
    var batches by remember { mutableStateOf<List<RecommendationBatch>>(emptyList()) }
    var selected by remember { mutableStateOf<RecommendationBatch?>(null) }
    var items by remember { mutableStateOf<List<RecommendationHistoryItem>>(emptyList()) }
    var moreBatches by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var confirmation by remember { mutableStateOf<String?>(null) }
    var showPolicy by remember { mutableStateOf(false) }
    val adapter = remember(history) { ShaftRecommendationCacheAdapter(history.repository) }

    fun runAction(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                check(history.accountId() == accountId) { "账号已切换" }
                block()
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (error: Exception) { message = error.message ?: "推荐历史操作失败" }
            finally { busy = false }
        }
    }
    suspend fun loadBatches(append: Boolean = false) {
        val page = history.listBatches(accountId, if (append) batches.size else 0)
        batches = if (append) batches + page else page
        moreBatches = page.size == 30
    }
    fun back() {
        if (selected == null) onBack() else { selected = null; items = emptyList() }
    }
    val launchPicker = rememberFilePickerLauncher("*/*") { file ->
        runAction {
            val record = withContext(Dispatchers.Default) { adapter.decode(file.name, file.readBytes().decodeToString()) }
            val result = if (record == null) ShaftCacheImportResult.IGNORED else adapter.import(record, accountId)
            history.prune(accountId)
            loadBatches()
            message = when (result) {
                ShaftCacheImportResult.IMPORTED -> "已导入 Shaft 首屏快照（不是完整推荐历史）"
                ShaftCacheImportResult.ALREADY_IMPORTED -> "此快照已经导入过"
                ShaftCacheImportResult.IGNORED -> "未导入：缓存损坏、过期、账号不符或格式不受支持"
            }
        }
    }
    LaunchedEffect(accountId) {
        busy = true
        try {
            shaftSource.read(accountId).forEach { (name, text) -> adapter.decode(name, text)?.let { adapter.import(it, accountId) } }
            history.prune(accountId)
            loadBatches()
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (error: Exception) {
            message = "读取历史失败：${error.message}"
            // A bad/missing legacy source must not hide the independent Ptilo database.
            try { loadBatches() }
            catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { /* Display the original actionable error. */ }
        } finally { busy = false }
    }
    PtiloPlatformBackHandler(enabled = !detailOpen && !showPolicy && confirmation == null, onBack = ::back)

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            TextButton(onClick = ::back, enabled = !busy) { Text(if (selected == null) "返回" else "批次列表") }
            Text("推荐历史", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.align(Alignment.CenterVertically))
            if (selected == null) {
                TextButton(onClick = { showPolicy = true }, enabled = !busy) { Text("保留策略") }
                TextButton(onClick = { scope.launch { launchPicker() } }, enabled = !busy) { Text("导入 Shaft 缓存") }
                TextButton(onClick = { confirmation = "clear" }, enabled = !busy && batches.isNotEmpty()) { Text("清空") }
            } else {
                TextButton(onClick = { confirmation = selected!!.id }, enabled = !busy) { Text("删除批次") }
            }
        }
        message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error) }
        if (busy) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        val batch = selected
        if (batch == null) {
            if (batches.isEmpty() && !busy) {
                ExpressiveEmptyCard(title = "还没有推荐历史", subtitle = "成功加载的推荐会按批次保存在本机；浏览历史和稍后再看不受影响。",
                    actionLabel = "返回推荐", onAction = onBack)
            } else LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = bottomPadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(batches, key = { it.id }) { entry ->
                    FilledTonalButton(onClick = {
                        runAction { items = history.listItems(accountId, entry.id); selected = entry }
                    }, enabled = !busy, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large) {
                        Column(Modifier.fillMaxWidth().padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(recommendationTime(entry.createdAt), style = MaterialTheme.typography.titleMedium)
                            Text("${recommendationType(entry)} · ${entry.itemCount} 件 · ${recommendationStatus(entry)}")
                            if (entry.source == "shaft-first-page") Text("从 Shaft 首屏快照导入", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                item {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        TextButton(onClick = { runAction { loadBatches() } }, enabled = !busy) { Text("重新读取") }
                        if (moreBatches) TextButton(onClick = { runAction { loadBatches(true) } }, enabled = !busy) { Text("更多批次") }
                    }
                }
            }
        } else {
            Text("${recommendationTime(batch.createdAt)} · ${recommendationType(batch)} · ${recommendationStatus(batch)}")
            Text("本地快照按原顺序显示；作品或图片失效不会删除历史。", style = MaterialTheme.typography.bodySmall)
            LazyVerticalStaggeredGrid(
                columns = StaggeredGridCells.Adaptive(settings.cardMinWidthDp.coerceIn(140, 320).dp),
                modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = bottomPadding),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalItemSpacing = 10.dp
            ) {
                items(items, key = { it.id }) { item ->
                    PtiloIllustMasonryCard(illust = item.snapshot, settings = settings, selected = false,
                        onClick = { onSelectIllust(item.snapshot) }, onDownload = { onQuickDownload(item.snapshot) })
                }
                item(span = StaggeredGridItemSpan.FullLine) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                        if (items.size < batch.itemCount) {
                            FilledTonalButton(onClick = { runAction { items = items + history.listItems(accountId, batch.id, items.size) } }, enabled = !busy) {
                                Text("读取更多已保存作品")
                            }
                        } else if (batch.nextCursor != null && batch.recommendationType == "illust") {
                            OutlinedButton(onClick = {
                                runAction {
                                    val response = pixiv.getHomeFeed(mode = "recommended", limit = 40,
                                        cursor = batch.nextCursor, recommendationBatchId = batch.id)
                                    if (!response.ok) error(response.error?.message ?: "继续加载失败，已保存的内容不受影响")
                                    response.data?.persistenceWarning?.let { error(it) }
                                    val refreshed = history.repository.getBatch(accountId, batch.id) ?: error("此批次已被删除")
                                    val more = history.listItems(accountId, batch.id, items.size)
                                    items = items + more
                                    selected = refreshed
                                }
                            }, enabled = !busy) { Text("尝试联网继续此批次") }
                        }
                    }
                }
            }
        }
    }
    confirmation?.let { target ->
        AlertDialog(onDismissRequest = { confirmation = null }, title = { Text(if (target == "clear") "清空推荐历史？" else "删除此批次？") },
            text = { Text("仅删除当前账号的推荐历史，不影响收藏、稍后再看和浏览历史。") },
            confirmButton = { TextButton(onClick = {
                confirmation = null
                runAction {
                    if (target == "clear") history.repository.clear(accountId) else history.repository.deleteBatch(accountId, target)
                    selected = null; items = emptyList(); loadBatches()
                }
            }) { Text("确认删除") } }, dismissButton = { TextButton(onClick = { confirmation = null }) { Text("取消") } })
    }
    if (showPolicy) RecommendationRetentionDialog(settings, onDismiss = { showPolicy = false }) { updated ->
        onUpdateSettings(updated)
        showPolicy = false
        runAction { history.repository.prune(accountId, org.ptilo.core.domain.RecommendationRetention(
            updated.recommendationHistoryMaxBatches, updated.recommendationHistoryMaxAgeDays
        ), org.ptilo.core.domain.currentTimeMillis()); loadBatches() }
    }
}

private fun recommendationTime(time: Long) = Instant.fromEpochMilliseconds(time).toString().take(19).replace('T', ' ') + " UTC"
private fun recommendationType(batch: RecommendationBatch) = when (batch.recommendationType) {
    "illust" -> "插画推荐"
    "manga" -> "漫画推荐"
    else -> batch.recommendationType
}
private fun recommendationStatus(batch: RecommendationBatch) = if (batch.status == RecommendationStatus.COMPLETE) "已完整加载" else "部分加载 · ${batch.pageCount} 页"

@Composable
private fun RecommendationRetentionDialog(settings: PtiloSettings, onDismiss: () -> Unit, onSave: (PtiloSettings) -> Unit) {
    var count by remember { mutableStateOf(settings.recommendationHistoryMaxBatches) }
    var days by remember { mutableStateOf(settings.recommendationHistoryMaxAgeDays) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("推荐历史保留策略") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("每个账号分别保留最近的批次；达到数量或时间限制时自动清理。")
            Text("最多 $count 批")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(20, 100, 500).forEach { value -> FilterChip(selected = value == count, onClick = { count = value }, label = { Text("$value") }) }
            }
            Text(if (days == 0) "不按时间清理" else "保留 $days 天")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(7, 30, 90, 0).forEach { value -> FilterChip(selected = value == days, onClick = { days = value }, label = { Text(if (value == 0) "不限" else "$value 天") }) }
            }
        }
    }, confirmButton = { TextButton(onClick = { onSave(settings.copy(recommendationHistoryMaxBatches = count, recommendationHistoryMaxAgeDays = days)) }) { Text("保存并清理") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } })
}
