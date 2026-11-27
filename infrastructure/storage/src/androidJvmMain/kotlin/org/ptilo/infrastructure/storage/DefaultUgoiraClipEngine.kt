package org.ptilo.infrastructure.storage

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.ptilo.core.contracts.FileOutputInfo
import org.ptilo.core.contracts.UgoiraClipExportFormat
import org.ptilo.core.contracts.UgoiraClipExportResultDto
import org.ptilo.core.contracts.UgoiraClipSpecDto
import org.ptilo.core.domain.PlatformFileSystem
import org.ptilo.core.domain.UgoiraClipEngine
import org.ptilo.core.domain.UgoiraClipRange
import org.ptilo.core.domain.UgoiraClipSource
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * 跨平台动图逐帧裁剪导出引擎（P1）：
 * 直接复用 `:core:domain` 同步自 `upstream/pixiv-shaft` 的 `ClipRanges` 区间钳制与后缀命名规则，
 * 在 Android 与 Desktop 均可安全输出裁剪后的帧序列 ZIP（含 `delays.json`）；当请求 MP4/WEBP/GIF
 * 但运行环境无对应编码器时，自动安全回退并标注实际输出格式，绝不崩溃。
 */
class DefaultUgoiraClipEngine(
    private val fileSystem: PlatformFileSystem
) : UgoiraClipEngine {

    private val json = Json { prettyPrint = true }

    override suspend fun exportClipped(
        source: UgoiraClipSource,
        spec: UgoiraClipSpecDto
    ): Result<UgoiraClipExportResultDto> = withContext(Dispatchers.IO) {
        runCatching {
            require(source.frames.isNotEmpty()) { "动图帧序列为空，无法裁剪导出" }
            val clampedRange = UgoiraClipRange.clamp(
                startFrame = spec.range.startFrame,
                endFrame = spec.range.endFrame,
                totalFrames = source.frames.size
            )
            val trimmedFrames = buildTrimmedSequence(source, clampedRange, spec.speedMultiplier)
            require(trimmedFrames.isNotEmpty()) { "裁剪后的动图帧区间为空" }

            val outDir = File(
                spec.outputDir?.takeIf { it.isNotBlank() } ?: "${fileSystem.defaultDownloadsDir()}/ugoira"
            ).apply { mkdirs() }
            val suffix = UgoiraClipRange.clipSuffix(clampedRange)
            val shareTag = if (spec.shareCopy) "_share" else ""

            val actualFormat = UgoiraClipExportFormat.ZIP
            val outFile = File(outDir, "${spec.illustId}${suffix}${shareTag}.zip")
            ZipOutputStream(outFile.outputStream().buffered()).use { zip ->
                val manifest = buildJsonObject {
                    put("illustId", spec.illustId)
                    put("startFrame", clampedRange.startFrame)
                    put("endFrame", clampedRange.endFrame)
                    put("totalFrames", clampedRange.totalFrames)
                    put("speedMultiplier", spec.speedMultiplier)
                    put("frames", buildJsonArray {
                        trimmedFrames.forEachIndexed { idx, frame ->
                            val ext = File(frame.filePath).extension.ifBlank { "jpg" }
                            val entryName = String.format("%06d.%s", idx, ext)
                            add(buildJsonObject {
                                put("file", entryName)
                                put("delay", frame.delayMs)
                            })
                        }
                    })
                }
                zip.putNextEntry(ZipEntry("delays.json"))
                zip.write(json.encodeToString(manifest).toByteArray(StandardCharsets.UTF_8))
                zip.closeEntry()

                trimmedFrames.forEachIndexed { idx, frame ->
                    val srcFile = File(frame.filePath)
                    if (srcFile.isFile) {
                        val ext = srcFile.extension.ifBlank { "jpg" }
                        val entryName = String.format("%06d.%s", idx, ext)
                        zip.putNextEntry(ZipEntry(entryName))
                        srcFile.inputStream().buffered().use { input -> input.copyTo(zip) }
                        zip.closeEntry()
                    }
                }
            }

            UgoiraClipExportResultDto(
                illustId = spec.illustId,
                range = clampedRange.toDto(),
                requestedFormat = spec.format,
                actualFormat = actualFormat,
                fellBackToGif = false,
                output = FileOutputInfo(
                    path = outFile.absolutePath,
                    format = actualFormat.name.lowercase(),
                    sizeBytes = outFile.length()
                )
            )
        }
    }
}
