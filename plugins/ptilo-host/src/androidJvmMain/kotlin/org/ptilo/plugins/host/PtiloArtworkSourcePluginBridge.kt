package org.ptilo.plugins.host

import org.ptilo.core.contracts.ArtworkAuthorRef
import org.ptilo.core.contracts.ContentRating
import org.ptilo.core.contracts.MediaKey
import org.ptilo.core.contracts.MediaVariant
import org.ptilo.core.contracts.MediaVariantRole
import org.ptilo.core.contracts.NormalizedTag
import org.ptilo.core.contracts.TagCategory
import org.ptilo.core.contracts.UnifiedArtwork
import org.ptilo.core.domain.PtiloFaultRegistry
import org.ptilo.core.domain.source.ArtworkPage
import org.ptilo.core.domain.source.ArtworkQuery
import org.ptilo.core.domain.source.ArtworkSource
import org.ptilo.core.domain.source.ArtworkSourceDescriptor
import org.ptilo.core.domain.source.ArtworkSourceKind
import org.ptilo.core.domain.source.SourceCapability
import org.ptilo.core.domain.source.TagAutocompleteCapable
import org.ptilo.core.domain.source.TagSuggestion
import org.ptilo.plugin.api.PluginPermission
import org.ptilo.plugins.api.PluginArtworkSourceDescriptor
import org.ptilo.plugins.api.PluginUnifiedArtwork
import org.ptilo.plugins.api.PtiloArtworkSourceService
import org.ptilo.plugins.api.PtiloPluginServices

data class ContributedArtworkSource(
    val pluginId: String,
    val spec: PluginArtworkSourceDescriptor
)

/**
 * 将 Zipline 插件提供的 `PtiloArtworkSourceService` 适配为标准 [ArtworkSource]，
 * 并经由 `ZiplinePluginInstance.runSafely` 与 [PtiloFaultRegistry] 实现插件级故障隔离。
 */
suspend fun PtiloPluginHost.listArtworkSourcePlugins(): List<ContributedArtworkSource> {
    return manager.listInstalled()
        .filter { it.enabled && it.pendingNewPermissions.isEmpty() }
        .mapNotNull { rec -> manager.ensureStarted(rec.manifest.id).getOrNull() }
        .filter { PluginPermission.SEARCH_EXTENSION in it.manifest.permissions }
        .flatMap { inst ->
            val svc = inst.takeTracked { take<PtiloArtworkSourceService>(PtiloPluginServices.ARTWORK_SOURCES) }
                .getOrNull() ?: return@flatMap emptyList()
            inst.runSafely { svc.listSources() }
                .onFailure { err ->
                    PtiloFaultRegistry.recordFault(
                        featureId = "plugin:source:${inst.manifest.id}",
                        featureTitle = "图源插件: ${inst.manifest.name}",
                        throwable = err,
                        quarantine = false
                    )
                }
                .getOrDefault(emptyList())
                .map { ContributedArtworkSource(inst.manifest.id, it) }
        }
}

fun PtiloPluginHost.asArtworkSource(contribution: ContributedArtworkSource): ArtworkSource =
    ZiplinePluginArtworkSourceAdapter(this, contribution.pluginId, contribution.spec)

private class ZiplinePluginArtworkSourceAdapter(
    private val host: PtiloPluginHost,
    private val pluginId: String,
    private val spec: PluginArtworkSourceDescriptor
) : ArtworkSource, TagAutocompleteCapable {

    override val descriptor: ArtworkSourceDescriptor = ArtworkSourceDescriptor(
        sourceId = spec.sourceId,
        displayName = spec.displayName,
        kind = ArtworkSourceKind.ZIPLINE_PLUGIN,
        baseUrl = spec.baseUrl,
        capabilities = buildSet {
            add(SourceCapability.SEARCH)
            add(SourceCapability.DETAIL)
            if (spec.supportsAutocomplete) add(SourceCapability.TAG_AUTOCOMPLETE)
        }
    )

    override suspend fun search(query: ArtworkQuery): ArtworkPage {
        val inst = host.startPlugin(pluginId).getOrThrow()
        val svc = inst.takeTracked { take<PtiloArtworkSourceService>(PtiloPluginServices.ARTWORK_SOURCES) }.getOrThrow()
        val page = inst.runSafely {
            svc.search(spec.sourceId, query.effectiveTagString(), query.cursor, query.limit)
        }.getOrThrow()
        return ArtworkPage(
            sourceId = page.sourceId.ifBlank { spec.sourceId },
            items = page.items.map { it.toUnifiedArtwork() },
            nextCursor = page.nextCursor,
            hasMore = page.hasMore,
            warning = page.warning
        )
    }

    override suspend fun getDetail(nativeId: String): UnifiedArtwork? {
        val inst = host.startPlugin(pluginId).getOrThrow()
        val svc = inst.takeTracked { take<PtiloArtworkSourceService>(PtiloPluginServices.ARTWORK_SOURCES) }.getOrThrow()
        return inst.runSafely { svc.getDetail(spec.sourceId, nativeId) }.getOrThrow()?.toUnifiedArtwork()
    }

    override suspend fun autocompleteTags(prefix: String, limit: Int): List<TagSuggestion> {
        if (!spec.supportsAutocomplete) return emptyList()
        val inst = host.startPlugin(pluginId).getOrNull() ?: return emptyList()
        val svc = inst.takeTracked { take<PtiloArtworkSourceService>(PtiloPluginServices.ARTWORK_SOURCES) }.getOrNull()
            ?: return emptyList()
        return inst.runSafely { svc.autocompleteTags(spec.sourceId, prefix, limit) }
            .getOrDefault(emptyList())
            .map {
                TagSuggestion(
                    name = it.name,
                    translatedName = it.translatedName,
                    category = TagCategory.entries.firstOrNull { c -> c.name.equals(it.category, ignoreCase = true) }
                        ?: TagCategory.GENERAL,
                    postCount = it.postCount
                )
            }
    }
}

private fun PluginUnifiedArtwork.toUnifiedArtwork(): UnifiedArtwork = UnifiedArtwork(
    key = MediaKey(sourceId, nativeId),
    title = title,
    authors = authors.map { ArtworkAuthorRef(name = it) },
    mediaAssets = buildList {
        if (previewUrl.isNotBlank()) add(MediaVariant(MediaVariantRole.PREVIEW, previewUrl, width, height))
        if (sampleUrl.isNotBlank()) add(MediaVariant(MediaVariantRole.SAMPLE, sampleUrl, width, height))
        if (originalUrl.isNotBlank()) add(MediaVariant(MediaVariantRole.ORIGINAL, originalUrl, width, height))
    },
    tags = tags.map { t ->
        NormalizedTag(
            name = t.name,
            translatedName = t.translatedName,
            category = TagCategory.entries.firstOrNull { it.name.equals(t.category, ignoreCase = true) }
                ?: TagCategory.GENERAL
        )
    },
    rating = ContentRating.fromBooruCode(rating),
    score = score,
    sourceUrl = sourceUrl,
    createdAt = createdAt
)
