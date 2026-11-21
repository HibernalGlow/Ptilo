package org.ptilo.core.contracts

import kotlinx.serialization.Serializable

/** Pixiv tag identity and its optional translated display label. */
@Serializable
data class WorkTagDto(val name: String, val translatedName: String? = null) {
    val displayName: String get() = translatedName?.takeIf { it.isNotBlank() } ?: name
}
