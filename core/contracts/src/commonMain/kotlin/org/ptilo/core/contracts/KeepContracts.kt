package org.ptilo.core.contracts

import kotlinx.serialization.Serializable

@Serializable
data class KeepEntryDto(
    val artworkId: Long,
    val createdAt: Long
)

@Serializable
data class KeepStatusDto(
    val artworkId: Long,
    val kept: Boolean,
    val createdAt: Long? = null
)
