package org.ptilo.core.application.rust

/**
 * ADR-0018 Dual-Binding Backend Selector for Ptilo Compose Multiplatform (KMP `commonMain`).
 *
 * Allows CMP screens and use-cases on Android (JNI / UniFFI) and Desktop (JNA / UniFFI)
 * to route capabilities to the unified `libptilo_uniffi` single-Rust engine first while
 * keeping an explicit fallback switch to legacy Kotlin implementations during rollout.
 */
enum class PtiloBackendMode {
    RUST_FIRST,
    KOTLIN_LEGACY,
}

interface PtiloRustJsonBridge {
    val isAvailable: Boolean
    fun dispatchJson(method: String, paramsJson: String = "{}"): String
}

object BackendSelector {
    var mode: PtiloBackendMode = PtiloBackendMode.RUST_FIRST
    var rustBridge: PtiloRustJsonBridge? = null

    val rustEnabledDomains: Set<String> = setOf(
        "system",
        "auth",
        "feed",
        "ranking",
        "search",
        "illustration",
        "bookmark",
        "user",
        "novel",
        "media",
        "download",
        "keep",
        "watch_later",
        "mute",
        "pool",
        "gesture",
        "booru",
        "storage",
        "settings",
        "history",
        "sync",
        "tasks",
        "spotlight",
        "network",
        "mcp",
        "discovery",
        "tags",
    )

    fun shouldUseRust(method: String): Boolean {
        if (mode != PtiloBackendMode.RUST_FIRST) return false
        val bridge = rustBridge ?: return false
        if (!bridge.isAvailable) return false
        val prefix = method.substringBefore('.')
        return prefix in rustEnabledDomains
    }

    fun dispatchOrNull(method: String, paramsJson: String = "{}"): String? {
        if (!shouldUseRust(method)) return null
        return runCatching { rustBridge?.dispatchJson(method, paramsJson) }.getOrNull()
    }
}
