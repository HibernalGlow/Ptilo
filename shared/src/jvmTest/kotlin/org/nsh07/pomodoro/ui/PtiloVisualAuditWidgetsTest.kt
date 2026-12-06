package org.nsh07.pomodoro.ui

import kotlin.test.Test

/**
 * 原版 Ptilo widget 视觉基线采集。
 *
 * 复用 androidJvmMain 的 @Preview host（仅把 host 可见性由 private 调为 internal），
 * 走与整屏审计相同的 runVisualAuditCapture 通道，产出供 Venire 1:1 复刻并排对比的基线 PNG。
 */
class PtiloVisualAuditWidgetsTest {

    @Test
    fun captureMeWidgetBoardScreenshots() {
        runVisualAuditCapture(VisualAuditViewports.DESKTOP_1280x840, "desktop", "80_widgets_me_desktop_dark") {
            MeWidgetsPreviewHost(dark = true, windowTier = PtiloWindowTier.DESKTOP)
        }
        runVisualAuditCapture(VisualAuditViewports.DESKTOP_1280x840, "desktop", "81_widgets_me_desktop_light") {
            MeWidgetsPreviewHost(dark = false, windowTier = PtiloWindowTier.DESKTOP)
        }
        runVisualAuditCapture(VisualAuditViewports.MOBILE_400x890, "mobile", "82_widgets_me_phone_light") {
            MeWidgetsPreviewHost(dark = false, windowTier = PtiloWindowTier.PHONE)
        }
    }

    @Test
    fun captureUnifiedWidgetScreenshots() {
        runVisualAuditCapture(VisualAuditViewports.DESKTOP_1280x840, "desktop", "83_widgets_discover_artists_desktop_dark") {
            UnifiedWidgetsPreviewHost(dark = true, tier = PtiloWindowTier.DESKTOP)
        }
        runVisualAuditCapture(VisualAuditViewports.MOBILE_400x890, "mobile", "84_widgets_discover_artists_phone_light") {
            UnifiedWidgetsPreviewHost(dark = false, tier = PtiloWindowTier.PHONE)
        }
        runVisualAuditCapture(VisualAuditViewports.MOBILE_360x800, "mobile-360", "85_widgets_artists_narrow_phone_editing") {
            UnifiedWidgetsPreviewHost(dark = true, tier = PtiloWindowTier.PHONE, editing = true)
        }
    }

    @Test
    fun captureFavoriteTagsWidgetScreenshots() {
        val tags = listOf("夜空", "オリジナル", "具有较长名字的标签示例用于窄屏预览", "星光", "Blue Sky", "插画")
        runVisualAuditCapture(VisualAuditViewports.MOBILE_360x800, "mobile-360", "86_widgets_favorite_tags_narrow_reading") {
            FavoriteTagsPreview(dark = false, tags = tags)
        }
        runVisualAuditCapture(VisualAuditViewports.MOBILE_360x800, "mobile-360", "87_widgets_favorite_tags_official_only") {
            FavoriteTagsPreview(dark = true, tags = emptyList())
        }
        runVisualAuditCapture(VisualAuditViewports.MOBILE_360x800, "mobile-360", "88_widgets_favorite_tags_narrow_multi_select") {
            FavoriteTagsPreview(dark = true, tags = tags, selected = tags.take(2))
        }
        runVisualAuditCapture(VisualAuditViewports.MOBILE_360x800, "mobile-360", "89_widgets_favorite_tags_phone_editing") {
            FavoriteTagsPreview(dark = false, editing = true, tags = tags)
        }
    }

    @Test
    fun captureSearchWidgetScreenshots() {
        runVisualAuditCapture(VisualAuditViewports.DESKTOP_1280x840, "desktop", "90_widgets_search_desktop_dark") {
            SearchWidgetsPreviewHost(dark = true, tier = PtiloWindowTier.DESKTOP)
        }
        runVisualAuditCapture(VisualAuditViewports.MOBILE_400x890, "mobile", "91_widgets_search_phone_light") {
            SearchWidgetsPreviewHost(dark = false, tier = PtiloWindowTier.PHONE)
        }
        runVisualAuditCapture(VisualAuditViewports.MOBILE_360x800, "mobile-360", "92_widgets_search_narrow_phone_reading") {
            SearchWidgetsPreviewHost(dark = false, tier = PtiloWindowTier.PHONE, editing = false)
        }
        runVisualAuditCapture(VisualAuditViewports.MOBILE_360x800, "mobile-360", "93_widgets_search_narrow_phone_editing") {
            SearchWidgetsPreviewHost(dark = true, tier = PtiloWindowTier.PHONE, editing = true)
        }
        runVisualAuditCapture(VisualAuditViewports.MOBILE_400x890, "mobile", "94_widgets_search_phone_dark") {
            SearchWidgetsPreviewHost(dark = true, tier = PtiloWindowTier.PHONE)
        }
    }
}
