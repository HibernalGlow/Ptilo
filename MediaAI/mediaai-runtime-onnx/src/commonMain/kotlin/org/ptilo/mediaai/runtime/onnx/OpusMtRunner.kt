package org.ptilo.mediaai.runtime.onnx

import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.ptilo.mediaai.models.TranslationModel
import org.ptilo.mediaai.models.download.ModelDownloadManager
import java.io.File
import kotlin.coroutines.coroutineContext

data class OpusMtConfig(
    val padTokenId: Int = 65000,
    val eosTokenId: Int = 0,
    val unkTokenId: Int = 1,
    val decoderStartTokenId: Int = 65000,
    val maxLength: Int = 256
)

/**
 * Helsinki-NLP Opus-MT（MarianMT Encoder-Decoder）端侧 ONNX 推理器：
 * - 兼容 Shaft 发布的 `opus-mt-ja-zh-int8.zip` 目录结构（`model_config.json`、`encoder_model_quantized.onnx`、`decoder_model_quantized.onnx`、`source_vocab.json`、`target_vocab.json`）
 * - 支持 SentencePiece `▁` 贪心最长匹配分词与自回归解码，全程离线零网络依赖
 */
class OpusMtRunner(
    private val encoderSession: OnnxSessionHandle,
    private val decoderSession: OnnxSessionHandle,
    private val sourceTokenToId: Map<String, Int>,
    private val targetIdToToken: List<String>,
    private val config: OpusMtConfig = OpusMtConfig()
) {
    private val maxSourceTokenLength: Int = sourceTokenToId.keys.maxOfOrNull { it.length }?.coerceAtMost(32) ?: 16

    suspend fun translate(text: String): String {
        coroutineContext.ensureActive()
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return trimmed

        val sourceIds = tokenize(trimmed)
        if (sourceIds.isEmpty()) return trimmed

        val seqLen = sourceIds.size.toLong()
        val attentionMask = LongArray(sourceIds.size) { 1L }

        val encInputs = mutableMapOf<String, OnnxTensorData>()
        val encInputIdsName = encoderSession.inputNames.firstOrNull { it.contains("input_ids", ignoreCase = true) }
            ?: encoderSession.inputNames.first()
        encInputs[encInputIdsName] = OnnxTensorData(
            shape = longArrayOf(1, seqLen),
            longData = sourceIds
        )
        encoderSession.inputNames.firstOrNull { it.contains("attention_mask", ignoreCase = true) }?.let { maskName ->
            encInputs[maskName] = OnnxTensorData(
                shape = longArrayOf(1, seqLen),
                longData = attentionMask
            )
        }

        val encOutputs = encoderSession.run(encInputs)
        val encoderHiddenStates = encOutputs.values.firstOrNull()
            ?: throw IllegalStateException("Opus-MT encoder returned no outputs")

        val decInputIdsName = decoderSession.inputNames.firstOrNull { it.contains("input_ids", ignoreCase = true) }
            ?: decoderSession.inputNames.first()
        val decHiddenName = decoderSession.inputNames.firstOrNull { it.contains("encoder_hidden", ignoreCase = true) }
            ?: decoderSession.inputNames.firstOrNull { it.contains("encoder", ignoreCase = true) && !it.contains("mask", ignoreCase = true) }
            ?: decoderSession.inputNames.getOrNull(1)
            ?: "encoder_hidden_states"
        val decEncMaskName = decoderSession.inputNames.firstOrNull { it.contains("encoder_attention_mask", ignoreCase = true) }
            ?: decoderSession.inputNames.firstOrNull { it.contains("attention_mask", ignoreCase = true) }

        val generatedIds = mutableListOf(config.decoderStartTokenId)
        val outputTokenIds = mutableListOf<Int>()
        val vocabSize = targetIdToToken.size

        val maxSteps = config.maxLength.coerceAtLeast(16)
        for (step in 0 until maxSteps) {
            coroutineContext.ensureActive()
            val decIds = LongArray(generatedIds.size) { generatedIds[it].toLong() }
            val decInputs = mutableMapOf<String, OnnxTensorData>(
                decInputIdsName to OnnxTensorData(
                    shape = longArrayOf(1, generatedIds.size.toLong()),
                    longData = decIds
                ),
                decHiddenName to encoderHiddenStates
            )
            if (decEncMaskName != null) {
                decInputs[decEncMaskName] = OnnxTensorData(
                    shape = longArrayOf(1, seqLen),
                    longData = attentionMask
                )
            }

            val decOutputs = decoderSession.run(decInputs)
            val logits = decOutputs.values.firstOrNull()?.floatData ?: break
            val offset = (generatedIds.size - 1) * vocabSize
            if (offset + vocabSize > logits.size) break

            var maxLogit = Float.NEGATIVE_INFINITY
            var bestId = config.eosTokenId
            for (v in 0 until vocabSize) {
                val score = logits[offset + v]
                if (score > maxLogit) {
                    maxLogit = score
                    bestId = v
                }
            }

            if (bestId == config.eosTokenId) break
            generatedIds.add(bestId)
            outputTokenIds.add(bestId)
        }

        return decodeTargetIds(outputTokenIds, targetIdToToken, config).ifBlank { trimmed }
    }

    suspend fun translateBatch(texts: List<String>): List<String> = texts.map { text ->
        coroutineContext.ensureActive()
        if (text.isBlank()) text else translate(text)
    }

    internal fun tokenize(text: String): LongArray {
        val prepared = "▁" + text.trim().replace(Regex("\\s+"), "▁")
        val ids = ArrayList<Long>(prepared.length + 1)
        var pos = 0
        while (pos < prepared.length) {
            var matchedId: Int? = null
            var matchedLen = 0
            val maxEnd = (pos + maxSourceTokenLength).coerceAtMost(prepared.length)
            for (end in maxEnd downTo pos + 1) {
                val piece = prepared.substring(pos, end)
                val id = sourceTokenToId[piece]
                if (id != null) {
                    matchedId = id
                    matchedLen = end - pos
                    break
                }
            }
            if (matchedId != null) {
                ids.add(matchedId.toLong())
                pos += matchedLen
            } else {
                val ch = prepared.substring(pos, pos + 1)
                ids.add((sourceTokenToId[ch] ?: config.unkTokenId).toLong())
                pos += 1
            }
        }
        ids.add(config.eosTokenId.toLong())
        return ids.toLongArray()
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val SPECIAL_TOKENS = setOf("<pad>", "</s>", "<s>", "<unk>", "[PAD]", "[CLS]", "[SEP]", "[UNK]")

        fun parseConfig(configFile: File): OpusMtConfig {
            if (!configFile.exists()) return OpusMtConfig()
            val obj = runCatching { json.parseToJsonElement(configFile.readText()) as? JsonObject }.getOrNull()
                ?: return OpusMtConfig()
            val padId = obj["pad_token_id"]?.jsonPrimitive?.intOrNull ?: 65000
            val eosId = obj["eos_token_id"]?.jsonPrimitive?.intOrNull ?: 0
            val unkId = obj["unk_token_id"]?.jsonPrimitive?.intOrNull ?: 1
            val decoderStartId = obj["decoder_start_token_id"]?.jsonPrimitive?.intOrNull ?: padId
            val maxLen = obj["max_length"]?.jsonPrimitive?.intOrNull ?: 256
            return OpusMtConfig(
                padTokenId = padId,
                eosTokenId = eosId,
                unkTokenId = unkId,
                decoderStartTokenId = decoderStartId,
                maxLength = maxLen
            )
        }

        fun parseTokenToIdMap(vocabFile: File): Map<String, Int> {
            val el = json.parseToJsonElement(vocabFile.readText())
            return when (el) {
                is JsonObject -> buildMap(el.size) {
                    for ((token, value) in el) {
                        value.jsonPrimitive.intOrNull?.let { id -> put(token, id) }
                    }
                }
                is JsonArray -> buildMap(el.size) {
                    el.forEachIndexed { idx, item ->
                        put(item.jsonPrimitive.content, idx)
                    }
                }
                else -> emptyMap()
            }
        }

        fun parseIdToTokenList(vocabFile: File): List<String> {
            val el = json.parseToJsonElement(vocabFile.readText())
            return when (el) {
                is JsonArray -> el.map { it.jsonPrimitive.content }
                is JsonObject -> {
                    val pairs = el.entries.mapNotNull { (k, v) ->
                        v.jsonPrimitive.intOrNull?.let { id -> id to k }
                    }
                    val maxId = pairs.maxOfOrNull { it.first } ?: -1
                    val list = MutableList(maxId + 1) { "" }
                    for ((id, token) in pairs) {
                        if (id in list.indices) list[id] = token
                    }
                    list
                }
                else -> emptyList()
            }
        }

        fun decodeTargetIds(
            tokenIds: List<Int>,
            targetIdToToken: List<String>,
            config: OpusMtConfig = OpusMtConfig()
        ): String {
            val specialIds = setOf(config.padTokenId, config.eosTokenId, config.decoderStartTokenId)
            val sb = StringBuilder()
            for (id in tokenIds) {
                if (id in specialIds) continue
                if (id !in targetIdToToken.indices) continue
                val token = targetIdToToken[id]
                if (token.isEmpty() || token in SPECIAL_TOKENS) continue
                if (token.startsWith(">>") && token.endsWith("<<")) continue
                sb.append(token)
            }
            return sb.toString()
                .replace("▁", " ")
                .replace(Regex("\\s+"), " ")
                .trim()
        }
    }
}

