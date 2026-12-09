package com.hqu.tomatovision.ai

import kotlin.math.floor

/**
 * letterbox 预处理（与 ultralytics.data.augment.LetterBox(auto=True, stride=32, padding_value=114) 等价）。
 *
 * 设计要点（保证可在 JVM 单元测试中逐像素验证）：
 *  1) 只接收/返回普通 IntArray（ARGB 像素），不依赖 android.graphics.Bitmap，便于本地单元测试；
 *  2) 取整使用与 Python 一致的「银行家舍入（round half to even）」；
 *  3) 缩放使用与 cv2.INTER_LINEAR 等价的小数点定点双线性插值（10 bit 去偏）。
 *
 * 像素格式：IntArray 中每个元素为 0xAARRGGBB（Bitmap 的标准布局），R=(p>>16)&0xFF，G=(p>>8)&0xFF，B=p&0xFF。
 */
object YoloLetterbox {

    data class Params(
        val r: Float,
        val newW: Int,
        val newH: Int,
        val top: Int,
        val bottom: Int,
        val left: Int,
        val right: Int,
        val outW: Int,
        val outH: Int
    )

    /** Python 风格 round（round half to even），与 NumPy/Python round 一致 */
    fun pyRound(x: Double): Int {
        val down = floor(x)
        val diff = x - down
        return when {
            diff < 0.5 -> down.toInt()
            diff > 0.5 -> (down + 1).toInt()
            else -> {
                val d = down.toInt()
                if (d and 1 == 0) d else d + 1
            }
        }
    }

    /** 计算 letterbox 参数（与 ultralytics LetterBox(auto=True, stride=32) 完全一致） */
    fun computeParams(srcW: Int, srcH: Int, target: Int = AiConfig.IMG_SIZE, stride: Int = AiConfig.STRIDE): Params {
        // 关键：r / newW / newH / dw / dh 全程用 Double，保留 .5 的小数，
        // 否则整数除法会把 10.5 截断成 10，导致 top+bottom 少算 1、输出尺寸不是 32 的倍数，
        // 进而让 ONNX 输入 anchor 数不一致（推理直接错位/崩溃）。
        val r = kotlin.math.min(target.toDouble() / srcH, target.toDouble() / srcW)
        val newW = pyRound(srcW * r)
        val newH = pyRound(srcH * r)
        var dw = target - newW
        var dh = target - newH
        // auto=True：最小矩形，按 stride 取余
        dw %= stride
        dh %= stride
        val dwF = dw / 2.0
        val dhF = dh / 2.0
        val top = pyRound(dhF - 0.1)
        val bottom = pyRound(dhF + 0.1)
        val left = pyRound(dwF - 0.1)
        val right = pyRound(dwF + 0.1)
        return Params(r.toFloat(), newW, newH, top, bottom, left, right, left + newW + right, top + newH + bottom)
    }

    /** 把源图（ARGB 像素）letterbox 到 target×target，返回目标像素与尺寸 */
    fun apply(src: IntArray, srcW: Int, srcH: Int, target: Int = AiConfig.IMG_SIZE, stride: Int = AiConfig.STRIDE): LetterboxImage {
        val p = computeParams(srcW, srcH, target, stride)
        val resized = bilinearResize(src, srcW, srcH, p.newW, p.newH)
        val out = IntArray(p.outW * p.outH) { AiConfig.PAD_VALUE or (AiConfig.PAD_VALUE shl 8) or (AiConfig.PAD_VALUE shl 16) or (0xFF shl 24) }
        var dst = 0
        for (y in 0 until p.outH) {
            var sx = 0
            for (x in 0 until p.outW) {
                if (y in p.top until p.top + p.newH && x in p.left until p.left + p.newW) {
                    out[dst] = resized[(y - p.top) * p.newW + (x - p.left)]
                }
                dst++
            }
        }
        return LetterboxImage(out, p.outW, p.outH, p)
    }

