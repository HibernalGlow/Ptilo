package org.ptilo.infrastructure.network.shaft

import ceui.lisa.http.BufferCorruptionGuardInterceptor
import okhttp3.OkHttpClient

internal fun OkHttpClient.Builder.withShaftImageIntegrityGuard(): OkHttpClient.Builder =
    addNetworkInterceptor(BufferCorruptionGuardInterceptor())
