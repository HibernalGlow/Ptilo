package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
internal fun InspectorCommentsHeader(count: Int, requestFocus: Boolean = true) {
    val focus = remember { FocusRequester() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp)
            .focusRequester(focus)
            .focusTarget(),
        verticalAlignment = Alignment.CenterVertically
    ) {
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
