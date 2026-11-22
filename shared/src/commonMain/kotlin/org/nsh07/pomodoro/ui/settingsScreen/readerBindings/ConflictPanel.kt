package org.nsh07.pomodoro.ui.settingsScreen.readerBindings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.ptilo.core.inputbindings.OperationBindings
import org.ptilo.core.inputbindings.model.InputBindingsConfig
import org.ptilo.core.inputbindings.resolver.conflictsWithContexts
import org.ptilo.core.inputbindings.resolver.diagnose
import org.ptilo.core.inputbindings.model.InputDescriptor
import org.ptilo.core.inputbindings.editing.displayLabel

/** Lists conflicting bindings with a plain-language explanation of who wins. */
@Composable
internal fun ConflictPanel(
    config: InputBindingsConfig,
    modifier: Modifier = Modifier,
) {
    val conflicts = remember(config) {
        conflictsWithContexts(config.bindings, config.contexts, OperationBindings::encodeConflictKey)
    }
    Column(modifier.fillMaxWidth().testTag("binding_editor_conflict")) {
        Text("冲突检测", style = typography.titleSmall, color = colorScheme.onSurface)
        if (conflicts.isEmpty()) {
            Text("没有检测到冲突。", style = typography.bodySmall, color = colorScheme.onSurfaceVariant)
            return@Column
        }
        conflicts.forEach { conflict ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                Text(
                    text = "${conflict.bindingIds.joinToString(" / ")}：相同输入落在 ${conflict.key}",
                    style = typography.bodySmall,
                    color = colorScheme.error,
                )
            }
        }
    }
}

/** Preview of which binding an input currently resolves to, used next to the recorder. */
@Composable
internal fun ResolutionPreview(
    config: InputBindingsConfig,
    sample: InputDescriptor?,
    modifier: Modifier = Modifier,
) {
    if (sample == null) return
    val result = remember(config, sample) {
        diagnose(config.bindings, sample, config.contexts, listOf("reader"))
    }
    Column(modifier.fillMaxWidth()) {
        Text("输入：${sample.displayLabel()}", style = typography.bodySmall)
        Text(
            text = result.bindingId?.let { "命中 $it → ${result.action}" } ?: "没有绑定匹配该输入",
            style = typography.bodySmall,
            color = if (result.bindingId != null) colorScheme.primary else colorScheme.onSurfaceVariant,
        )
    }
}
