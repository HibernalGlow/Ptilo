package org.ptilo.infrastructure.storage

import kotlinx.serialization.json.Json
import org.ptilo.core.domain.IllustPreviewPages

object IllustPreviewPagesJson {
    private val json = Json { ignoreUnknownKeys = true }

    fun encode(pages: IllustPreviewPages): String = json.encodeToString(pages)

    fun decode(raw: String): IllustPreviewPages =
        runCatching { json.decodeFromString<IllustPreviewPages>(raw) }.getOrElse { IllustPreviewPages() }
}
