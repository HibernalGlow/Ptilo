package org.nsh07.pomodoro.di

import android.content.Context
import java.io.File

object AndroidPtiloRustRuntime {
    internal var directory: File? = null
        private set

    fun initialize(context: Context) {
        check(directory == null) { "Ptilo Rust is already initialized" }
        PtiloAndroidTls.initialize(context.applicationContext)
        val rustDir = File(context.noBackupFilesDir, "ptilo-rust")
        PtiloAndroidTls.initializeStorage(File(rustDir, "ptilo_rust.db"))
        directory = rustDir
        check(PtiloRustEngineBridge.isAvailable) { PtiloRustEngineBridge.lastError ?: "Rust engine unavailable" }
    }
}

internal actual val ptiloAndroidRustDirectory: File?
    get() = AndroidPtiloRustRuntime.directory