/**
 * 进程级 Opus-MT 轻量常驻会话缓存：按 `modelBaseDir` 懒加载并复用 ONNX Session，避免详情页每次翻译重复加载 87MB 权重。
 */
object OpusMtSessionCache {
    private val mutex = Mutex()
    private var loadedDirPath: String? = null
    private var encoderSession: OnnxSessionHandle? = null
    private var decoderSession: OnnxSessionHandle? = null
    private var runner: OpusMtRunner? = null

    suspend fun getOrLoad(
        modelBaseDir: File,
        model: TranslationModel = TranslationModel.OPUS_MT_JA_ZH,
        engine: OnnxEngine = OnnxEngineProvider.getEngine()
    ): OpusMtRunner = mutex.withLock {
        val dir = ModelDownloadManager.getModelDir(modelBaseDir, model)
        if (!ModelDownloadManager.isModelReady(modelBaseDir, model)) {
            throw IllegalStateException("未安装离线翻译模型 ${model.displayName}（${model.sizeLabel}），请先在「设置 → 翻译与 AI」下载")
        }
        val canonicalPath = dir.canonicalPath
        if (runner != null && loadedDirPath == canonicalPath) {
            return@withLock runner!!
        }
        releaseLocked()

        val config = OpusMtRunner.parseConfig(File(dir, "model_config.json"))
        val sourceMap = OpusMtRunner.parseTokenToIdMap(File(dir, "source_vocab.json"))
        val targetList = OpusMtRunner.parseIdToTokenList(File(dir, "target_vocab.json"))
        val enc = engine.loadSession(File(dir, "encoder_model_quantized.onnx"))
        val dec = engine.loadSession(File(dir, "decoder_model_quantized.onnx"))
        encoderSession = enc
        decoderSession = dec
        loadedDirPath = canonicalPath
        val created = OpusMtRunner(enc, dec, sourceMap, targetList, config)
        runner = created
        created
    }

    suspend fun release() = mutex.withLock {
        releaseLocked()
    }

    private fun releaseLocked() {
        encoderSession?.close()
        decoderSession?.close()
        encoderSession = null
        decoderSession = null
        runner = null
        loadedDirPath = null
    }
}
