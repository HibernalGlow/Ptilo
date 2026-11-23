package org.ptilo.core.domain

import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipFile

actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual fun randomUuidString(): String = UUID.randomUUID().toString()

/**
 * Android 平台根目录注册器（由 Android Application Composition Root 在启动时注入 `context.filesDir`）。
 */
object AndroidPlatformPaths {
    @Volatile
    var appFilesDir: String = "/data/local/tmp/ptilo"
}

class AndroidPlatformFileSystem(
    private val baseDirProvider: () -> String = { AndroidPlatformPaths.appFilesDir }
) : PlatformFileSystem {

    override fun defaultDownloadsDir(): String = File(baseDirProvider(), "downloads").absolutePath
    override fun defaultNovelsDir(): String = File(baseDirProvider(), "novels").absolutePath
    override fun defaultUgoiraDir(illustId: Long): String = File(baseDirProvider(), "ugoira/$illustId").absolutePath
    override fun defaultPluginsDir(): String = File(baseDirProvider(), "plugins").absolutePath
    override fun defaultConfigDir(): String = baseDirProvider()

    override fun ensureDirectory(path: String): String {
        val dir = File(path)
        dir.mkdirs()
        return dir.absolutePath
    }

    override fun joinPath(parent: String, child: String): String = File(parent, child).absolutePath

    override fun parentPath(path: String): String? = File(path).parent

    override fun fileName(path: String): String = File(path).name

    override fun exists(path: String): Boolean = File(path).exists()

    override fun fileSize(path: String): Long = File(path).takeIf { it.exists() }?.length() ?: 0L

    override fun readText(path: String): String = File(path).readText(Charsets.UTF_8)

    override fun writeText(path: String, content: String): Long {
        val f = File(path)
        f.parentFile?.mkdirs()
        f.writeText(content, Charsets.UTF_8)
        return f.length()
    }

    override fun readBytes(path: String): ByteArray = File(path).readBytes()

    override fun writeBytes(path: String, bytes: ByteArray): Long {
        val f = File(path)
        f.parentFile?.mkdirs()
        f.writeBytes(bytes)
        return f.length()
    }

    override fun copyFile(sourcePath: String, destPath: String): Long {
        val src = File(sourcePath)
        val dst = File(destPath)
        dst.parentFile?.mkdirs()
        src.copyTo(dst, overwrite = true)
        return dst.length()
    }

    override fun moveFile(sourcePath: String, destPath: String): Boolean {
        if (sourcePath == destPath) return true
        val src = File(sourcePath)
        if (!src.exists()) return false
        val dst = File(destPath)
        dst.parentFile?.mkdirs()
        if (src.renameTo(dst)) return true
        src.copyTo(dst, overwrite = true)
        return dst.exists() && src.delete()
    }

    override fun deleteFile(path: String): Boolean = File(path).delete()

    override fun deleteRecursively(path: String): Boolean = File(path).deleteRecursively()

    override fun createTempFilePath(prefix: String, suffix: String): String =
        File.createTempFile(prefix, suffix, File(baseDirProvider(), "cache").apply { mkdirs() }).absolutePath

    override fun createTempDirPath(prefix: String): String {
        val cacheDir = File(baseDirProvider(), "cache").apply { mkdirs() }
        val dir = File.createTempFile(prefix, "_dir", cacheDir)
        dir.delete()
        dir.mkdirs()
        return dir.absolutePath
    }

    override fun extractZipSafely(zipPath: String, targetDirPath: String): Long {
        val baseDir = File(targetDirPath).apply { mkdirs() }
        val baseCanonical = baseDir.canonicalPath + File.separator
        var totalBytes = 0L
        ZipFile(File(zipPath)).use { zip ->
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                if (entry.isDirectory) continue
                val targetFile = File(baseDir, entry.name)
                if (!targetFile.canonicalPath.startsWith(baseCanonical)) {
                    continue
                }
                targetFile.parentFile?.mkdirs()
                zip.getInputStream(entry).use { inStream ->
                    FileOutputStream(targetFile).use { outStream ->
                        inStream.copyTo(outStream)
                    }
                }
                totalBytes += targetFile.length()
            }
        }
        return totalBytes
    }
}

private val sharedAndroidFileSystem by lazy { AndroidPlatformFileSystem() }

actual fun defaultPlatformFileSystem(): PlatformFileSystem = sharedAndroidFileSystem

class AndroidUgoiraMediaGateway : UgoiraMediaGateway {
    override suspend fun encodeGif(
        framesDirPath: String,
        frames: List<UgoiraFrame>,
        destGifPath: String
    ): Result<Long> = Result.failure(
        UnsupportedOperationException("Android 端暂不支持直接 GIF 编码，请导出 ZIP 分帧包")
    )
}

private val sharedAndroidUgoiraMediaGateway by lazy { AndroidUgoiraMediaGateway() }

actual fun defaultUgoiraMediaGateway(): UgoiraMediaGateway = sharedAndroidUgoiraMediaGateway

fun NovelTextParser.parseFile(file: File, fallbackTitle: String? = null): ParsedNovelDocument {
    require(file.exists()) { "文件不存在: ${file.absolutePath}" }
    val raw = file.readText(Charsets.UTF_8)
    val title = fallbackTitle ?: file.nameWithoutExtension
    return parseText(raw, title = title)
}
