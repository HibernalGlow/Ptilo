package org.ptilo.core.application.recall

import org.ptilo.core.domain.recall.RecallCapability
import org.ptilo.core.domain.recall.RecallDataSource
import org.ptilo.core.domain.recall.RecallSourceDescriptor

class RecallRegistry {
    private val sources = LinkedHashMap<String, RecallDataSource>()

    fun register(source: RecallDataSource) {
        sources[source.descriptor.id] = source
    }

    fun registerAll(items: Iterable<RecallDataSource>) {
        items.forEach(::register)
    }

    fun unregister(sourceId: String): Boolean = sources.remove(sourceId) != null

    fun get(sourceId: String): RecallDataSource? = sources[sourceId]

    fun require(sourceId: String): RecallDataSource =
        sources[sourceId] ?: throw IllegalArgumentException("Unregistered recall source: $sourceId")

    fun all(): List<RecallSourceDescriptor> = sources.values.map { it.descriptor }

    fun findByContentType(contentType: String): List<RecallSourceDescriptor> =
        sources.values.map { it.descriptor }.filter { contentType in it.supportedContentTypes }

    fun findByCapability(capability: RecallCapability): List<RecallSourceDescriptor> =
        sources.values.map { it.descriptor }.filter { capability in it.capabilities }
}
