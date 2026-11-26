package org.ptilo.mediaai.models

import kotlinx.serialization.Serializable

@Serializable
enum class ModelFormat {
    ONNX,
    NCNN,
    GGUF
}

@Serializable
enum class ModelPrecision {
    FP32,
    FP16,
    INT8,
    Q4_K_M
}

interface DownloadableModel {
    val id: String
    val displayName: String
    val description: String
    val format: ModelFormat
    val assetDir: String
    val modelFiles: List<String>
    val sizeLabel: String
    val downloadUrl: String?
    val downloadFileUrls: Map<String, String>
        get() = emptyMap()
    val bundledInApk: Boolean

    val isDownloadable: Boolean
        get() = !downloadUrl.isNullOrBlank() || downloadFileUrls.isNotEmpty()
}

@Serializable
data class ModelArtifact(
    override val id: String,
    override val displayName: String,
    override val description: String,
    override val format: ModelFormat,
    override val assetDir: String,
    override val modelFiles: List<String>,
    override val sizeLabel: String,
    override val downloadUrl: String? = null,
    override val downloadFileUrls: Map<String, String> = emptyMap(),
    override val bundledInApk: Boolean = false,
    val precision: ModelPrecision = ModelPrecision.FP32,
    val expectedSha256: Map<String, String> = emptyMap(),
    val minVramMb: Long = 0L
) : DownloadableModel
