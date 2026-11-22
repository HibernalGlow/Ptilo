package org.nsh07.pomodoro.ui.settingsScreen.readerBindings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme.colorScheme
import androidx.compose.material3.MaterialTheme.typography
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.writeString
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.nsh07.pomodoro.ui.settingsScreen.screens.backupRestore.rememberFilePickerLauncher
import org.nsh07.pomodoro.ui.settingsScreen.screens.backupRestore.rememberFileSaverLauncher
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.core.inputbindings.OperationBindings
import org.ptilo.core.inputbindings.editing.displayLabel
import org.ptilo.core.inputbindings.editing.nextBindingId
import org.ptilo.core.inputbindings.editing.removeBinding
import org.ptilo.core.inputbindings.editing.withBinding
import org.ptilo.core.inputbindings.model.InputBinding
import org.ptilo.core.inputbindings.model.InputBindingsConfig
import org.ptilo.core.inputbindings.model.InputDescriptor
import org.ptilo.core.inputbindings.radial.RadialConfig
import org.ptilo.core.inputbindings.radial.decodeRadialConfig
import org.ptilo.core.inputbindings.radial.defaultRadialConfig
import org.ptilo.core.inputbindings.radial.isRadialConfigValid
import org.ptilo.reader.bindings.ReaderBindingDefaults
import org.ptilo.reader.bindings.readerActionLabel
import org.ptilo.reader.bindings.readerActionOptions

/** Entry dialog/sheet host. Follows PtiloBookmarkTagManager's phone-sheet / desktop-dialog pattern. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReaderBindingsEditorHost(
    settings: PtiloSettings,
    onUpdateSettings: (PtiloSettings) -> Unit,
    onDismiss: () -> Unit,
    isPhone: Boolean = false,
) {
    val phone = isPhone
    val save: (String, String) -> Unit = { bindingsJson, radialJson ->
        onUpdateSettings(
            settings.copy(
                ptiloExtensions = settings.ptiloExtensions.copy(
                    readerBindingsJson = bindingsJson,
                    readerRadialConfigJson = radialJson,
                )
            )
        )
        onDismiss()
    }
    if (phone) {
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = onDismiss,
            shape = androidx.compose.material3.MaterialTheme.shapes.extraLarge,
        ) {
            ReaderBindingsEditorContent(settings = settings, onSave = save, onCancel = onDismiss)
        }
    } else {
        Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            androidx.compose.material3.Surface(
                modifier = Modifier.fillMaxWidth(0.9f).padding(16.dp),
                shape = androidx.compose.material3.MaterialTheme.shapes.extraLarge,
                color = colorScheme.surfaceContainerHigh,
            ) {
                ReaderBindingsEditorContent(settings = settings, onSave = save, onCancel = onDismiss)
            }
        }
    }
}

/** Stateless editor content: binding list, recorder, conflicts, radial, JSON import/export. */
@Composable
internal fun ReaderBindingsEditorContent(
    settings: PtiloSettings,
    onSave: (bindingsJson: String, radialJson: String) -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var bindings by remember {
        mutableStateOf(
            if (settings.ptiloExtensions.readerBindingsJson.isBlank()) ReaderBindingDefaults.config()
            else runCatching { OperationBindings.decode(settings.ptiloExtensions.readerBindingsJson) }
                .getOrElse { ReaderBindingDefaults.config() }
        )
    }
    var radial by remember {
        mutableStateOf(
            if (settings.ptiloExtensions.readerRadialConfigJson.isBlank()) defaultRadialConfig()
            else runCatching { decodeRadialConfig(settings.ptiloExtensions.readerRadialConfigJson).takeIf(::isRadialConfigValid) }
                .getOrNull() ?: defaultRadialConfig()
        )
    }
    val scope = rememberCoroutineScope()

    val pickLauncher = rememberFilePickerLauncher("application/json", "json") { file ->
        scope.launch {
            runCatching {
                val text = file.readBytes().decodeToString()
                bindings = OperationBindings.decode(text).also(OperationBindings::validate)
            }
        }
    }
    val radialPickLauncher = rememberFilePickerLauncher("application/json", "json") { file ->
        scope.launch {
            runCatching {
                val text = file.readBytes().decodeToString()
                decodeRadialConfig(text).takeIf(::isRadialConfigValid)?.let { radial = it }
            }
        }
    }
    val bindingSaver = rememberFileSaverLauncher("ptilo-bindings", "json") { OperationBindings.encode(bindings) }
    val radialSaver = rememberFileSaverLauncher("ptilo-radial", "json") { org.ptilo.core.inputbindings.radial.encodeRadialConfig(radial) }

    Column(modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("操作绑定编辑器", style = typography.titleLarge)

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { scope.launch { pickLauncher() } }, modifier = Modifier.testTag("binding_editor_import")) { Text("导入绑定") }
            OutlinedButton(onClick = bindingSaver, modifier = Modifier.testTag("binding_editor_export")) { Text("导出绑定") }
            OutlinedButton(onClick = { scope.launch { radialPickLauncher() } }) { Text("导入轮盘") }
            OutlinedButton(onClick = radialSaver) { Text("导出轮盘") }
        }

        Text("绑定列表", style = typography.titleSmall)
        bindings.bindings.forEach { binding ->
            BindingRow(
                binding = binding,
                onActionChange = { id -> bindings = bindings.updateAction(binding.id, id) },
                onInputChange = { input -> bindings = bindings.updateInput(binding.id, input) },
                onEnabledChange = { enabled -> bindings = bindings.updateEnabled(binding.id, enabled) },
                onDelete = { bindings = bindings.removeBinding(binding.id) },
            )
        }

        var newAction by remember { mutableStateOf(readerActionOptions.first().first) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ActionDropdown(selected = newAction, onSelect = { newAction = it })
            Button(
                onClick = {
                    bindings = bindings.withBinding(
                        InputBinding(
                            id = bindings.nextBindingId(),
                            action = newAction,
                            context = "reader",
                            enabled = true,
                            input = InputDescriptor.Keyboard("KeyQ"),
                        )
                    )
                },
                modifier = Modifier.testTag("binding_editor_add"),
            ) { Text("添加绑定") }
            OutlinedButton(onClick = {
                bindings = ReaderBindingDefaults.config()
                radial = defaultRadialConfig()
            }, modifier = Modifier.testTag("binding_editor_reset")) { Text("恢复默认") }
        }

        ConflictPanel(config = bindings)
        RadialConfigEditor(
            config = radial,
            bindings = bindings,
            onConfigChange = { radial = it },
            onBindingsChange = { bindings = it },
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            Button(onClick = { onSave(OperationBindings.encode(bindings), org.ptilo.core.inputbindings.radial.encodeRadialConfig(radial)) }) {
                Text("保存")
            }
            OutlinedButton(onClick = onCancel) { Text("取消") }
        }
    }
}

