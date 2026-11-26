package org.ptilo.core.domain

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipFile

actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual fun randomUuidString(): String = UUID.randomUUID().toString()

/**
 * Android 平台根目录注册器（由 Android Application 在启动时注入上下文与公共存储路径）。
 */
object AndroidPlatformPaths {
    @Volatile
    var appContext: Context? = null

    @Volatile
    var appFilesDir: String = "/data/local/tmp/ptilo"

    @Volatile
    var appCacheDir: String? = null

    @Volatile
    var publicPicturesDir: String? = null

    @Volatile
    var publicDownloadsDir: String? = null

    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        appFilesDir = app.filesDir.absolutePath
        appCacheDir = app.cacheDir.absolutePath
        runCatching {
            if (Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED) {
                val pictures = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                publicPicturesDir = File(pictures, "Ptilo").absolutePath
                val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                publicDownloadsDir = File(downloads, "Ptilo").absolutePath
            }
        }
    }

    fun notifyMediaScan(path: String, mimeType: String? = null) {
        val ctx = appContext ?: return
        val file = File(path)
        if (!file.exists()) return
        val resolvedMime = mimeType ?: mimeFromName(file.name)
        runCatching {
            MediaScannerConnection.scanFile(
                ctx,
                arrayOf(file.absolutePath),
                if (resolvedMime != null) arrayOf(resolvedMime) else null,
                null
            )
        }
    }

    private fun mimeFromName(name: String): String? {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            "mp4" -> "video/mp4"
            "txt" -> "text/plain"
            "json" -> "application/json"
            "zip" -> "application/zip"
            "epub" -> "application/epub+zip"
            else -> null
        }
    }
}

