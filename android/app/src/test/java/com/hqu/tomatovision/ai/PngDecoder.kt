package com.hqu.tomatovision.ai

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.util.zip.Inflater

/**
 * 极简 PNG 解码器（仅支持 8-bit、RGB(2)/RGBA(6)、无隔行），用于 JVM 单元测试中
 * 把夹具里的 .png 解码成 ARGB(IntArray) 像素，从而验证 Kotlin 预处理与 Python 侧逐像素一致。
 * 不依赖任何 Android 运行时。
 */
object PngDecoder {

    data class RgbImage(val pixels: IntArray, val width: Int, val height: Int)

    fun decode(stream: InputStream): RgbImage = decode(stream.readBytes())

    fun decode(bytes: ByteArray): RgbImage {
        require(bytes.copyOfRange(0, 8).contentEquals(
            byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)
        )) { "not a png" }

        var pos = 8
        var width = 0
        var height = 0
        var colorType = 0
        val idat = ArrayList<ByteArray>()

        while (pos < bytes.size) {
            val len = readInt(bytes, pos); pos += 4
            val type = bytes.copyOfRange(pos, pos + 4).toString(Charsets.US_ASCII); pos += 4
            val data = bytes.copyOfRange(pos, pos + len); pos += len
            pos += 4 // skip CRC
            when (type) {
                "IHDR" -> {
                    width = readInt(data, 0)
                    height = readInt(data, 4)
                    val bitDepth = data[8].toInt() and 0xFF
                    colorType = data[9].toInt() and 0xFF
                    require(bitDepth == 8) { "only 8-bit PNG supported" }
                }
                "IDAT" -> idat.add(data)
                "IEND" -> break
            }
        }
        require(colorType == 2 || colorType == 6) { "only RGB/RGBA PNG supported (got $colorType)" }
        val bpp = if (colorType == 2) 3 else 4

        val buf = ByteArray(idat.sumOf { it.size })
        var off = 0
        for (d in idat) {
            System.arraycopy(d, 0, buf, off, d.size)
            off += d.size
        }

        val inflater = Inflater()
        inflater.setInput(buf)
        val stride = width * bpp
        val raw = ByteArray(height * stride + height)
        val n = inflater.inflate(raw)
        inflater.end()
        require(n == raw.size) { "inflate size mismatch: $n vs ${raw.size}" }

        val out = IntArray(width * height)
        val prev = IntArray(stride)
        var rp = 0
        for (y in 0 until height) {
            val filter = raw[rp++].toInt() and 0xFF
            val cur = IntArray(stride)
            for (x in 0 until stride) {
                val rawb = raw[rp++].toInt() and 0xFF
                val a = if (x >= bpp) cur[x - bpp].toInt() and 0xFF else 0
                val b = prev[x].toInt() and 0xFF
                val c = if (x >= bpp) prev[x - bpp].toInt() and 0xFF else 0
                cur[x] = when (filter) {
                    0 -> rawb
                    1 -> (rawb + a) and 0xFF
                    2 -> (rawb + b) and 0xFF
                    3 -> (rawb + (a + b) / 2) and 0xFF
                    4 -> {
                        val p = a + b - c
                        val pa = kotlin.math.abs(p - a)
                        val pb = kotlin.math.abs(p - b)
                        val pc = kotlin.math.abs(p - c)
                        val pr = if (pa <= pb && pa <= pc) a else if (pb <= pc) b else c
                        (rawb + pr) and 0xFF
                    }
                    else -> rawb
                }
            }
            for (x in 0 until width) {
                val r = cur[x * bpp].toInt() and 0xFF
                val g = cur[x * bpp + 1].toInt() and 0xFF
                val bl = cur[x * bpp + 2].toInt() and 0xFF
                out[y * width + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or bl
            }
            System.arraycopy(cur, 0, prev, 0, stride)
        }
        return RgbImage(out, width, height)
    }

    private fun readInt(b: ByteArray, o: Int): Int =
        ((b[o].toInt() and 0xFF) shl 24) or
        ((b[o + 1].toInt() and 0xFF) shl 16) or
        ((b[o + 2].toInt() and 0xFF) shl 8) or
        (b[o + 3].toInt() and 0xFF)
}
