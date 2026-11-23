package org.ptilo.core.domain.recall

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import org.ptilo.core.domain.currentTimeMillis

@Serializable
data class RecallSessionRequest(
    val sourceId: String,
    val accountId: Long? = null,
    val parameters: JsonObject = buildJsonObject {},
    val readScope: RecallReadScope = RecallReadScope.GLOBAL,
    val existingSessionId: String? = null
)

@Serializable
data class RecallSession(
    val sessionId: String,
    val sourceId: String,
    val accountId: Long? = null,
    val parameters: JsonObject = buildJsonObject {},
    val cursor: RecallCursor? = null,
    val readScope: RecallReadScope = RecallReadScope.GLOBAL,
    val createdAt: Long = currentTimeMillis(),
    val updatedAt: Long = currentTimeMillis()
)

@Serializable
data class RecallBatch(
    val batchId: String,
    val sessionId: String,
    val sourceId: String,
    val accountId: Long?,
    val items: List<RecallItem>,
    val currentIndex: Int = 0,
    val scrollIndex: Int = 0,
    val scrollOffset: Int = 0,
    val createdAt: Long = currentTimeMillis()
)
