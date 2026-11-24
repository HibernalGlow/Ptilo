/*
 * 操作绑定系统暂时停用，保留源码以备后续恢复。
 * Operation binding system commented out for now.
 */
package org.ptilo.core.inputbindings

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import org.ptilo.core.inputbindings.context.validateContexts
import org.ptilo.core.inputbindings.context.validateContexts
import org.ptilo.core.inputbindings.migration.BindingMigration
import org.ptilo.core.inputbindings.migration.CURRENT_VERSION
import org.ptilo.core.inputbindings.migration.FORMAT
import org.ptilo.core.inputbindings.model.InputBinding
import org.ptilo.core.inputbindings.model.InputBindingsConfig
import org.ptilo.core.inputbindings.model.InputDescriptor
import org.ptilo.core.inputbindings.model.MAX_ACTION_SEQUENCE_LENGTH

class BindingsException(message: String) : IllegalArgumentException(message)

/** Public entry point for the ported Rossi operation-binding engine. */
object OperationBindings {

    /** Lenient parser: unknown keys ignored, defaults applied — matches serde's tolerant decode. */
    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
        explicitNulls = false
        classDiscriminator = "device"
    }

    fun encodeConflictKey(context: String, input: InputDescriptor): String =
        json.encodeToString(JsonArray(listOf(JsonPrimitive(context), json.encodeToJsonElement(InputDescriptor.serializer(), input))))

    /** Decode a v2 document. Call validate() for full referential checks. */
    fun decode(raw: String): InputBindingsConfig = json.decodeFromString(raw)

    /** Encode a config back to a canonical v2 JSON string. */
    fun encode(config: InputBindingsConfig): String = json.encodeToString(config)

    fun validate(config: InputBindingsConfig) {
        require(config.format == FORMAT && config.formatVersion == CURRENT_VERSION) {
            "Unsupported bindings format/version"
        }
        require(bindingsAreValid(config.bindings)) { "Invalid binding parameters or duplicate ids" }
        validateContexts(config.contexts)
        require(config.bindings.all { row -> config.contexts.any { it.id == row.context } }) {
            "Unknown binding context"
        }
    }

    /** Migrate a raw v1/v2 document to a canonical v2 JSON string, preserving extension fields. */
    fun migrate(raw: String): String = json.encodeToString(BindingMigration.migrate(raw, json).document)
}

fun bindingsAreValid(bindings: List<InputBinding>): Boolean {
    val ids = HashSet<String>()
    return bindings.all { binding ->
        binding.id.isNotBlank() && ids.add(binding.id) &&
            binding.context.isNotBlank() && binding.action.isNotBlank() &&
            binding.followUpActions.size < MAX_ACTION_SEQUENCE_LENGTH &&
            binding.followUpActions.all { it.isNotBlank() } &&
            when (val input = binding.input) {
                is InputDescriptor.Keyboard -> input.code.isNotBlank()
                is InputDescriptor.Mouse -> input.button in 0 until 8 && areaValid(input.area)
                is InputDescriptor.MouseGesture ->
                    input.button in 0 until 8 && input.directions.isNotEmpty() && input.directions.size <= 16
                is InputDescriptor.Wheel -> true
                is InputDescriptor.Touch ->
                    input.fingers in 1..3 &&
                        !(input.gesture == org.ptilo.core.inputbindings.model.TouchGesture.DoubleTap && input.fingers != 1) &&
                        areaValid(input.area)
                is InputDescriptor.Gamepad -> input.button in 0 until 32
                is InputDescriptor.Radial -> input.menuId.isNotEmpty() && input.itemId.isNotEmpty()
                is InputDescriptor.Command -> input.command.isNotBlank()
            }
    }
}

private fun areaValid(area: String?): Boolean = area == null || area.isNotBlank()
