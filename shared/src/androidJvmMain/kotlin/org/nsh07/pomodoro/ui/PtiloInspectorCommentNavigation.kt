package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.painterResource
import tomato.shared.generated.resources.Res
import tomato.shared.generated.resources.arrow_back

@Composable
internal fun InspectorCommentsHeader(count: Int, onBack: () -> Unit, requestFocus: Boolean = true) {
    val focus = remember { FocusRequester() }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp).focusRequester(focus)) {
            Icon(painterResource(Res.drawable.arrow_back), contentDescription = null, modifier = Modifier.size(18.dp))
            Text("返回详情", modifier = Modifier.padding(start = 6.dp))
        }
        Text(
            "全部评论 ($count)",
            style = typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.semantics { heading() }
        )
    }
    LaunchedEffect(requestFocus) { if (requestFocus) focus.requestFocus() }
}

internal fun Modifier.inspectorCommentsEscape(onBack: () -> Unit): Modifier = onPreviewKeyEvent {
    if (it.key == Key.Escape && it.type == KeyEventType.KeyDown) {
        onBack()
        true
    } else false
}

/** Save scroll and pager positions, without keeping an invisible, interactive detail page behind comments. */
@Composable
internal fun InspectorDetailBody(showComments: Boolean, comments: @Composable () -> Unit, detail: @Composable () -> Unit) {
    val stateHolder = rememberSaveableStateHolder()
    if (showComments) comments() else stateHolder.SaveableStateProvider("artwork_detail", detail)
}
