package org.ptilo.mediaai.runtime.onnx

import kotlinx.coroutines.ensureActive
import org.ptilo.mediaai.core.image.MediaImageBuffer
import java.text.Normalizer
import kotlin.coroutines.coroutineContext
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln

data class MangaOcrResult(
    val text: String,
    val confidence: Float
)

/**
 * Manga-OCR ONNX 推理器（对齐上游 Pixiv-Shaft `MangaOcrRecognizer` 与 `kha-white/manga-ocr` 训练分布）：
 * - 图像预处理：双线性插值缩放至 `imageSize x imageSize`，并转为 BT.601 灰度扩展三通道（匹配 `PIL.convert('L').convert('RGB')`）
 * - 解码清洗：过滤 `bos/eos/pad` 及 `[CLS]/[SEP]/[PAD]/[UNK]/[MASK]` 等特殊 token，剥离 WordPiece `##` / SentencePiece `▁` 前缀并执行 NFKC 归一化
 * - 置信度：计算有效输出 token 的几何平均 softmax 概率 `exp(avg logP)`
 */
class MangaOcrRunner(
    private val encoderSession: OnnxSessionHandle,
    private val decoderSession: OnnxSessionHandle,
    private val vocab: List<String>,
    private val imageSize: Int = 224,
    private val imageMean: FloatArray = floatArrayOf(0.5f, 0.5f, 0.5f),
    private val imageStd: FloatArray = floatArrayOf(0.5f, 0.5f, 0.5f),
    private val bosTokenId: Int = 2,
    private val eosTokenId: Int = 3,
    private val padTokenId: Int = 0,
    private val maxTokens: Int = 300
) {
    suspend fun recognize(crop: MediaImageBuffer): MangaOcrResult {
        coroutineContext.ensureActive()

        val inputFloats = preprocessImage(crop)
        val encoderInputName = encoderSession.inputNames.firstOrNull() ?: "pixel_values"
        val encoderOutputs = encoderSession.run(
            mapOf(
                encoderInputName to OnnxTensorData(
                    shape = longArrayOf(1, 3, imageSize.toLong(), imageSize.toLong()),
                    floatData = inputFloats
                )
            )
        )

        val encoderHiddenState = encoderOutputs.values.firstOrNull()
            ?: throw IllegalStateException("Encoder returned no outputs")

        val generatedTokens = mutableListOf(bosTokenId)
        val decodedTokens = mutableListOf<Int>()
        var totalLogProb = 0.0
        var counted = 0

        val inputIdsName = decoderSession.inputNames.firstOrNull { it.contains("input_ids", ignoreCase = true) }
            ?: decoderSession.inputNames.first()
        val hiddenStateName = decoderSession.inputNames.firstOrNull { it.contains("encoder", ignoreCase = true) }
            ?: decoderSession.inputNames.getOrNull(1) ?: "encoder_hidden_states"

        for (step in 0 until maxTokens) {
            coroutineContext.ensureActive()
            val inputIds = LongArray(generatedTokens.size) { generatedTokens[it].toLong() }

            val decoderOutputs = decoderSession.run(
                mapOf(
                    inputIdsName to OnnxTensorData(
                        shape = longArrayOf(1, generatedTokens.size.toLong()),
                        longData = inputIds
                    ),
                    hiddenStateName to encoderHiddenState
                )
            )
            val logits = decoderOutputs.values.firstOrNull()?.floatData ?: break

            val vocabSize = vocab.size
            val lastTokenLogitsOffset = (generatedTokens.size - 1) * vocabSize
            if (lastTokenLogitsOffset + vocabSize > logits.size) break

            var maxLogit = Float.NEGATIVE_INFINITY
            var bestTokenId = 0
            for (v in 0 until vocabSize) {
                val logit = logits[lastTokenLogitsOffset + v]
                if (logit > maxLogit) {
                    maxLogit = logit
                    bestTokenId = v
                }
            }

            if (bestTokenId == eosTokenId) {
                break
            }

            var shiftedSum = 0.0
            for (v in 0 until vocabSize) {
                shiftedSum += exp((logits[lastTokenLogitsOffset + v] - maxLogit).toDouble())
            }
            val logProb = -ln(shiftedSum.coerceAtLeast(1e-12))

            generatedTokens.add(bestTokenId)
            decodedTokens.add(bestTokenId)
            totalLogProb += logProb
            counted++
        }

        val recognizedText = decodeTokenIds(decodedTokens, vocab, bosTokenId, eosTokenId, padTokenId)
        val avgConfidence = if (counted == 0) 0f else exp(totalLogProb / counted).toFloat()
        return MangaOcrResult(recognizedText, avgConfidence)
    }

    private fun preprocessImage(crop: MediaImageBuffer): FloatArray {
        val planeSize = imageSize * imageSize
        val inputFloats = FloatArray(3 * planeSize)
        val srcW = crop.width.coerceAtLeast(1)
        val srcH = crop.height.coerceAtLeast(1)

        val lumaPlane = FloatArray(planeSize)
        for (y in 0 until imageSize) {
            val fy = if (imageSize > 1 && srcH > 1) {
                ((y + 0.5f) * srcH / imageSize - 0.5f).coerceIn(0f, (srcH - 1).toFloat())
            } else 0f
            val y0 = floor(fy).toInt().coerceIn(0, srcH - 1)
            val y1 = (y0 + 1).coerceAtMost(srcH - 1)
            val wy = fy - y0

            for (x in 0 until imageSize) {
                val fx = if (imageSize > 1 && srcW > 1) {
                    ((x + 0.5f) * srcW / imageSize - 0.5f).coerceIn(0f, (srcW - 1).toFloat())
                } else 0f
                val x0 = floor(fx).toInt().coerceIn(0, srcW - 1)
                val x1 = (x0 + 1).coerceAtMost(srcW - 1)
                val wx = fx - x0

                val p00 = crop.getPixel(x0, y0)
                val p10 = crop.getPixel(x1, y0)
                val p01 = crop.getPixel(x0, y1)
                val p11 = crop.getPixel(x1, y1)

                val l00 = 0.299f * p00.r + 0.587f * p00.g + 0.114f * p00.b
                val l10 = 0.299f * p10.r + 0.587f * p10.g + 0.114f * p10.b
                val l01 = 0.299f * p01.r + 0.587f * p01.g + 0.114f * p01.b
                val l11 = 0.299f * p11.r + 0.587f * p11.g + 0.114f * p11.b

                val top = l00 + (l10 - l00) * wx
                val bottom = l01 + (l11 - l01) * wx
                lumaPlane[y * imageSize + x] = (top + (bottom - top) * wy) / 255.0f
            }
        }

        val rOffset = 0
        val gOffset = planeSize
        val bOffset = 2 * planeSize
        for (i in 0 until planeSize) {
            val luma = lumaPlane[i]
            inputFloats[rOffset + i] = (luma - imageMean[0]) / imageStd[0]
            inputFloats[gOffset + i] = (luma - imageMean[1]) / imageStd[1]
            inputFloats[bOffset + i] = (luma - imageMean[2]) / imageStd[2]
        }
        return inputFloats
    }

    companion object {
        private val SPECIAL_TOKENS = setOf(
            "[CLS]", "[SEP]", "[PAD]", "[UNK]", "[MASK]",
            "<s>", "</s>", "<pad>", "<unk>"
        )

        /**
         * 清洗并解码 Manga-OCR 输出 token 序列，彻底去除 `[CLS]` 等特殊标记并执行 NFKC 归一化。
         */
        fun decodeTokenIds(
            tokenIds: List<Int>,
            vocab: List<String>,
            bosTokenId: Int = 2,
            eosTokenId: Int = 3,
            padTokenId: Int = 0
        ): String {
            val specialIds = setOf(bosTokenId, eosTokenId, padTokenId)
            val sb = StringBuilder()
            for (tokenId in tokenIds) {
                if (tokenId in specialIds) continue
                if (tokenId !in vocab.indices) continue
                val rawToken = vocab[tokenId]
                if (rawToken in SPECIAL_TOKENS) continue
                val cleaned = when {
                    rawToken.startsWith("##") -> rawToken.substring(2)
                    rawToken.startsWith("▁") -> rawToken.substring(1)
                    else -> rawToken
                }
                sb.append(cleaned)
            }
            val normalized = Normalizer.normalize(sb.toString(), Normalizer.Form.NFKC)
            return normalized.replace(" ", "").trim()
        }
    }
}