class AndroidPlatformFileSystem(
    private val baseDirProvider: () -> String = { AndroidPlatformPaths.appFilesDir }
) : PlatformFileSystem {

    override fun defaultDownloadsDir(): String {
        return AndroidPlatformPaths.publicPicturesDir
            ?: runCatching {
                if (Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED) {
                    File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Ptilo").absolutePath
                } else null
            }.getOrNull()
            ?: File(baseDirProvider(), "downloads").absolutePath
    }

    override fun defaultNovelsDir(): String {
        return AndroidPlatformPaths.publicDownloadsDir?.let { File(it, "Novels").absolutePath }
            ?: runCatching {
                if (Environment.getExternalStorageState() == Environment.MEDIA_MOUNTED) {
                    File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "Ptilo/Novels").absolutePath
                } else null
            }.getOrNull()
            ?: File(baseDirProvider(), "novels").absolutePath
    }

    override fun defaultUgoiraDir(illustId: Long): String {
        // 对齐 Shaft LegacyFile.gifCacheFolder：动图播放帧缓存必须落在应用私有缓存目录，
        // 避免 Android 10+ 分区存储在 /Pictures 目录写 .zip/.json 报 EPERM，且不污染系统相册。
        val cacheRoot = AndroidPlatformPaths.appCacheDir
            ?: AndroidPlatformPaths.appContext?.cacheDir?.absolutePath
            ?: File(baseDirProvider(), "cache").absolutePath
        return File(cacheRoot, "ugoira/$illustId").absolutePath
    }

    override fun defaultPluginsDir(): String = File(baseDirProvider(), "plugins").absolutePath
    override fun defaultConfigDir(): String = baseDirProvider()

    override fun notifyMediaScan(path: String, mimeType: String?) {
        AndroidPlatformPaths.notifyMediaScan(path, mimeType)
    }

    private fun isPublicExternalPath(path: String): Boolean {
        val normalized = path.replace('\\', '/')
        val extRoot = runCatching { Environment.getExternalStorageDirectory().absolutePath }.getOrNull()
        if (extRoot != null && normalized.startsWith("$extRoot/")) {
            val appFiles = AndroidPlatformPaths.appFilesDir
            val appCache = AndroidPlatformPaths.appCacheDir
            if (normalized.startsWith(appFiles) || (appCache != null && normalized.startsWith(appCache))) {
                return false
            }
            if (normalized.contains("/Android/data/")) return false
            return true
        }
        return normalized.startsWith("/storage/emulated/") && !normalized.contains("/Android/data/")
    }

    override fun downloadStageDir(destPath: String): String? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        if (!isPublicExternalPath(destPath)) return null
        val cacheRoot = AndroidPlatformPaths.appCacheDir
            ?: AndroidPlatformPaths.appContext?.cacheDir?.absolutePath
            ?: File(baseDirProvider(), "cache").absolutePath
        return ensureDirectory(File(cacheRoot, "download-stage").absolutePath)
    }

    override fun publishStagedFile(stagedPath: String, destPath: String, mimeType: String?): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || !isPublicExternalPath(destPath)) {
            val ok = moveFile(stagedPath, destPath)
            if (ok) notifyMediaScan(destPath, mimeType)
            return ok
        }
        val ctx = AndroidPlatformPaths.appContext
            ?: throw IOException("Android Context 未初始化，无法通过 MediaStore 保存文件")
        val stagedFile = File(stagedPath)
        if (!stagedFile.isFile) throw IOException("暂存文件不存在: $stagedPath")

        val destFile = File(destPath)
        val displayName = destFile.name.ifBlank { "ptilo_${System.currentTimeMillis()}" }
        val ext = displayName.substringAfterLast('.', "").lowercase()
        val resolvedMime = mimeType ?: when (ext) {
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            "bmp" -> "image/bmp"
            "mp4" -> "video/mp4"
            "zip" -> "application/zip"
            "txt" -> "text/plain"
            "epub" -> "application/epub+zip"
            "pdf" -> "application/pdf"
            else -> "application/octet-stream"
        }
        val extRoot = runCatching { Environment.getExternalStorageDirectory().absolutePath.trimEnd('/') }
            .getOrDefault("/storage/emulated/0")
        val parentPath = destFile.parentFile?.absolutePath.orEmpty()
        var relDir = if (parentPath.startsWith("$extRoot/")) {
            parentPath.removePrefix("$extRoot/")
        } else {
            "Pictures/Ptilo"
        }.trim('/')

        val collection = when {
            resolvedMime.startsWith("image/") -> {
                if (!relDir.startsWith(Environment.DIRECTORY_PICTURES) && !relDir.startsWith(Environment.DIRECTORY_DCIM)) {
                    relDir = "${Environment.DIRECTORY_PICTURES}/Ptilo"
                }
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            resolvedMime.startsWith("video/") -> {
                if (!relDir.startsWith(Environment.DIRECTORY_MOVIES) && !relDir.startsWith(Environment.DIRECTORY_PICTURES) && !relDir.startsWith(Environment.DIRECTORY_DCIM)) {
                    relDir = "${Environment.DIRECTORY_MOVIES}/Ptilo"
                }
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            else -> {
                if (!relDir.startsWith(Environment.DIRECTORY_DOWNLOADS)) {
                    val sub = relDir.removePrefix("${Environment.DIRECTORY_PICTURES}/").removePrefix(Environment.DIRECTORY_PICTURES).trim('/')
                    relDir = if (sub.isNotBlank()) "${Environment.DIRECTORY_DOWNLOADS}/$sub" else "${Environment.DIRECTORY_DOWNLOADS}/Ptilo"
                }
                MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
        }
        val relativePathWithSlash = "$relDir/"
        val resolver = ctx.contentResolver

        // 若本应用先前已写入同名文件，先清理旧条目避免系统自动改名为 (1)
        runCatching {
            resolver.delete(
                collection,
                "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=?",
                arrayOf(relativePathWithSlash, displayName)
            )
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, resolvedMime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relativePathWithSlash)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values)
            ?: throw IOException("MediaStore 创建条目失败: $relativePathWithSlash$displayName")
        try {
            val out = resolver.openOutputStream(uri, "w")
                ?: throw IOException("MediaStore 无法打开输出流: $uri")
            out.use { output ->
                FileInputStream(stagedFile).use { input ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
            val publishValues = ContentValues().apply {
                put(MediaStore.MediaColumns.IS_PENDING, 0)
            }
            resolver.update(uri, publishValues, null, null)
            stagedFile.delete()
            return true
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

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
