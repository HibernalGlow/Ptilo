package org.ptilo.mediaai.core.image

import kotlinx.serialization.Serializable

@Serializable
enum class MediaPixelFormat {
    RGBA_8888,
    RGB_888,
    GRAYSCALE
}

@Serializable
data class ColorRgb(
    val r: Int,
    val g: Int,
    val b: Int,
    val a: Int = 255
) {
    fun toArgbInt(): Int {
        return ((a and 0xFF) shl 24) or
                ((r and 0xFF) shl 16) or
                ((g and 0xFF) shl 8) or
                (b and 0xFF)
    }

    companion object {
        fun fromArgbInt(color: Int): ColorRgb {
            val a = (color ushr 24) and 0xFF
            val r = (color ushr 16) and 0xFF
            val g = (color ushr 8) and 0xFF
            val b = color and 0xFF
            return ColorRgb(r, g, b, a)
        }
    }
}

interface MediaImageBuffer {
    val width: Int
    val height: Int
    val format: MediaPixelFormat

    fun getPixel(x: Int, y: Int): ColorRgb
    fun setPixel(x: Int, y: Int, color: ColorRgb)
    fun getArgbPixels(): IntArray
    fun copy(): MediaImageBuffer
}

class SimpleMediaImageBuffer(
    override val width: Int,
    override val height: Int,
    private val pixelData: IntArray = IntArray(width * height)
) : MediaImageBuffer {
    override val format: MediaPixelFormat = MediaPixelFormat.RGBA_8888

    init {
        require(pixelData.size == width * height) {
            "Pixel array size (${pixelData.size}) must match dimensions ($width x $height = ${width * height})"
        }
    }

    override fun getPixel(x: Int, y: Int): ColorRgb {
        if (x !in 0 until width || y !in 0 until height) {
            return ColorRgb(0, 0, 0, 0)
        }
        val argb = pixelData[y * width + x]
        return ColorRgb.fromArgbInt(argb)
    }

    override fun setPixel(x: Int, y: Int, color: ColorRgb) {
        if (x in 0 until width && y in 0 until height) {
            pixelData[y * width + x] = color.toArgbInt()
        }
    }

    override fun getArgbPixels(): IntArray = pixelData

    override fun copy(): MediaImageBuffer {
        return SimpleMediaImageBuffer(width, height, pixelData.copyOf())
    }

    fun crop(x: Int, y: Int, w: Int, h: Int): MediaImageBuffer {
        val clampedX = x.coerceIn(0, width)
        val clampedY = y.coerceIn(0, height)
        val clampedW = w.coerceAtMost(width - clampedX)
        val clampedH = h.coerceAtMost(height - clampedY)
        val target = IntArray(clampedW * clampedH)
        for (row in 0 until clampedH) {
            val srcOffset = (clampedY + row) * width + clampedX
            val dstOffset = row * clampedW
            pixelData.copyInto(target, dstOffset, srcOffset, srcOffset + clampedW)
        }
        return SimpleMediaImageBuffer(clampedW, clampedH, target)
    }
}
