package org.ptilo.core.inputbindings.resolver

import org.ptilo.core.inputbindings.context.ContextDefinition
import org.ptilo.core.inputbindings.context.activeContexts
import org.ptilo.core.inputbindings.model.InputBinding
import org.ptilo.core.inputbindings.model.InputDescriptor

/** Ported from Rossi `descriptor.rs`: area is the only fuzzable field. */
internal fun areaOf(input: InputDescriptor): String? = when (input) {
    is InputDescriptor.Mouse -> input.area
    is InputDescriptor.Touch -> input.area
    else -> null
}

/** A binding with no area matches any area; one with an area must match exactly. */
fun matches(binding: InputDescriptor, event: InputDescriptor): Boolean {
    val normalized = if (areaOf(binding) == null) {
        when (event) {
            is InputDescriptor.Mouse -> event.copy(area = null)
            is InputDescriptor.Touch -> event.copy(area = null)
            else -> event
        }
    } else event
    return binding == normalized
}

internal fun hasExplicitArea(input: InputDescriptor): Boolean = areaOf(input) != null

/** Rust compares (priority, hasExplicitArea) tuples with `>`: priority first, then bool. */
private fun better(a: Pair<Int, Boolean>, b: Pair<Int, Boolean>): Boolean =
    a.first > b.first || (a.first == b.first && a.second && !b.second)

data class InputConflict(val key: String, val bindingIds: List<String>)

/**
 * Conflict key is the JSON of (context, input) so separators inside a host area id cannot collide.
 * Uses the project's canonical json encoding of the pair.
 */
fun conflictKey(context: String, input: InputDescriptor, encode: (String, InputDescriptor) -> String): String =
    encode(context, input)

/** Enabled bindings sharing (context, input) are conflicts. Groups with a single id are dropped. */
fun conflicts(bindings: List<InputBinding>, encode: (String, InputDescriptor) -> String): List<InputConflict> {
    val groups = LinkedHashMap<String, MutableList<String>>()
    for (row in bindings.filter { it.enabled }) {
        val key = conflictKey(row.context, row.input, encode)
        groups.getOrPut(key) { mutableListOf() } += row.id
    }
    return groups.filter { it.value.size > 1 }
        .map { (key, ids) -> InputConflict(key, ids.toList()) }
}

/** Also flags identical inputs in different contexts whose priorities are equal. */
fun conflictsWithContexts(
    bindings: List<InputBinding>,
    definitions: List<ContextDefinition>,
    encode: (String, InputDescriptor) -> String,
): List<InputConflict> {
    val result = conflicts(bindings, encode).toMutableList()
    val enabled = bindings.filter { it.enabled }
    for (i in enabled.indices) {
        for (j in i + 1 until enabled.size) {
            val left = enabled[i]; val right = enabled[j]
            if (left.context == right.context || left.input != right.input) continue
            val l = definitions.firstOrNull { it.id == left.context }
            val r = definitions.firstOrNull { it.id == right.context }
            if (l != null && r != null && l.priority == r.priority) {
                result += InputConflict("equal-priority:${left.context}:${right.context}", listOf(left.id, right.id))
            }
        }
    }
    return result
}

enum class CandidateOutcome {
    Disabled, UnknownContext, InactiveContext, IsolatedGlobal, InputMismatch,
    LowerPriority, LessSpecific, Tied, Matched,
}

data class CandidateDiagnostic(val bindingId: String, val context: String, val outcome: CandidateOutcome)

data class MatchDiagnostic(
    val input: InputDescriptor,
    val activeContexts: List<String>,
    val bindingId: String?,
    val action: String?,
    val candidates: List<CandidateDiagnostic>,
)

private fun rank(
    row: InputBinding,
    input: InputDescriptor,
    definitions: List<ContextDefinition>,
    active: List<ContextDefinition>,
): CandidateOutcome? {
    if (!row.enabled) return CandidateOutcome.Disabled
    val def = definitions.firstOrNull { it.id == row.context } ?: return CandidateOutcome.UnknownContext
    if (def.global) {
        if (active.any { it.isolatesGlobal }) return CandidateOutcome.IsolatedGlobal
    } else if (active.none { it.id == def.id }) {
        return CandidateOutcome.InactiveContext
    }
    if (!matches(row.input, input)) return CandidateOutcome.InputMismatch
    return null // matched
}

private fun priorityOf(
    row: InputBinding,
    definitions: List<ContextDefinition>,
    active: List<ContextDefinition>,
): Pair<Int, Boolean> {
    val def = definitions.first { it.id == row.context }
    return def.priority to hasExplicitArea(row.input)
}

/**
 * Highest (priority, hasExplicitArea) wins; ties keep the first registered row.
 * Returned value is the matching binding plus its priority tuple.
 */
fun resolveWithPriority(
    bindings: List<InputBinding>,
    input: InputDescriptor,
    definitions: List<ContextDefinition>,
    activeIds: List<String>,
): Pair<InputBinding, Pair<Int, Boolean>>? {
    val active = activeContexts(definitions, activeIds)
    var matched: InputBinding? = null
    var best = Int.MIN_VALUE to false
    for (row in bindings) {
        if (rank(row, input, definitions, active) != null) continue
        val priority = priorityOf(row, definitions, active)
        if (matched == null || better(priority, best)) {
            best = priority
            matched = row
        }
    }
    return matched?.let { it to best }
}

fun resolve(
    bindings: List<InputBinding>,
    input: InputDescriptor,
    definitions: List<ContextDefinition>,
    activeIds: List<String>,
): InputBinding? = resolveWithPriority(bindings, input, definitions, activeIds)?.first

/** Diagnostics reuse the exact ranking functions as normal resolution. */
fun diagnose(
    bindings: List<InputBinding>,
    input: InputDescriptor,
    definitions: List<ContextDefinition>,
    activeIds: List<String>,
): MatchDiagnostic {
    val active = activeContexts(definitions, activeIds)
    val matched = resolveWithPriority(bindings, input, definitions, activeIds)
    val best = matched?.second
    val candidates = bindings.map { row ->
        val reason = rank(row, input, definitions, active)
        val outcome = when {
            reason != null -> reason
            matched?.first?.id == row.id -> CandidateOutcome.Matched
            best != null && priorityOf(row, definitions, active).first < best.first -> CandidateOutcome.LowerPriority
            best != null && !priorityOf(row, definitions, active).second && best.second -> CandidateOutcome.LessSpecific
            else -> CandidateOutcome.Tied
        }
        CandidateDiagnostic(row.id, row.context, outcome)
    }
    return MatchDiagnostic(
        input = input,
        activeContexts = active.map { it.id },
        bindingId = matched?.first?.id,
        action = matched?.first?.action,
        candidates = candidates,
    )
}
