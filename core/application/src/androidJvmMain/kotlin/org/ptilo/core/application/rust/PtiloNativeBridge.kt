package org.ptilo.core.application.rust

import java.io.File

/**
 * Shared Android + Desktop JVM native bridge to the unified `libptilo_uniffi` dynamic library.
 *
 * Zero third-party FFI/JNA dependency: calls the standard JNI symbol
 * `Java_org_ptilo_core_application_rust_PtiloNativeBridge_nativeDispatchUtf8`
 * exported by `vendor/ptilo/rust/bindings/ptilo-uniffi`.
 */
object PtiloNativeBridge : PtiloRustJsonBridge {
    @Volatile
    private var loaded: Boolean = false

    @Volatile
    private var loadedFrom: String? = null

    override val isAvailable: Boolean
        get() = ensureLoaded()

    val librarySource: String?
        get() = loadedFrom

    @JvmStatic
    private external fun nativeDispatchUtf8(methodUtf8: ByteArray, paramsUtf8: ByteArray): ByteArray

    /**
     * Attempts to load `libptilo_uniffi` from:
     * 1. Explicit [explicitPath] if provided
     * 2. `PTILO_RUST_LIB` environment variable
     * 3. Standard JVM/Android `System.loadLibrary("ptilo_uniffi")`
     * 4. Local workspace / BOX build cache paths on Desktop JVM
     */
    @Synchronized
    fun ensureLoaded(explicitPath: String? = null): Boolean {
        if (loaded) return true

        val explicitCandidates = buildList {
            if (!explicitPath.isNullOrBlank()) add(explicitPath)
            System.getenv("PTILO_RUST_LIB")?.takeIf { it.isNotBlank() }?.let { add(it) }
        }
        for (path in explicitCandidates) {
            if (tryLoadAbsolute(path)) return true
        }

        if (runCatching { System.loadLibrary("ptilo_uniffi") }.isSuccess) {
            loaded = true
            loadedFrom = "system:ptilo_uniffi"
            return true
        }

        val libName = mapLibraryName()
        val devCandidates = listOf(
            "/Volumes/BOX/rossi-target/release/$libName",
            "/Volumes/BOX/rossi-target/debug/$libName",
            "rust/target/release/$libName",
            "rust/target/debug/$libName",
            "vendor/ptilo/rust/target/release/$libName",
            "vendor/ptilo/rust/target/debug/$libName",
            "/tmp/venire-ptilo-target/debug/$libName",
        )
        for (path in devCandidates) {
            if (tryLoadAbsolute(path)) return true
        }
        return false
    }

    /**
     * Installs this JNI bridge into [BackendSelector] so CMP screens and use-cases
     * immediately route supported domains through `libptilo_uniffi`.
     */
    fun installIntoBackendSelector(explicitPath: String? = null): Boolean {
        val ok = ensureLoaded(explicitPath)
        if (ok) {
            BackendSelector.rustBridge = this
        }
        return ok
    }

    override fun dispatchJson(method: String, paramsJson: String): String {
        check(ensureLoaded()) { "libptilo_uniffi is not loaded" }
        val out = nativeDispatchUtf8(
            method.toByteArray(Charsets.UTF_8),
            paramsJson.toByteArray(Charsets.UTF_8),
        )
        return out.toString(Charsets.UTF_8)
    }

    private fun tryLoadAbsolute(path: String): Boolean {
        val file = File(path).absoluteFile
        if (!file.isFile) return false
        return runCatching {
            System.load(file.path)
            loaded = true
            loadedFrom = file.path
            true
        }.getOrDefault(false)
    }

    private fun mapLibraryName(): String {
        val os = System.getProperty("os.name").orEmpty().lowercase()
        return when {
            os.contains("mac") || os.contains("darwin") -> "libptilo_uniffi.dylib"
            os.contains("win") -> "ptilo_uniffi.dll"
            else -> "libptilo_uniffi.so"
        }
    }
}
