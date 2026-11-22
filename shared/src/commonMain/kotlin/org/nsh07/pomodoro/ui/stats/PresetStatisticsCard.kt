package org.nsh07.pomodoro.ui.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import org.ptilo.core.domain.*

@Composable
internal fun PresetStatisticsCard(accountId: Long, repository: PresetCollectionRepository = koinInject(), settings: SettingsRepository = koinInject()) {
    var versions by remember(accountId) { mutableStateOf(emptyList<Pair<String, String>>()) }
    var selected by remember(accountId) { mutableStateOf<String?>(null) }
    var compare by remember(accountId) { mutableStateOf<String?>(null) }
    var insights by remember(accountId) { mutableStateOf<PresetRankInsights?>(null) }
    var overlap by remember(accountId) { mutableStateOf<PresetRankOverlap?>(null) }
    LaunchedEffect(accountId) {
        versions = withContext(Dispatchers.IO) {
            settings.load().searchPresets.mapNotNull { preset ->
                repository.versions(accountId, preset.id).firstOrNull { it.archivedAt == null }
                    ?.takeIf { repository.totals(accountId, it.id, PresetRankQuery()).count > 0 }
                    ?.let { it.id to preset.name }
            }
        }
        selected = versions.firstOrNull()?.first
    }
    LaunchedEffect(accountId, selected, compare) {
        val id = selected ?: return@LaunchedEffect
        insights = repository.insights(accountId, id)
        overlap = compare?.takeIf { it != id }?.let { repository.overlap(accountId, id, it) }
    }
    if (versions.isEmpty()) return
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("搜索预设热度", style = MaterialTheme.typography.titleMedium)
            PresetStatisticsMenu(versions, selected, "选择预设") { selected = it; if (compare == it) compare = null }
            if (versions.size > 1) PresetStatisticsMenu(versions.filterNot { it.first == selected }, compare, "对比另一个预设") { compare = it }
            overlap?.let { Text("交集 ${it.shared} · 本预设独有 ${it.firstOnly} · 对比预设独有 ${it.secondOnly}") }
            insights?.let { data ->
                if (data.publications.isNotEmpty()) {
                    Text("每日投稿 · ${data.publications.first().label} 至 ${data.publications.last().label}")
                    val points = data.publications.takeLast(90)
                    val max = points.maxOf { it.count }.coerceAtLeast(1)
                    val ink = MaterialTheme.colorScheme.primary
                    Canvas(Modifier.fillMaxWidth().height(56.dp).semantics { contentDescription = "每日投稿，单日最高 $max 篇" }) {
                        val step = size.width / points.size
                        points.forEachIndexed { i, b -> drawLine(ink, Offset((i + .5f) * step, size.height),
                            Offset((i + .5f) * step, size.height * (1 - b.count.toFloat() / max)), strokeWidth = (step * .65f).coerceAtLeast(1f)) }
                    }
                }
                Text("收藏分布：${data.distribution.joinToString(" · ") { "${it.label}：${it.count}" }}")
                Text("高频标签：${data.tags.take(6).joinToString(" · ") { "${it.label} (${it.count})" }}")
                Text("高产画师：${data.artists.take(6).joinToString(" · ") { "${it.label} (${it.count})" }}")
            }
        }
    }
}

@Composable
private fun PresetStatisticsMenu(options: List<Pair<String, String>>, selected: String?, label: String, choose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) { Text(options.firstOrNull { it.first == selected }?.second ?: label) }
        DropdownMenu(open, { open = false }) {
            options.forEach { (id, name) -> DropdownMenuItem(text = { Text(name) }, onClick = { choose(id); open = false }) }
        }
    }
}
