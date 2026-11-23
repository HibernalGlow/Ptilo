package org.ptilo.mediaai.runtime.onnx

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer

class AndroidOrtSessionHandle(
    private val env: OrtEnvironment,
    private val session: OrtSession
) : OnnxSessionHandle {
    override val inputNames: List<String>
        get() = session.inputNames.toList()

    override val outputNames: List<String>
        get() = session.outputNames.toList()

    override fun run(inputs: Map<String, OnnxTensorData>): Map<String, OnnxTensorData> {
        val ortInputs = mutableMapOf<String, OnnxTensor>()
        try {
            for ((name, data) in inputs) {
                val tensor = if (data.floatData != null) {
                    val fb = FloatBuffer.wrap(data.floatData)
                    OnnxTensor.createTensor(env, fb, data.shape)
                } else if (data.longData != null) {
                    val lb = LongBuffer.wrap(data.longData)
                    OnnxTensor.createTensor(env, lb, data.shape)
                } else {
                    throw IllegalArgumentException("OnnxTensorData has neither float nor long data")
                }
                ortInputs[name] = tensor
            }

            val results = session.run(ortInputs)
            val resultMap = mutableMapOf<String, OnnxTensorData>()
            for (outName in outputNames) {
                val tensorOpt = results.get(outName)
                if (tensorOpt.isPresent) {
                    val tensor = tensorOpt.get() as OnnxTensor
                    val shape = tensor.info.shape
                    val fb = tensor.floatBuffer
                    val floats = FloatArray(fb.remaining())
                    fb.get(floats)
                    resultMap[outName] = OnnxTensorData(shape, floatData = floats)
                }
            }
            return resultMap
        } finally {
            for (t in ortInputs.values) {
                t.close()
            }
        }
    }

    override fun close() {
        session.close()
    }
}

class AndroidOnnxEngine : OnnxEngine {
    private val env: OrtEnvironment = OrtEnvironment.getEnvironment()

    override fun loadSession(modelFile: File, numThreads: Int): OnnxSessionHandle {
        val opts = OrtSession.SessionOptions().apply {
            setIntraOpNumThreads(numThreads)
        }
        val session = env.createSession(modelFile.absolutePath, opts)
        return AndroidOrtSessionHandle(env, session)
    }
}

actual object OnnxEngineProvider {
    private val instance by lazy { AndroidOnnxEngine() }
    actual fun getEngine(): OnnxEngine = instance
}
