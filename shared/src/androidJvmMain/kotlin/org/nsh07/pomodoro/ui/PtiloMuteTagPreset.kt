package org.nsh07.pomodoro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import org.nsh07.pomodoro.ui.theme.TomatoTheme

@Composable
internal fun MuteTagPreset(name: String, muted: Boolean, onToggle: () -> Unit) {
    val kind = if (muted) TagHighlightKind.BLOCKED else TagHighlightKind.NORMAL
    val blocked = MaterialTheme.colorScheme.tagStatusColors(TagHighlightKind.BLOCKED)
    FilterChip(
        selected = muted,
        onClick = onToggle,
        modifier = Modifier.heightIn(min = 48.dp).semantics { stateDescription = if (muted) kind.statusLabel else "未屏蔽" },
        label = { Text(name) },
        leadingIcon = if (muted) {{ TagStatusMark(kind, blocked.content, 16.dp) }} else null,
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = blocked.container,
            selectedLabelColor = blocked.content
        ),
        shape = tagStatusShape(kind)
    )
}

@Preview(name = "标签屏蔽 · 预设", widthDp = 360)
@Composable
private fun MuteTagPresetPreview() {
    TomatoTheme(darkTheme = false, dynamicColor = false) {
        Surface {
            Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                MuteTagPreset("AI", muted = true) {}
                MuteTagPreset("R-18G", muted = false) {}
            }
        }
    }
}
