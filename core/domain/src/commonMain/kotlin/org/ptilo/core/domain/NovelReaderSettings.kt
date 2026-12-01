package org.ptilo.core.domain

data class NovelReaderSettings(
    val showNovelCardTags: Boolean = true,
    val showNovelCardTagTranslations: Boolean = false,
    val collapseNovelCardTags: Boolean = true,
    val novelListDirectToReader: Boolean = false,
    val novelFilterMinTextLength: Int = 0,
    val novelFilterMaxTextLength: Int = 0,
    val novelFilterMaxTagNameLength: Int = 0,
    val novelHolderColor: Int = 0,
    val novelHolderTextColor: Int = 0,
    val novelHolderTextSize: Int = 16,
    val novelFontSize: Int = 18,
    val novelLineSpacing: Float = 1.6f,
    val defaultNovelExportFormat: String = "",
)

data class TranslationSettings(
    val aiTranslateEnabled: Boolean = false,
    val aiTranslateApiKey: String = "",
    val translateEngine: TranslateEngineType = TranslateEngineType.GOOGLE_WEB,
    val translateTargetLang: String = "zh-CN",
    val translateDisplayStyle: TranslateDisplayStyle = TranslateDisplayStyle.REPLACE,
    val aiTranslateBaseUrl: String = "https://api.openai.com/v1",
    val aiTranslateModel: String = "gpt-4o-mini",
)
