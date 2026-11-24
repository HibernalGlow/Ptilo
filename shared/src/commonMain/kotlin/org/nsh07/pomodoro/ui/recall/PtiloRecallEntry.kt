package org.nsh07.pomodoro.ui.recall

import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import org.nsh07.pomodoro.ui.PtiloExpressiveIconAction
import org.ptilo.core.domain.recall.RecallSessionRequest
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.play

/** Stable source IDs shared by browser surfaces and the platform source adapters. */
object PtiloRecallSourceIds {
    const val FOLLOWING_WORKS = "following.works"
    const val BOOKMARKS_WORKS = "bookmarks.works"
    const val HISTORY_WORKS = "history.works"
    const val WATCH_LATER_WORKS = "watch-later.works"
    const val NOVEL_MARKERS = "novel.markers"
    const val KEEP_WORKS = "keep.works"
    const val RECOMMENDATION_BATCH = "history.recommendation-batch"
    const val SEARCH_WORKS = "search.works"
    const val RANKING_ILLUSTRATIONS = "ranking.illustrations"
    const val DISCOVER_WORKS = "discover.works"
    const val RECOMMENDED_ARTISTS = "recommended.artists"
    const val RANKING_ARTISTS = "ranking.artists"
    const val ARTIST_WORKS = "artist.works"
    const val PRESET_RANKING = "preset.ranking"
}

fun ptiloRecallRequest(
    sourceId: String,
    accountId: Long?,
    vararg parameters: Pair<String, String>
): RecallSessionRequest = RecallSessionRequest(
    sourceId = sourceId,
    accountId = accountId,
    parameters = buildJsonObject {
        parameters.forEach { (key, value) -> put(key, JsonPrimitive(value)) }
    }
)

@Composable
fun PtiloRecallEntryAction(
    request: RecallSessionRequest,
    onOpen: (RecallSessionRequest) -> Unit,
    contentDescription: String = "打开快速回顾",
    tooltipText: String = contentDescription,
    size: Dp = 44.dp,
    containerColor: Color = colorScheme.surfaceContainerHighest,
    contentColor: Color = colorScheme.onSurfaceVariant,
    morphGroupKey: String = "recall_entry",
    morphIndex: Int = 0
) {
    PtiloExpressiveIconAction(
        icon = Res.drawable.play,
        contentDescription = contentDescription,
        tooltipText = tooltipText,
        onClick = { onOpen(request) },
        size = size.coerceAtLeast(38.dp),
        containerColor = containerColor,
        contentColor = contentColor,
        morphGroupKey = morphGroupKey,
        morphIndex = morphIndex
    )
}
