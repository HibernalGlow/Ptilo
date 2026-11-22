package org.ptilo.core.inputbindings.context

import kotlinx.serialization.Serializable

/** Ported from Rossi `context.rs`. Context names, priorities and ancestry are application data. */
@Serializable
data class ContextDefinition(
    val id: String,
    val priority: Int,
    val parent: String? = null,
    val global: Boolean = false,
    val isolatesGlobal: Boolean = false,
)

class BindingValidationException(message: String) : IllegalArgumentException(message)

/** Rejects empty/duplicate ids, unknown parents and ancestry cycles. */
fun validateContexts(definitions: List<ContextDefinition>) {
    val ids = HashSet<String>()
    for (def in definitions) {
        require(def.id.isNotBlank() && ids.add(def.id)) { "Empty or duplicate context: ${def.id}" }
    }
    for (def in definitions) {
        val seen = HashSet<String>()
        var current = def
        while (current.parent != null) {
            require(seen.add(current.id)) { "Context ancestry cycle: ${def.id}" }
            current = definitions.firstOrNull { it.id == current.parent }
                ?: throw BindingValidationException("Unknown parent context: ${current.parent}")
        }
    }
}

/** A focused descendant also activates its ancestors. Unknown ids are ignored. */
fun activeContexts(definitions: List<ContextDefinition>, active: List<String>): List<ContextDefinition> {
    val result = mutableListOf<ContextDefinition>()
    for (id in active) {
        var current = definitions.firstOrNull { it.id == id }
        while (current != null) {
            if (result.any { it.id == current.id }) break
            result += current
            current = current.parent?.let { parent -> definitions.firstOrNull { it.id == parent } }
        }
    }
    return result
}