    data class LetterboxImage(
        val pixels: IntArray,
        val width: Int,
        val height: Int,
        val params: Params?
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false
            other as LetterboxImage
            return width == other.width && height == other.height && pixels.contentEquals(other.pixels)
        }

        override fun hashCode(): Int {
            var result = pixels.contentHashCode()
            result = 31 * result + width
            result = 31 * result + height
            return result
        }
    }

    /** 双线性插值，与 cv2.INTER_LINEAR 等价（定点 10 bit 去偏） */
    internal fun bilinearResize(src: IntArray, srcW: Int, srcH: Int, dstW: Int, dstH: Int): IntArray {
        val out = IntArray(dstW * dstH)
        val scaleX = srcW.toFloat() / dstW
        val scaleY = srcH.toFloat() / dstH
        for (y in 0 until dstH) {
            var fy = (y + 0.5f) * scaleY - 0.5f
            var sy = floor(fy.toDouble()).toInt()
            fy -= sy.toFloat()
            if (sy < 0) { sy = 0; fy = 0f }
            if (sy >= srcH - 1) { sy = (srcH - 2).coerceAtLeast(0); fy = 1f }
            val iy = pyRound(fy * 32.0).coerceIn(0, 32)
            val iy0 = 32 - iy

            for (x in 0 until dstW) {
                var fx = (x + 0.5f) * scaleX - 0.5f
                var sx = floor(fx.toDouble()).toInt()
                fx -= sx.toFloat()
                if (sx < 0) { sx = 0; fx = 0f }
                if (sx >= srcW - 1) { sx = (srcW - 2).coerceAtLeast(0); fx = 1f }
                val ix = pyRound(fx * 32.0).coerceIn(0, 32)
                val ix0 = 32 - ix

                val p00 = src[sy * srcW + sx]
                val p10 = src[sy * srcW + (sx + 1).coerceAtMost(srcW - 1)]
                val p01 = src[(sy + 1).coerceAtMost(srcH - 1) * srcW + sx]
                val p11 = src[(sy + 1).coerceAtMost(srcH - 1) * srcW + (sx + 1).coerceAtMost(srcW - 1)]

                val r = bilinearChannel(p00 shr 16 and 0xFF, p10 shr 16 and 0xFF, p01 shr 16 and 0xFF, p11 shr 16 and 0xFF, ix0, ix, iy0, iy)
                val g = bilinearChannel(p00 shr 8 and 0xFF, p10 shr 8 and 0xFF, p01 shr 8 and 0xFF, p11 shr 8 and 0xFF, ix0, ix, iy0, iy)
                val b = bilinearChannel(p00 and 0xFF, p10 and 0xFF, p01 and 0xFF, p11 and 0xFF, ix0, ix, iy0, iy)
                out[y * dstW + x] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }

    private fun bilinearChannel(
        v00: Int, v10: Int, v01: Int, v11: Int,
        ix0: Int, ix: Int, iy0: Int, iy: Int
    ): Int {
        val w00 = ix0 * iy0
        val w10 = ix * iy0
        val w01 = ix0 * iy
        val w11 = ix * iy
        val acc = v00 * w00 + v10 * w10 + v01 * w01 + v11 * w11 + 512
        return (acc shr 10).coerceIn(0, 255)
    }

    /** ARGB 像素 -> NCHW float32（RGB 通道顺序，/255），与 Ultralytics 预处理一致 */
    fun toNchwFloat(pixels: IntArray, width: Int, height: Int, mean: FloatArray = floatArrayOf(0f, 0f, 0f), std: FloatArray = floatArrayOf(1f, 1f, 1f)): FloatArray {
        val n = width * height
        val out = FloatArray(3 * n)
        for (i in 0 until n) {
            val p = pixels[i]
            val r = (p shr 16 and 0xFF) / 255f
            val g = (p shr 8 and 0xFF) / 255f
            val b = (p and 0xFF) / 255f
            out[i] = (r - mean[0]) / std[0]
            out[n + i] = (g - mean[1]) / std[1]
            out[2 * n + i] = (b - mean[2]) / std[2]
        }
        return out
    }
}
