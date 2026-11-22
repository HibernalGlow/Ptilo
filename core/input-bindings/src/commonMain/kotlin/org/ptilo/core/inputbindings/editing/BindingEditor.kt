package org.ptilo.core.inputbindings.editing

import org.ptilo.core.inputbindings.model.InputBinding
import org.ptilo.core.inputbindings.model.InputBindingsConfig

/** Immutable CRUD helpers for building a binding editor — none mutate the input config. */

fun InputBindingsConfig.withBinding(binding: InputBinding): InputBindingsConfig =
    copy(bindings = bindings + binding)

fun InputBindingsConfig.updateBinding(id: String, transform: (InputBinding) -> InputBinding): InputBindingsConfig =
    copy(bindings = bindings.map { if (it.id == id) transform(it) else it })

fun InputBindingsConfig.removeBinding(id: String): InputBindingsConfig =
    copy(bindings = bindings.filterNot { it.id == id })

/** Allocate an id not already used in this config. */
fun InputBindingsConfig.nextBindingId(prefix: String = "user"): String {
    val used = bindings.map { it.id }.toSet()
    var n = 1
    while ("$prefix-$n" in used) n++
    return "$prefix-$n"
}
