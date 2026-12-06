package org.nsh07.pomodoro.di

import android.content.Context
import org.ptilo.bindings.rust.openAndroidDatabase
import java.io.File

/** Initializes Android platform certificate verification, not the business RPC transport. */
object PtiloAndroidTls {
    fun initialize(context: Context) {
        System.loadLibrary("ptilo_uniffi")
        initializePlatformVerifier(context.applicationContext)
    }

    /** Opens the app's writable database through Gobley after platform initialization. */
    fun initializeStorage(databaseFile: File) {
        val error = openAndroidDatabase(databaseFile.absolutePath)
        check(error == null) { "Cannot open Rust SQLite: $error" }
    }

    @JvmStatic
    private external fun initializePlatformVerifier(context: Context)
}
