package org.nsh07.pomodoro.ui

/**
 * AI 增强处理类型
 */
enum class PtiloAiEnhanceType(val title: String, val subtitle: String) {
    SUPER_RESOLUTION("超分辨率放大", "2x/4x 神经画质放大与动漫降噪"),
    MANGA_TRANSLATION("漫画汉化翻译", "OCR 文字气泡消除与智能排版"),
    SMART_CUTOUT("AI 智能抠图", "动漫角色前景提取与透明羽化")
}

/**
 * 超分模型类型
 */
enum class PtiloSrModel(val displayName: String, val description: String) {
    REAL_ESRGAN_ANIME("Real-ESRGAN Anime6B", "针对日系动漫二次元线稿与上色最佳优化"),
    REAL_ESRGAN_GENERAL("Real-ESRGAN General", "通用照片与插画精细超分辨率"),
    WAIFU2X_CUNET("Waifu2x CUnet", "经典 Waifu2x 降噪与双三次边缘增强"),
    RIFE_INTERPOLATION("RIFE 60fps 动图补帧", "针对 Ugoira 动图智能插帧平滑")
}

/**
 * 智能抠图模型类型
 */
enum class PtiloCutoutModel(val displayName: String, val description: String, val sizeLabel: String) {
    U2NETP("U2Net-P 快速", "轻量通用前景抠图，推理速度快", "4MB"),
    ISNET_ANIME("ISNet-Anime 动漫精抠", "二次元角色专用，发丝与边缘更精细（按需下载）", "84MB")
}

/**
 * 漫画汉化目标语言
 */
enum class PtiloMangaTargetLang(val displayName: String) {
    ZH_CN("简体中文 (Simplified Chinese)"),
    ZH_TW("繁体中文 (Traditional Chinese)"),
    EN("英语 (English)")
}
