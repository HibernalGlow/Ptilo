package org.ptilo.core.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File

/**
 * Resolves ADR-0023 desktop `.freya/projects/ptilo/` paths while preserving
 * read/write fallback to `~/.ptilo` until explicitly activated in `manifest.json`.
 */
object FreyaDesktopStorage {
    private val json = Json { ignoreUnknownKeys = true }

    fun directory(userHome: String = System.getProperty("user.home")): File {
        val legacy = File(userHome, ".ptilo")
        val freya = hostRoot(System.getProperty("os.name"), System.getenv(), userHome) ?: return legacy
        check(!freya.resolve("system/locks/maintenance").exists()) { "Freya storage is under maintenance" }

        val projectDir = freya.resolve("projects/ptilo")
        val manifestFile = freya.resolve("manifest.json")
        if (!manifestFile.isFile) {
            check(!projectDir.exists()) { "Freya Ptilo cutover is incomplete" }
            return legacy
        }

        val rootObj = runCatching { json.parseToJsonElement(manifestFile.readText()).jsonObject }
            .getOrElse { error("Invalid Freya manifest.json") }
        val entry = rootObj["projects"]?.jsonObject?.get("ptilo")?.jsonObject
        if (entry == null) {
            check(!projectDir.exists()) { "Freya Ptilo cutover is incomplete" }
            return legacy
        }

        return when (val status = entry["status"]?.jsonPrimitive?.contentOrNull?.trim()) {
            "rolled_back" -> legacy
            "active" -> {
                val dbDir = projectDir.resolve("database")
                val required = when (entry["mode"]?.jsonPrimitive?.contentOrNull?.trim()) {
                    "room-v1" -> listOf("ptilo_room.db")
                    "rust-v1" -> listOf("ptilo_rust.db")
                    "dual-v1" -> listOf("ptilo_room.db", "ptilo_rust.db")
                    else -> error("Invalid Freya Ptilo activation")
                }
                check(required.all { dbDir.resolve(it).isFile }) { "Activated Freya Ptilo database is missing" }
                projectDir
            }
            else -> error("Invalid Freya Ptilo status: $status")
        }
    }

    /** ADR-0023 desktop `.freya/` roots (`~/.freya` on macOS/Linux, `%USERPROFILE%\.freya` on Windows). */
    fun hostRoot(osName: String, env: Map<String, String>, userHome: String): File? = when {
        osName.startsWith("Mac", ignoreCase = true) -> File(userHome, ".freya")
        osName.startsWith("Linux", ignoreCase = true) -> File(userHome, ".freya")
        osName.startsWith("Windows", ignoreCase = true) ->
            env["USERPROFILE"]?.let(::File)?.takeIf { it.isAbsolute }?.resolve(".freya")
        else -> null
    }

    private fun isLegacyDir(dir: File): Boolean = dir.name == ".ptilo"

    fun databaseDirectory(userHome: String = System.getProperty("user.home")): File =
        directory(userHome).let { dir -> if (isLegacyDir(dir)) dir else dir.resolve("database") }

    fun libraryDirectory(userHome: String = System.getProperty("user.home")): File =
        directory(userHome).let { dir -> if (isLegacyDir(dir)) dir else dir.resolve("library") }

    fun downloadsDirectory(userHome: String = System.getProperty("user.home")): File =
        directory(userHome).resolve("downloads")

    fun pluginsDirectory(userHome: String = System.getProperty("user.home")): File =
        directory(userHome).resolve("plugins")

    fun configDirectory(userHome: String = System.getProperty("user.home")): File =
        directory(userHome).let { dir -> if (isLegacyDir(dir)) dir else dir.resolve("config") }

    fun logsDirectory(userHome: String = System.getProperty("user.home")): File =
        directory(userHome).let { dir -> if (isLegacyDir(dir)) dir else dir.resolve("logs") }

    fun roomDirectory(userHome: String = System.getProperty("user.home")): File =
        databaseDirectory(userHome).also { dir ->
            check(!dir.resolve("ptilo_rust.db").isFile || dir.resolve("ptilo_room.db").isFile ||
                dir == File(userHome, ".ptilo")) {
                "Freya Ptilo is Rust-owned; Room cannot create a parallel database"
            }
        }
}
