package org.ptilo.core.domain

data class AppearanceSettings(
    val legacyShaftAppLanguage: String = "",
    val appTheme: String = "auto",
    val seedColorArgb: Long = 0xFF6B5CE7L,
    val blackTheme: Boolean = false,
    val themePaletteStyle: ThemePaletteStyle = ThemePaletteStyle.TONAL_SPOT,
    val themeContrastLevel: Float = 0.0f,
    val activeThemePresetId: String = "preset_lavender",
    val themePresets: List<ThemePreset> = emptyList(),
    val appLanguage: String = "zh",
    val shapeRandomTrigger: ShapeRandomTrigger = ShapeRandomTrigger.ON_LAUNCH,
    val shapeRandomIntervalSeconds: Int = 30,
    val shapeMorphEnabled: Boolean = true,
    val shapeFixedHeroPreset: String = "COOKIE_12_SIDED",
    val shapeApplyAvatars: Boolean = true,
    val shapeApplyHero: Boolean = true,
    val shapeApplyEmptyStates: Boolean = true,
    val shapeApplyBadges: Boolean = true,
    val shapeApplyMediaAccents: Boolean = true,
    val reducedMotion: Boolean = false,
)