@Composable
private fun BindingRow(
    binding: InputBinding,
    onActionChange: (String) -> Unit,
    onInputChange: (InputDescriptor) -> Unit,
    onEnabledChange: (Boolean) -> Unit,
    onDelete: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = binding.enabled,
                onClick = { onEnabledChange(!binding.enabled) },
                label = { Text(if (binding.enabled) "启用" else "停用") },
            )
            Text(binding.input.displayLabel(), style = typography.bodyMedium, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = onDelete, modifier = Modifier.height(36.dp)) { Text("删除") }
        }
        Text("动作：${readerActionLabel(binding.action)}", style = typography.bodySmall)
        ActionDropdown(selected = binding.action, onSelect = onActionChange)
        InputRecorderTile("点击录制新的按键 / 鼠标 / 滚动 / 触摸", "binding_editor_record_${binding.id}", onInputChange)
    }
}

@Composable
private fun ActionDropdown(selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    androidx.compose.material3.Surface(shape = androidx.compose.material3.MaterialTheme.shapes.small, color = colorScheme.surfaceContainerHigh) {
        Column {
            FilterChip(selected = true, onClick = { expanded = true }, label = { Text(readerActionLabel(selected)) })
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                readerActionOptions.forEach { (id, label) ->
                    DropdownMenuItem(text = { Text(label) }, onClick = { onSelect(id); expanded = false })
                }
            }
        }
    }
}

private fun InputBindingsConfig.updateAction(id: String, action: String): InputBindingsConfig =
    copy(bindings = bindings.map { if (it.id == id) it.copy(action = action) else it })

private fun InputBindingsConfig.updateInput(id: String, input: InputDescriptor): InputBindingsConfig =
    copy(bindings = bindings.map { if (it.id == id) it.copy(input = input) else it })

private fun InputBindingsConfig.updateEnabled(id: String, enabled: Boolean): InputBindingsConfig =
    copy(bindings = bindings.map { if (it.id == id) it.copy(enabled = enabled) else it })
