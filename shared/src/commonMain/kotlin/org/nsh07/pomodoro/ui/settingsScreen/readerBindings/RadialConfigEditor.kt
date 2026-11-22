package org.nsh07.pomodoro.ui.settingsScreen.readerBindings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.ptilo.core.inputbindings.model.InputBindingsConfig
import org.ptilo.core.inputbindings.editing.nextBindingId
import org.ptilo.core.inputbindings.editing.withBinding
import org.ptilo.core.inputbindings.radial.RadialConfig
import org.ptilo.core.inputbindings.radial.RadialMenuItem
import org.ptilo.core.inputbindings.radial.isRadialConfigValid
import org.ptilo.core.inputbindings.radial.radialPresetBindings
import org.ptilo.core.inputbindings.radial.validateRadial
import org.ptilo.reader.bindings.readerActionLabel
import org.ptilo.reader.bindings.readerActionOptions

/**
 * Edits which reader action each radial slot performs. Actions live in the binding table as
 * Radial descriptors, so editing a slot rewrites one InputBinding (same shape as Rossi).
 */
@Composable
internal fun RadialConfigEditor(
    config: RadialConfig,
    bindings: InputBindingsConfig,
    onConfigChange: (RadialConfig) -> Unit,
    onBindingsChange: (InputBindingsConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    val problems = remember(config) { validateRadial(config) }
    val menu = remember(config) { config.activeMenu() }
    Column(modifier.fillMaxWidth()) {
        Text("轮盘布局", style = typography.titleSmall)
        if (problems.isNotEmpty()) {
            problems.forEach { Text(it, color = colorScheme.error, style = typography.bodySmall) }
        } else {
            Text("配置有效", color = colorScheme.primary, style = typography.bodySmall)
        }

        OutlinedButton(
            onClick = {
                val fresh = radialPresetBindings()
                onBindingsChange(
                    bindings.copy(bindings = bindings.bindings.filterNot { it.id.startsWith("preset-radial-") } + fresh)
                )
                if (!isRadialConfigValid(config)) onConfigChange(
                    org.ptilo.core.inputbindings.radial.defaultRadialConfig()
                )
            },
            modifier = Modifier.testTag("radial_reset_preset"),
        ) { Text("恢复出厂轮盘") }

        if (menu == null) {
            Text("没有可用轮盘", color = colorScheme.error)
            return@Column
        }
        menu.layers.forEachIndexed { levelIndex, items ->
            Text("第 ${levelIndex + 1} 环", style = typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
            FlowRow(horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)) {
                items.forEach { item ->
                    RadialSlotChip(
                        item = item,
                        menuId = menu.id,
                        bindings = bindings,
                        onAssign = { actionId ->
                            val descriptor = org.ptilo.core.inputbindings.radial.radialInput(menu.id, item.id)
                            val existing = bindings.bindings.firstOrNull { binding ->
                                binding.input == descriptor
                            }
                            val updated = if (existing != null) {
                                bindings.updateBindingInput(existing.id, actionId)
                            } else {
                                bindings.withBinding(
                                    org.ptilo.core.inputbindings.model.InputBinding(
                                        id = bindings.nextBindingId("radial"),
                                        action = actionId,
                                        context = "reader",
                                        enabled = true,
                                        input = descriptor,
                                    )
                                )
                            }
                            onBindingsChange(updated)
                        },
                    )
                }
            }
        }
    }
}

private fun InputBindingsConfig.updateBindingInput(id: String, actionId: String): InputBindingsConfig =
    copy(bindings = bindings.map { if (it.id == id) it.copy(action = actionId) else it })

@Composable
private fun RadialSlotChip(
    item: RadialMenuItem,
    menuId: String,
    bindings: InputBindingsConfig,
    onAssign: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val descriptor = org.ptilo.core.inputbindings.radial.radialInput(menuId, item.id)
    val current = bindings.bindings.firstOrNull { it.input == descriptor }?.action

    androidx.compose.material3.Surface(
        shape = androidx.compose.material3.MaterialTheme.shapes.small,
        color = colorScheme.surfaceContainerHigh,
    ) {
        Column {
            FilterChip(
                selected = current != null,
                onClick = { expanded = true },
                label = { Text("${item.label}: ${current?.let(::readerActionLabel) ?: "未绑定"}") },
                modifier = Modifier.testTag("radial_slot_${menuId}_${item.slotIndex}"),
            )
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                readerActionOptions.forEach { (id, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = {
                        onAssign(id)
                        expanded = false
                    })
                }
            }
        }
    }
}
