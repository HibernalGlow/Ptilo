package org.ptilo.mediaai.runtime.llama

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LlamaModelConfig(
    val modelFile: File,
    val mmprojFile: File? = null,
    val contextLength: Int = 2048,
    val threads: Int = 4,
    val gpuLayers: Int = 32,
    val temperature: Float = 0f,
    val enableThinking: Boolean = false
)

interface LlamaLocalEngine : AutoCloseable {
    suspend fun generate(
        prompt: String,
        maxTokens: Int = 512,
        onToken: (String) -> Unit = {}
    ): String
}

class LlamaLocalTranslator(
    private val engine: LlamaLocalEngine? = null
) {
    suspend fun translateJapaneseToChinese(
        japaneseText: String,
        targetLangLabel: String = "简体中文",
        glossary: Map<String, String> = emptyMap(),
        onToken: (String) -> Unit = {}
    ): String = withContext(Dispatchers.Default) {
        if (japaneseText.isBlank()) return@withContext japaneseText
        if (engine == null) {
            throw IllegalStateException("Local Llama engine is not initialized or model file not loaded")
        }

        val prompt = buildIndexTranslatePrompt(
            sourceText = japaneseText.trim(),
            targetLangLabel = targetLangLabel,
            glossary = glossary
        )

        engine.generate(prompt, maxTokens = 512, onToken = onToken)
    }

    companion object {
        /**
         * 构造对齐 Bilibili `Index-Translate` 官方 `instTrans` 规范的 ChatML 提示词（默认关闭思考模式）。
         */
        fun buildIndexTranslatePrompt(
            sourceText: String,
            targetLangLabel: String = "简体中文",
            glossary: Map<String, String> = emptyMap()
        ): String = buildString {
            append("<|im_start|>user\n")
            if (glossary.isEmpty()) {
                append("请将以下文本翻译为").append(targetLangLabel).append("，直接输出翻译结果，不要进行任何解释。\n\n")
                append(sourceText)
            } else {
                append("请将以下文本翻译为").append(targetLangLabel).append("，并且严格遵循所有约束要求，直接输出翻译结果，不要进行任何解释。\n")
                append("【源文】\n").append(sourceText).append("\n")
                append("1. 【硬性要求】严格遵循以下术语对照表：")
                append(glossary.entries.joinToString(", ") { (k, v) -> "$k:$v" })
            }
            append("<|im_end|>\n<|im_start|>assistant\n<think>\n\n</think>\n\n")
        }
    }
}
