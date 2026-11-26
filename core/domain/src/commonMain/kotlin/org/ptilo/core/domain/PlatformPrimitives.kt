package org.ptilo.core.domain

/**
 * 跨平台基础时钟与 UUID 原语（消除 commonMain 对 java.lang.System / java.util.UUID 的直接依赖）。
 */
expect fun currentTimeMillis(): Long

expect fun randomUuidString(): String

/**
 * 跨平台文件系统与目录抽象：
 * - Core 层（Domain / Application）只依赖此接口与字符串路径，不直接引用 java.io.File；
 * - JVM（Desktop / CLI / MCP）与 Android（含 SAF / App 专属目录）各自提供原生实现。
 */
interface PlatformFileSystem {
    fun defaultDownloadsDir(): String
    fun defaultNovelsDir(): String
    fun defaultUgoiraDir(illustId: Long): String
    fun defaultPluginsDir(): String
    fun defaultConfigDir(): String

    fun ensureDirectory(path: String): String
    fun joinPath(parent: String, child: String): String
    fun parentPath(path: String): String?
    fun fileName(path: String): String
    fun exists(path: String): Boolean
    fun fileSize(path: String): Long

    fun readText(path: String): String
    fun writeText(path: String, content: String): Long
    fun readBytes(path: String): ByteArray
    fun writeBytes(path: String, bytes: ByteArray): Long
    fun copyFile(sourcePath: String, destPath: String): Long
    fun moveFile(sourcePath: String, destPath: String): Boolean {
        if (sourcePath == destPath) return true
        if (!exists(sourcePath)) return false
        parentPath(destPath)?.let(::ensureDirectory)
        copyFile(sourcePath, destPath)
        return if (exists(destPath)) {
            deleteFile(sourcePath)
            true
        } else {
            false
        }
    }
    fun deleteFile(path: String): Boolean
    fun deleteRecursively(path: String): Boolean

    fun createTempFilePath(prefix: String, suffix: String): String
    fun createTempDirPath(prefix: String): String

    /**
     * 安全解压 ZIP 到目标目录（内置路径穿越 Zip Slip 防护），返回解压总字节数。
     */
    fun extractZipSafely(zipPath: String, targetDirPath: String): Long

    /**
     * 通知系统媒体扫描器索引新保存的媒体文件（Android 触发 MediaScannerConnection / 广播，Desktop 默认空实现）。
     */
    fun notifyMediaScan(path: String, mimeType: String? = null) {
        // 默认空实现，桌面端不需要
    }

    /**
     * 返回下载中 `.part` / `.part.meta` 暂存目录。
     * 返回 null 表示直接在目标文件所在目录暂存（桌面端与私有目录默认行为）；
     * Android 10+ 写入公共相册/下载目录时返回应用私有缓存目录，避免分区存储报 EPERM。
     */
    fun downloadStageDir(destPath: String): String? = null

    /**
     * 将已校验完成的暂存文件发布到最终目标路径。
     * Android 10+ 公共目录通过 MediaStore 写入并自动入库系统相册/下载；其他平台直接移动文件。
     */
    fun publishStagedFile(stagedPath: String, destPath: String, mimeType: String? = null): Boolean =
        moveFile(stagedPath, destPath)
}

expect fun defaultPlatformFileSystem(): PlatformFileSystem

/**
 * 平台动图编码网关（JVM 使用 ImageIO GIF 编码，Android 可按需接入原生编码器或返回不支持提示）。
 */
interface UgoiraMediaGateway {
    suspend fun encodeGif(
        framesDirPath: String,
        frames: List<UgoiraFrame>,
        destGifPath: String
    ): Result<Long>

    suspend fun encodeWebp(
        framesDirPath: String,
        frames: List<UgoiraFrame>,
        destWebpPath: String
    ): Result<Long> = Result.failure(
        UnsupportedOperationException("WebP 动图导出暂未支持，请使用 GIF 或 ZIP")
    )

    suspend fun encodeMp4(
        framesDirPath: String,
        frames: List<UgoiraFrame>,
        destMp4Path: String
    ): Result<Long> = Result.failure(
        UnsupportedOperationException("MP4 动图导出暂未支持，请使用 GIF 或 ZIP")
    )
}

expect fun defaultUgoiraMediaGateway(): UgoiraMediaGateway
