package org.ptilo.mediaai.models

enum class UpscaleModel(
    override val id: String,
    override val displayName: String,
    override val description: String,
    val executableName: String,
    override val assetDir: String,
    val extractDir: String,
    override val modelFiles: List<String>,
    val extraArgs: List<String>,
    override val format: ModelFormat = ModelFormat.NCNN,
    override val sizeLabel: String = "4MB",
    override val downloadUrl: String? = null,
    override val bundledInApk: Boolean = true
) : DownloadableModel {
    REAL_ESRGAN(
        id = "realesrgan_anime",
        displayName = "Real-ESRGAN",
        description = "通用动漫超分，速度快",
        executableName = "librealsr_ncnn.so",
        assetDir = "Real-ESRGANv3-anime",
        extractDir = "models-Real-ESRGANv3-anime",
        modelFiles = listOf("x2.bin", "x2.param"),
        extraArgs = listOf("-s", "2")
    ),
    REAL_CUGAN(
        id = "realcugan_pro",
        displayName = "Real-CUGAN",
        description = "动漫专用，线稿更锐利",
        executableName = "librealcugan_ncnn.so",
        assetDir = "Real-CUGAN-pro",
        extractDir = "models-pro",
        modelFiles = listOf("up2x-no-denoise.bin", "up2x-no-denoise.param"),
        extraArgs = listOf("-n", "0", "-s", "2", "-c", "1")
    )
}

enum class RembgModel(
    override val id: String,
    override val displayName: String,
    override val description: String,
    val profileArg: String,
    override val assetDir: String,
    override val modelFiles: List<String>,
    override val sizeLabel: String,
    override val downloadUrl: String? = null,
    override val bundledInApk: Boolean = true,
    override val format: ModelFormat = ModelFormat.NCNN
) : DownloadableModel {
    U2NETP(
        id = "rembg_u2netp",
        displayName = "U2Net-P",
        description = "通用快速抠图，体积小",
        profileArg = "u2netp",
        assetDir = "u2netp",
        modelFiles = listOf("u2netp.param", "u2netp.bin"),
        sizeLabel = "4MB",
        bundledInApk = true
    ),
    ISNET_ANIME(
        id = "rembg_isnet_anime",
        displayName = "ISNet-Anime",
        description = "动漫角色专用，发丝精细",
        profileArg = "isnet-anime",
        assetDir = "isnet-anime",
        modelFiles = listOf("isnet-anime.param", "isnet-anime.bin"),
        sizeLabel = "84MB",
        downloadUrl = "https://github.com/CeuiLiSA/Pixiv-Shaft/releases/download/v4.5.1/isnet-anime.zip",
        bundledInApk = false
    )
}

enum class RifeModel(
    override val id: String,
    override val displayName: String,
    override val description: String,
    override val assetDir: String,
    override val modelFiles: List<String>,
    override val sizeLabel: String,
    override val downloadUrl: String? = null,
    override val bundledInApk: Boolean = false,
    override val format: ModelFormat = ModelFormat.NCNN
) : DownloadableModel {
    RIFE_V4_6(
        id = "rife_v4_6",
        displayName = "RIFE v4.6",
        description = "动图补帧专用光流模型，使帧率翻倍",
        assetDir = "rife-v4.6",
        modelFiles = listOf("flownet.param", "flownet.bin"),
        sizeLabel = "11MB",
        downloadUrl = "https://github.com/CeuiLiSA/Pixiv-Shaft/releases/download/v4.5.1/rife-v4.6.zip"
    )
}

enum class ComicTextDetectorModel(
    override val id: String,
    override val displayName: String,
    override val description: String,
    override val assetDir: String,
    override val modelFiles: List<String>,
    override val sizeLabel: String,
    override val downloadUrl: String? = null,
    override val bundledInApk: Boolean = false,
    override val format: ModelFormat = ModelFormat.ONNX
) : DownloadableModel {
    CTD_BASE(
        id = "ctd_base",
        displayName = "Comic-Text-Detector",
        description = "漫画气泡与文本框检测专用 YOLOv5+DBNet",
        assetDir = "comic-text-detector",
        modelFiles = listOf("comictextdetector.pt.onnx"),
        sizeLabel = "57MB",
        downloadUrl = "https://github.com/CeuiLiSA/Pixiv-Shaft/releases/download/v4.5.1/comic-text-detector.zip"
    )
}

enum class MangaOcrModel(
    override val id: String,
    override val displayName: String,
    override val description: String,
    override val assetDir: String,
    override val modelFiles: List<String>,
    override val sizeLabel: String,
    override val downloadUrl: String? = null,
    override val bundledInApk: Boolean = false,
    override val format: ModelFormat = ModelFormat.ONNX
) : DownloadableModel {
    MANGA_OCR_BASE(
        id = "manga_ocr_base",
        displayName = "Manga-OCR",
        description = "漫画日文专用 ViT+GPT2 OCR 识别",
        assetDir = "manga-ocr-base",
        modelFiles = listOf(
            "config.json",
            "encoder_model_quantized.onnx",
            "decoder_model_quantized.onnx",
            "vocab.json"
        ),
        sizeLabel = "91MB",
        downloadUrl = "https://github.com/CeuiLiSA/Pixiv-Shaft/releases/download/v4.5.1/manga-ocr-base-int8.zip"
    )
}

enum class TranslationModel(
    override val id: String,
    override val displayName: String,
    override val description: String,
    override val assetDir: String,
    override val modelFiles: List<String>,
    override val sizeLabel: String,
    override val downloadUrl: String? = null,
    override val bundledInApk: Boolean = false,
    override val format: ModelFormat = ModelFormat.ONNX
) : DownloadableModel {
    OPUS_MT_JA_ZH(
        id = "opus_mt_ja_zh",
        displayName = "Opus-MT ja→zh",
        description = "Helsinki-NLP 日文→中文离线翻译模型",
        assetDir = "opus-mt-ja-zh",
        modelFiles = listOf(
            "model_config.json",
            "encoder_model_quantized.onnx",
            "decoder_model_quantized.onnx",
            "source_vocab.json",
            "target_vocab.json"
        ),
        sizeLabel = "87MB",
        downloadUrl = "https://github.com/CeuiLiSA/Pixiv-Shaft/releases/download/v4.5.1/opus-mt-ja-zh-int8.zip"
    )
}
