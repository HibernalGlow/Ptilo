package org.ptilo.mediaai.runtime.onnx

import kotlinx.coroutines.ensureActive
import org.ptilo.mediaai.core.image.MediaImageBuffer
import kotlin.coroutines.coroutineContext

data class MangaOcrResult(
    val text: String,
    val confidence: Float
)

class MangaOcrRunner(
    private val encoderSession: OnnxSessionHandle,
    private val decoderSession: OnnxSessionHandle,
    private val vocab: List<String>,
    private val imageSize: Int = 384,
    private val imageMean: FloatArray = floatArrayOf(0.485f, 0.456f, 0.406f),
    private val imageStd: FloatArray = floatArrayOf(0.229f, 0.224f, 0.225f),
    private val bosTokenId: Int = 1,
    private val eosTokenId: Int = 2,
    private val maxTokens: Int = 120
) {
    suspend fun recognize(crop: MediaImageBuffer): MangaOcrResult {
        coroutineContext.ensureActive()

        val inputFloats = FloatArray(1 * 3 * imageSize * imageSize)
        val rOffset = 0
        val gOffset = imageSize * imageSize
        val bOffset = 2 * imageSize * imageSize

        val scaleX = crop.width.toFloat() / imageSize
        val scaleY = crop.height.toFloat() / imageSize

        for (y in 0 until imageSize) {
            val srcY = (y * scaleY).toInt().coerceIn(0, crop.height - 1)
            for (x in 0 until imageSize) {
                val srcX = (x * scaleX).toInt().coerceIn(0, crop.width - 1)
                val pixel = crop.getPixel(srcX, srcY)
                val idx = y * imageSize + x

                val rNorm = (pixel.r / 255.0f - imageMean[0]) / imageStd[0]
                val gNorm = (pixel.g / 255.0f - imageMean[1]) / imageStd[1]
                val bNorm = (pixel.b / 255.0f - imageMean[2]) / imageStd[2]

                inputFloats[rOffset + idx] = rNorm
                inputFloats[gOffset + idx] = gNorm
                inputFloats[bOffset + idx] = bNorm
            }
        }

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
        val sb = StringBuilder()
        var totalProb = 0f

        for (step in 0 until maxTokens) {
            coroutineContext.ensureActive()
            val inputIds = LongArray(generatedTokens.size) { generatedTokens[it].toLong() }

            val decoderInputs = mutableMapOf<String, OnnxTensorData>()
            val inputIdsName = decoderSession.inputNames.firstOrNull { it.contains("input_ids", ignoreCase = true) }
                ?: decoderSession.inputNames.first()
            decoderInputs[inputIdsName] = OnnxTensorData(
                shape = longArrayOf(1, generatedTokens.size.toLong()),
                longData = inputIds
            )

            val hiddenStateName = decoderSession.inputNames.firstOrNull { it.contains("encoder", ignoreCase = true) }
                ?: decoderSession.inputNames.getOrNull(1) ?: "encoder_hidden_states"
            decoderInputs[hiddenStateName] = encoderHiddenState

            val decoderOutputs = decoderSession.run(decoderInputs)
            val logits = decoderOutputs.values.firstOrNull()?.floatData
                ?: break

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

            generatedTokens.add(bestTokenId)
            if (bestTokenId in vocab.indices) {
                sb.append(vocab[bestTokenId])
            }
            totalProb += 1.0f
        }

        val recognizedText = sb.toString().replace(" ", "").trim()
        val avgConfidence = if (generatedTokens.size > 1) 0.95f else 0.5f
        return MangaOcrResult(recognizedText, avgConfidence)
    }
}
