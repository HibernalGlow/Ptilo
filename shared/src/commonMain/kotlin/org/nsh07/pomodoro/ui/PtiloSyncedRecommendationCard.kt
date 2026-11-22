package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import org.nsh07.pomodoro.ui.theme.TomatoTheme

internal class SyncedRecommendationLoader {
    private val permits = Semaphore(3)
    suspend fun <T> load(work: suspend () -> T?): T? = permits.withPermit {
        try { work() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { null }
    }
}

@Composable
internal fun <T> rememberSyncedRecommendation(
    id: Long,
    loader: SyncedRecommendationLoader,
    fetch: suspend () -> T?
): Pair<T?, Boolean> {
    var item by remember(id, loader) { mutableStateOf<T?>(null) }
    var loading by remember(id, loader) { mutableStateOf(true) }
    LaunchedEffect(id, loader) {
        item = loader.load(fetch)
        loading = false
    }
    return item to loading
}

@Composable
internal fun SyncedRecommendationPlaceholder(id: Long, loading: Boolean) {
    androidx.compose.material3.Surface(
        modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Column(Modifier.padding(16.dp)) {
            Text("作品 #$id", style = MaterialTheme.typography.titleSmall)
            Text(if (loading) "正在加载作品信息…" else "暂不可用，仍保留在原位置", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Preview(name = "同步的推荐作品 · 暂不可用", widthDp = 320)
@Composable
private fun SyncedRecommendationPlaceholderPreview() = TomatoTheme(darkTheme = true, dynamicColor = false) {
    SyncedRecommendationPlaceholder(12345, loading = false)
}
