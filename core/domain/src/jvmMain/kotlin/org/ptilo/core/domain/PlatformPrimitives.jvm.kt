package org.ptilo.core.domain

import java.awt.image.BufferedImage
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipFile
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageTypeSpecifier
import javax.imageio.metadata.IIOMetadataNode
import org.w3c.dom.Element

actual fun currentTimeMillis(): Long = System.currentTimeMillis()

actual fun randomUuidString(): String = UUID.randomUUID().toString()

open class JvmPlatformFileSystem(
    private val userHome: String = System.getProperty("user.home").orEmpty().ifBlank { "." }
) : PlatformFileSystem {

    private fun resolveUserDownloadsDir(): File {
        val home = File(userHome)
        val standard = File(home, "Downloads")
        if (standard.exists() && standard.isDirectory) return standard
        val localizedCn = File(home, "下载")
        if (localizedCn.exists() && localizedCn.isDirectory) return localizedCn
        return standard
    }

    override fun defaultDownloadsDir(): String = File(resolveUserDownloadsDir(), "PtiloDownloads").absolutePath
    override fun defaultNovelsDir(): String = File(resolveUserDownloadsDir(), "PtiloNovels").absolutePath
    override fun defaultUgoiraDir(illustId: Long): String = File(resolveUserDownloadsDir(), "PtiloUgoira/$illustId").absolutePath
    override fun defaultPluginsDir(): String = FreyaDesktopStorage.directory(userHome).resolve("plugins").absolutePath
    override fun defaultConfigDir(): String = FreyaDesktopStorage.directory(userHome).absolutePath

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

    override fun deleteFile(path: String): Boolean = File(path).delete()

    override fun deleteRecursively(path: String): Boolean = File(path).deleteRecursively()

    override fun createTempFilePath(prefix: String, suffix: String): String =
        File.createTempFile(prefix, suffix).absolutePath

    override fun createTempDirPath(prefix: String): String {
        val dir = File.createTempFile(prefix, "_dir")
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

private val sharedJvmFileSystem by lazy { JvmPlatformFileSystem() }

actual fun defaultPlatformFileSystem(): PlatformFileSystem = sharedJvmFileSystem

class JvmUgoiraMediaGateway : UgoiraMediaGateway {
    override suspend fun encodeGif(
        framesDirPath: String,
        frames: List<UgoiraFrame>,
        destGifPath: String
    ): Result<Long> = runCatching {
        val destFile = File(destGifPath)
        destFile.parentFile?.mkdirs()
        val framesDir = File(framesDirPath)

        val writers = ImageIO.getImageWritersByFormatName("gif")
        if (!writers.hasNext()) {
            throw IOException("当前 JVM 运行环境未找到 GIF 编码器")
        }
        val gifWriter = writers.next()
        try {
            ImageIO.createImageOutputStream(destFile).use { ios ->
                gifWriter.output = ios
                gifWriter.prepareWriteSequence(null)
                val imgTypeSpec = ImageTypeSpecifier.createFromBufferedImageType(BufferedImage.TYPE_INT_RGB)

                for ((idx, frame) in frames.withIndex()) {
                    val frameFile = File(framesDir, frame.file)
                    if (!frameFile.exists()) continue
                    val bImg = ImageIO.read(frameFile) ?: continue
                    val iioMeta = gifWriter.getDefaultImageMetadata(imgTypeSpec, gifWriter.defaultWriteParam)
                    val metaFormat = iioMeta.nativeMetadataFormatName
                    val root = iioMeta.getAsTree(metaFormat) as Element
                    val gce = root.getElementsByTagName("GraphicControlExtension").item(0) as? Element
                        ?: (root.ownerDocument.createElement("GraphicControlExtension") as Element).also {
                            root.appendChild(it)
                        }
                    val delayHundredths = (frame.delay / 10).coerceAtLeast(1)
                    gce.setAttribute("delayTime", delayHundredths.toString())
                    gce.setAttribute("disposalMethod", "restoreToBackgroundColor")

                    if (idx == 0) {
                        val appExtensions = IIOMetadataNode("ApplicationExtensions")
                        val appExt = IIOMetadataNode("ApplicationExtension")
                        appExt.setAttribute("applicationID", "NETSCAPE")
                        appExt.setAttribute("authenticationCode", "2.0")
                        appExt.userObject = byteArrayOf(0x01, 0x00, 0x00)
                        appExtensions.appendChild(appExt)
                        root.appendChild(appExtensions)
                    }

                    iioMeta.setFromTree(metaFormat, root)
                    gifWriter.writeToSequence(IIOImage(bImg, null, iioMeta), gifWriter.defaultWriteParam)
                }
                gifWriter.endWriteSequence()
            }
        } finally {
            gifWriter.dispose()
        }
        destFile.length()
    }
}

private val sharedJvmUgoiraMediaGateway by lazy { JvmUgoiraMediaGateway() }

actual fun defaultUgoiraMediaGateway(): UgoiraMediaGateway = sharedJvmUgoiraMediaGateway

/**
 * JVM 兼容扩展，保留对旧版 `NovelTextParser.parseFile(File)` 调用方的零破坏兼容。
 */
fun NovelTextParser.parseFile(file: File, fallbackTitle: String? = null): ParsedNovelDocument {
    require(file.exists()) { "文件不存在: ${file.absolutePath}" }
    val raw = file.readText(Charsets.UTF_8)
    val title = fallbackTitle ?: file.nameWithoutExtension
    return parseText(raw, title = title)
}
