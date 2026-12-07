package org.ptilo.core.domain

import java.io.File

/** The desktop maintenance coordinator publishes this marker only after validation. */
object FreyaDesktopStorage {
    fun directory(userHome: String = System.getProperty("user.home")): File {
        val legacy = File(userHome, ".ptilo")
        val freya = hostRoot(System.getProperty("os.name"), System.getenv(), userHome) ?: return legacy
        check(!freya.resolve("metadata/maintenance").exists()) { "Freya storage is under maintenance" }
        val activation = freya.resolve("metadata/ptilo.active")
        val data = freya.resolve("data/ptilo")
        if (!activation.exists()) {
            check(!data.exists() || freya.resolve("metadata/ptilo.rolled-back").isFile) {
                "Freya Ptilo cutover is incomplete"
            }
            return legacy
        }
        val required = when (activation.readText().trim()) {
            "room-v1" -> listOf("ptilo_room.db")
            "rust-v1" -> listOf("ptilo_rust.db")
            "dual-v1" -> listOf("ptilo_room.db", "ptilo_rust.db")
            else -> error("Invalid Freya Ptilo activation")
        }
        check(required.all { data.resolve(it).isFile }) { "Activated Freya Ptilo database is missing" }
        return data
    }

    /** ADR-0019 desktop roots; without an activation marker callers keep ~/.ptilo. */
    fun hostRoot(osName: String, env: Map<String, String>, userHome: String): File? = when {
        osName.startsWith("Mac", ignoreCase = true) -> File(userHome, "Library/Application Support/Freya")
        osName.startsWith("Windows", ignoreCase = true) ->
            env["LOCALAPPDATA"]?.let(::File)?.takeIf { it.isAbsolute }?.resolve("Freya")
        osName.startsWith("Linux", ignoreCase = true) ->
            (env["XDG_DATA_HOME"]?.let(::File)?.takeIf { it.isAbsolute } ?: File(userHome, ".local/share"))
                .resolve("freya")
        else -> null
    }

    fun roomDirectory(): File = directory().also { dir ->
        check(!dir.resolve("ptilo_rust.db").isFile || dir.resolve("ptilo_room.db").isFile ||
            dir == File(System.getProperty("user.home"), ".ptilo")) {
            "Freya Ptilo is Rust-owned; Room cannot create a parallel database"
        }
    }
}
