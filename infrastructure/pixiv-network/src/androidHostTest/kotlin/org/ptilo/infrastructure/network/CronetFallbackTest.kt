package org.ptilo.infrastructure.network

import okhttp3.FormBody
import okhttp3.Request
import org.chromium.net.NetworkException
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.ptilo.infrastructure.network.shaft.canFallbackFromCronet
import java.io.IOException

class CronetFallbackTest {
    @Test
    fun connectionClosedFallsBackForGetAndHead() {
        val failure = cronetFailure(NetworkException.ERROR_CONNECTION_CLOSED)
        for (method in listOf("GET", "HEAD")) {
            assertTrue(canFallbackFromCronet(request().method(method, null).build(), failure))
        }
    }

    @Test
    fun tokenPostIsNotReplayedEvenOnAConnectivityFailure() {
        val post = request().post(FormBody.Builder().add("grant_type", "test").build()).build()
        assertFalse(canFallbackFromCronet(post, cronetFailure(NetworkException.ERROR_CONNECTION_CLOSED)))
    }

    @Test
    fun unknownErrorsDoNotFallBackEvenWhenMarkedRetryable() {
        assertFalse(canFallbackFromCronet(request().build(), cronetFailure(NetworkException.ERROR_OTHER)))
    }

    private fun request() = Request.Builder().url("https://oauth.secure.pixiv.net/auth/token")

    private fun cronetFailure(code: Int): IOException = IOException("Cronet failed", object : NetworkException("test", null) {
        override fun getErrorCode() = code
        override fun getCronetInternalErrorCode() = 0
        override fun immediatelyRetryable() = true
    })
}
