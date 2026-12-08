package com.hibernalglow.ptilo

import android.app.Application

class PtiloApplication : Application() {
    val ptiloBridgeHost: PtiloAndroidBridgeHost by lazy {
        PtiloAndroidBridgeHost(applicationContext)
    }

    val freyaStoreHost: FreyaStoreHost by lazy {
        FreyaStoreHost(applicationContext)
    }
}
