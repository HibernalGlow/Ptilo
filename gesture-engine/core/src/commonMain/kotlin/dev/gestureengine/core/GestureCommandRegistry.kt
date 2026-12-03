package dev.gestureengine.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Binds a recognized [gestureId] to an opaque host [actionId] within an optional [scope].
 *
 * Host apps define their own `actionId` and `scope` strings (e.g. `"global"`, `"gallery"`,
 * `"reader"`, `"detail"`), keeping `:gesture-engine:core` completely framework- and app-agnostic.
 */
@Serializable
data class GestureCommandBinding(
    val id: String,
    val gestureId: String,
    val actionId: String,
    val scope: String = SCOPE_GLOBAL,
    val label: String = "",
    val enabled: Boolean = true,
) {
    companion object {
        const val SCOPE_GLOBAL = "global"
    }
}

/**
 * Full portable snapshot of templates + command bindings for persistence, sync, and import/export.
 */
@Serializable
data class GestureEngineConfig(
    val formatVersion: Int = 1,
    val customTemplates: List<GestureTemplate> = emptyList(),
    val bindings: List<GestureCommandBinding> = emptyList(),
    val minScoreThreshold: Float = 0.78f,
)

/**
 * Outcome of running a stroke through [GestureCommandEngine].
 */
sealed interface GestureDispatchResult {
    data class Executed(
        val match: GestureRecognitionResult.Matched,
        val binding: GestureCommandBinding,
        val handled: Boolean,
    ) : GestureDispatchResult

    data class UnboundGesture(
        val match: GestureRecognitionResult.Matched,
        val activeScopes: List<String>,
    ) : GestureDispatchResult

    data class NotRecognized(
        val noMatch: GestureRecognitionResult.NoMatch,
    ) : GestureDispatchResult
}

/**
 * Portable JSON codec for [GestureEngineConfig] and [GestureTemplateLibrary].
 */
object GestureEngineCodec {
    val json: Json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    fun encodeConfig(config: GestureEngineConfig): String =
        json.encodeToString(GestureEngineConfig.serializer(), config)

    fun decodeConfig(raw: String): GestureEngineConfig =
        json.decodeFromString(GestureEngineConfig.serializer(), raw)

    fun encodeTemplates(library: GestureTemplateLibrary): String =
        json.encodeToString(GestureTemplateLibrary.serializer(), library)

    fun decodeTemplates(raw: String): GestureTemplateLibrary =
        json.decodeFromString(GestureTemplateLibrary.serializer(), raw)
}

/**
 * High-level, host-agnostic facade that ties [HybridGestureRecognizer] to scoped command bindings
 * and a pluggable action dispatcher callback.
 */
class GestureCommandEngine(
    builtInTemplates: List<GestureTemplate> = BuiltInGestureTemplates.all,
    initialConfig: GestureEngineConfig = GestureEngineConfig(),
    private val onDispatchAction: ((actionId: String, match: GestureRecognitionResult.Matched) -> Boolean)? = null,
) {
    private val builtIns: List<GestureTemplate> = builtInTemplates
    private var config: GestureEngineConfig = initialConfig
    private val actionHandlers = LinkedHashMap<String, (GestureRecognitionResult.Matched) -> Boolean>()

    private var recognizer: HybridGestureRecognizer = buildRecognizer(initialConfig)

    fun currentConfig(): GestureEngineConfig = config

    fun allTemplates(): List<GestureTemplate> = recognizer.templates()

    fun updateConfig(newConfig: GestureEngineConfig) {
        config = newConfig
        recognizer = buildRecognizer(newConfig)
    }

    fun addCustomTemplate(template: GestureTemplate) {
        val updated = config.copy(
            customTemplates = config.customTemplates + template.copy(isBuiltIn = false),
        )
        updateConfig(updated)
    }

    fun removeCustomTemplate(templateId: String) {
        val updated = config.copy(
            customTemplates = config.customTemplates.filterNot { it.id == templateId },
        )
        updateConfig(updated)
    }

    fun upsertBinding(binding: GestureCommandBinding) {
        val remaining = config.bindings.filterNot { it.id == binding.id }
        updateConfig(config.copy(bindings = remaining + binding))
    }

    fun removeBinding(bindingId: String) {
        updateConfig(config.copy(bindings = config.bindings.filterNot { it.id == bindingId }))
    }

    fun registerAction(actionId: String, handler: (GestureRecognitionResult.Matched) -> Boolean) {
        actionHandlers[actionId] = handler
    }

    fun unregisterAction(actionId: String) {
        actionHandlers.remove(actionId)
    }

    fun resolveBinding(
        gestureId: String,
        activeScopes: List<String> = listOf(GestureCommandBinding.SCOPE_GLOBAL),
    ): GestureCommandBinding? {
        val orderedScopes = if (GestureCommandBinding.SCOPE_GLOBAL in activeScopes) {
            activeScopes
        } else {
            activeScopes + GestureCommandBinding.SCOPE_GLOBAL
        }
        for (scope in orderedScopes) {
            val found = config.bindings.firstOrNull {
                it.enabled && it.gestureId == gestureId && it.scope == scope
            }
            if (found != null) return found
        }
        return null
    }

    fun preview(
        stroke: GestureStroke,
        activeScopes: List<String> = listOf(GestureCommandBinding.SCOPE_GLOBAL),
    ): Pair<GestureRecognitionResult, GestureCommandBinding?> {
        val result = recognizer.preview(stroke)
        val binding = (result as? GestureRecognitionResult.Matched)
            ?.let { resolveBinding(it.templateId, activeScopes) }
        return result to binding
    }

    fun recognizeAndDispatch(
        stroke: GestureStroke,
        activeScopes: List<String> = listOf(GestureCommandBinding.SCOPE_GLOBAL),
    ): GestureDispatchResult {
        return when (val result = recognizer.recognize(stroke)) {
            is GestureRecognitionResult.NoMatch -> GestureDispatchResult.NotRecognized(result)
            is GestureRecognitionResult.Matched -> {
                val binding = resolveBinding(result.templateId, activeScopes)
                    ?: return GestureDispatchResult.UnboundGesture(result, activeScopes)
                val handled = actionHandlers[binding.actionId]?.invoke(result)
                    ?: onDispatchAction?.invoke(binding.actionId, result)
                    ?: false
                GestureDispatchResult.Executed(result, binding, handled)
            }
        }
    }

    private fun buildRecognizer(cfg: GestureEngineConfig): HybridGestureRecognizer =
        HybridGestureRecognizer(
            templates = builtIns + cfg.customTemplates,
            config = GestureRecognizerConfig(minScoreThreshold = cfg.minScoreThreshold),
        )
}
