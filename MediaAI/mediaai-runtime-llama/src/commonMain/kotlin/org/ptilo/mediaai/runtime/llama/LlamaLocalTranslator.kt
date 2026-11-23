package org.ptilo.mediaai.runtime.llama

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LlamaModelConfig(
    val modelFile: File,
    val contextLength: Int = 2048,
    val threads: Int = 4,
    val gpuLayers: Int = 32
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
        onToken: (String) -> Unit = {}
    ): String = withContext(Dispatchers.Default) {
        if (japaneseText.isBlank()) return@withContext japaneseText
        if (engine == null) {
            throw IllegalStateException("Local Llama engine is not initialized or model file not loaded")
        }

        val prompt = buildString {
            append("<|im_start|>system\n")
            append("你是一个轻小说与漫画日中翻译助手。将日文翻译为通顺地道的简体中文，不输出多余注释。<|im_end|>\n")
            append("<|im_start|>user\n")
            append(japaneseText.trim())
            append("<|im_end|>\n")
            append("<|im_start|>assistant\n")
        }

        engine.generate(prompt, maxTokens = 512, onToken = onToken)
    }
}
