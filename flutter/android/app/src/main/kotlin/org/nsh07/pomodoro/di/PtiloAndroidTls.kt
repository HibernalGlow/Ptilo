package org.nsh07.pomodoro.di

import android.content.Context

/**
 * 仅用于 Android 平台向 rustls-platform-verifier 注入系统证书校验 Context（约 10 行原生胶水）。
 * 不承载任何业务逻辑，也不依赖任何 Kotlin KMP / Room / OkHttp 模块。
 */
object PtiloAndroidTls {
    fun initialize(context: Context) {
        System.loadLibrary("ptilo_uniffi")
        initializePlatformVerifier(context.applicationContext)
    }

    @JvmStatic
    private external fun initializePlatformVerifier(context: Context)
}
