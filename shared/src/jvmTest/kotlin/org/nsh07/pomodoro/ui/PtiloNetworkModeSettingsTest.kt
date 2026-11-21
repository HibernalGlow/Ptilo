package org.nsh07.pomodoro.ui

import org.ptilo.core.domain.network.PixivNetworkMode
import org.ptilo.core.domain.network.PixivNetworkTarget
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PtiloNetworkModeSettingsTest {
    @Test
    fun ech_explains_unavailable_backend_or_unsupported_target() {
        for (target in PixivNetworkTarget.entries.filterNot { it == PixivNetworkTarget.IMAGE }) {
            val unavailable = networkModeUnavailableReason(target, PixivNetworkMode.ENHANCED, enhancedAvailable = false)
            assertContains(assertNotNull(unavailable), "ECH 后端")
            assertNull(networkModeUnavailableReason(target, PixivNetworkMode.ENHANCED, enhancedAvailable = true))
        }
        val unavailable = networkModeUnavailableReason(PixivNetworkTarget.IMAGE, PixivNetworkMode.ENHANCED, enhancedAvailable = false)
        assertContains(assertNotNull(unavailable), "此请求暂不支持")
    }

    @Test
    fun only_images_disable_quic_in_the_picker() {
        for (target in PixivNetworkTarget.entries) {
            val unavailable = networkModeUnavailableReason(target, PixivNetworkMode.QUIC, enhancedAvailable = false)
            if (target == PixivNetworkTarget.IMAGE) assertContains(assertNotNull(unavailable), "图片")
            else assertNull(unavailable)
        }
    }
}
