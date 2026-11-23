package org.ptilo.mediaai.runtime.cloud

import kotlinx.serialization.Serializable

@Serializable
enum class CloudEngineType {
    GOOGLE_WEB,
    OPENAI_COMPAT
}

@Serializable
data class CloudTranslatorConfig(
    val baseUrl: String = "https://api.openai.com/v1",
    val model: String = "gpt-4o-mini",
    val apiKey: String = "",
    val targetLang: String = "zh-CN",
    val engineType: CloudEngineType = CloudEngineType.GOOGLE_WEB
)
