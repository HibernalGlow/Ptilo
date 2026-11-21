package org.ptilo.core.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import org.ptilo.core.domain.network.PixivNetworkMode
import org.ptilo.core.domain.network.PixivNetworkPolicy
import org.ptilo.core.domain.network.PixivNetworkTarget

class PixivNetworkPolicyTest {
    @Test
    fun defaultsKeepTargetsIndependent() {
        val policy = PixivNetworkPolicy()
        assertEquals(PixivNetworkMode.AUTO, policy.modeFor(PixivNetworkTarget.APP_API))
        assertEquals(PixivNetworkMode.AUTO, policy.modeFor(PixivNetworkTarget.IMAGE))
    }

    @Test
    fun changingOneTargetDoesNotChangeOthers() {
        val policy = PixivNetworkPolicy().withMode(PixivNetworkTarget.APP_API, PixivNetworkMode.QUIC)
        assertEquals(PixivNetworkMode.QUIC, policy.appApi)
        assertEquals(PixivNetworkMode.AUTO, policy.oauth)
        assertEquals(PixivNetworkMode.AUTO, policy.image)
    }
}
