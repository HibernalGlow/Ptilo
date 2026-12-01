package org.nsh07.pomodoro.ui

import org.nsh07.pomodoro.ui.mediaai.resolvePlatformMediaAiModelBaseDir
import org.ptilo.core.domain.PtiloSettings
import org.ptilo.infrastructure.sync.PtiloTranslatorEngine
import org.ptilo.infrastructure.sync.createDefaultSyncCredentialStore

/**
 * Bridge from the portable translation state to Ptilo's translation engine.
 *
 * The engine lives in `androidJvmMain` (the intermediate source set shared by Android and JVM),
 * so no `expect/actual` is needed. The API key is loaded here, inside the suspend call, and never
 * stored in the translation state or used as part of a cache key.
 */
internal suspend fun translateInspectorTexts(
    texts: List<String>,
    settings: PtiloSettings,
): Result<List<String>> {
    val apiKey = createDefaultSyncCredentialStore().load().aiTranslateApiKey
    val modelBaseDir = resolvePlatformMediaAiModelBaseDir()
    return PtiloTranslatorEngine().translateParagraphs(
        paragraphs = texts,
        settings = settings,
        apiKey = apiKey,
        modelBaseDir = modelBaseDir
    )
}
