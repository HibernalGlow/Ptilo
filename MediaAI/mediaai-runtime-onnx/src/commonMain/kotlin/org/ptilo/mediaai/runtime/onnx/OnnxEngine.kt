package org.ptilo.mediaai.runtime.onnx

import java.io.File

class OnnxTensorData(
    val shape: LongArray,
    val floatData: FloatArray? = null,
    val longData: LongArray? = null
)

interface OnnxSessionHandle : AutoCloseable {
    val inputNames: List<String>
    val outputNames: List<String>
    fun run(inputs: Map<String, OnnxTensorData>): Map<String, OnnxTensorData>
}

interface OnnxEngine {
    fun loadSession(modelFile: File, numThreads: Int = 4): OnnxSessionHandle
}

expect object OnnxEngineProvider {
    fun getEngine(): OnnxEngine
}
