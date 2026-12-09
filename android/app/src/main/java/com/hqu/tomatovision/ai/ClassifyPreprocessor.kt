package com.hqu.tomatovision.ai

import kotlin.math.floor

/**
 * 分类模型预处理（与 ultralytics classify_transforms(224) 等价）。
 *
 * 链路：最短边缩放到 224（长边 = int(224*long/short)，截断取整）-> 中心裁剪 224×224 -> RGB /255 -> NCHW。
 * 注意：对应 ONNX 输出已内置 softmax，无需在端侧再做 softmax。
 */
object ClassifyPreprocessor {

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

    /** 中心裁剪后 224×224 的 ARGB 像素 */
    fun letterbox(src: IntArray, srcW: Int, srcH: Int, size: Int = AiConfig.CLS_SIZE): YoloLetterbox.LetterboxImage {
        val (rw, rh) = if (srcW <= srcH) {
            size to pyRound(224.0 * srcH / srcW)
        } else {
            pyRound(224.0 * srcW / srcH) to size
        }
        val resized = YoloLetterbox.bilinearResize(src, srcW, srcH, rw, rh)
        val left = (rw - size) / 2
        val top = (rh - size) / 2
        val out = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                out[y * size + x] = resized[(top + y) * rw + (left + x)]
            }
        }
        return YoloLetterbox.LetterboxImage(out, size, size, null)
    }

    /** 分类模型专用：直接返回 NCHW float（RGB /255） */
    fun toInput(src: IntArray, srcW: Int, srcH: Int, size: Int = AiConfig.CLS_SIZE): FloatArray {
        val img = letterbox(src, srcW, srcH, size)
        return YoloLetterbox.toNchwFloat(img.pixels, size, size)
    }
}
