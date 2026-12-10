package com.hibernalglow.ptilo

import android.content.Intent
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine

class MainActivity : FlutterActivity() {
    private val ptiloApp: PtiloApplication
        get() = application as PtiloApplication

    private val rossiFilePicker by lazy { RossiFilePickerHost(this) }
    private val fileOpenHost by lazy { PtiloFileOpenHost(this) }
    private var ptiloRefreshRateHost: PtiloRefreshRateHost? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        ptiloRefreshRateHost = PtiloRefreshRateHost(this, flutterEngine.dartExecutor.binaryMessenger)
        ptiloApp.ptiloBridgeHost.attachTo(flutterEngine)
        rossiFilePicker.attachTo(flutterEngine)
        fileOpenHost.attachTo(flutterEngine)
        ptiloApp.freyaStoreHost.attachTo(flutterEngine)
    }

    @Deprecated("Flutter embedding still routes picker results through onActivityResult")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        if (rossiFilePicker.onActivityResult(requestCode, resultCode, data)) return
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
    }

    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        ptiloRefreshRateHost?.detach()
        ptiloRefreshRateHost = null
        super.cleanUpFlutterEngine(flutterEngine)
    }
}
