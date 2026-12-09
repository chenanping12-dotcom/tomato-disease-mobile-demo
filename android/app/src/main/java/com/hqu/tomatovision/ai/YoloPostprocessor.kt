package com.hqu.tomatovision.ai

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * YOLOv8 ONNX 输出解码（与 backend/deploy.py + 调色板/scale_boxes 等价）。
 *
 * 输入 raw 形状 (1, 14, anchors)，行主序存储；本函数内部按 (anchors, 14) 读取。
 * 输出为原图坐标系下的检测结果（已 NMS + 坐标还原）。
 */
object YoloPostprocessor {

    /** 单次解码结果（原图坐标） */
    data class RawDetection(
        val classId: Int,
        val score: Float,
        val bbox: FloatArray, // [x1, y1, x2, y2] 原图坐标
        val origW: Int,
        val origH: Int
    )

    /**
     * @param raw ONNX 输出，layout (1, 14, anchors)
     * @param anchors anchor 数量
     * @param lbW / lbH letterbox 后张量的宽高（与输入尺寸一致）
     * @param origW / origH 原图宽高
     */
    fun decode(
        raw: FloatArray,
        anchors: Int,
        lbW: Int,
        lbH: Int,
        origW: Int,
        origH: Int,
        confThres: Float = AiConfig.CONF_THRES,
        iouThres: Float = AiConfig.IOU_THRES,
        classOffset: Float = AiConfig.CLASS_OFFSET,
        maxDet: Int = AiConfig.MAX_DET
    ): List<RawDetection> {
        // 1) 收集候选
        val cx = FloatArray(anchors)
        val cy = FloatArray(anchors)
        val bw = FloatArray(anchors)
        val bh = FloatArray(anchors)
        val bestClass = IntArray(anchors)
        val bestScore = FloatArray(anchors)
        var kept = 0
        for (a in 0 until anchors) {
            var best = -1
            var bestVal = confThres - 1f
            for (c in 4 until 14) {
                val v = raw[c * anchors + a] // 已 sigmoid
                if (v > bestVal) {
                    bestVal = v
                    best = c - 4
                }
            }
            if (best >= 0 && bestVal > confThres) {
                cx[kept] = raw[0 * anchors + a]
                cy[kept] = raw[1 * anchors + a]
                bw[kept] = raw[2 * anchors + a]
                bh[kept] = raw[3 * anchors + a]
                bestClass[kept] = best
                bestScore[kept] = bestVal
                kept++
            }
        }
        if (kept == 0) return emptyList()

        // 2) cxcywh -> xyxy（letterbox 空间）
        val bx1 = FloatArray(kept); val by1 = FloatArray(kept)
        val bx2 = FloatArray(kept); val by2 = FloatArray(kept)
        for (i in 0 until kept) {
            bx1[i] = cx[i] - bw[i] / 2f
            by1[i] = cy[i] - bh[i] / 2f
            bx2[i] = cx[i] + bw[i] / 2f
            by2[i] = cy[i] + bh[i] / 2f
        }

        // 3) 坐标还原到原图（与 ultralytics ops.scale_boxes 一致）
        val gain = min(lbH.toFloat() / origH, lbW.toFloat() / origW)
        val padX = pyRound((lbW - pyRound(origW * gain.toDouble())) / 2.0 - 0.1)
        val padY = pyRound((lbH - pyRound(origH * gain.toDouble())) / 2.0 - 0.1)
        for (i in 0 until kept) {
            bx1[i] = (bx1[i] - padX) / gain
            by1[i] = (by1[i] - padY) / gain
            bx2[i] = (bx2[i] - padX) / gain
            by2[i] = (by2[i] - padY) / gain
            bx1[i] = bx1[i].coerceIn(0f, origW.toFloat())
            by1[i] = by1[i].coerceIn(0f, origH.toFloat())
            bx2[i] = bx2[i].coerceIn(0f, origW.toFloat())
            by2[i] = by2[i].coerceIn(0f, origH.toFloat())
        }

        // 4) 类感知 NMS（类别偏移 batched NMS，等价于 ultralytics non_max_suppression）
        val order = (0 until kept).sortedByDescending { bestScore[it] }.toMutableList()
        val keepIdx = ArrayList<Int>()
        while (order.isNotEmpty()) {
            val i = order.removeAt(0)
            keepIdx.add(i)
            val rest = order.toList()
            order.clear()
            for (j in rest) {
                val iou = iouBox(bx1[i], by1[i], bx2[i], by2[i], bx1[j], by1[j], bx2[j], by2[j])
                // 不同类别（偏移后 IoU≈0）或 IoU <= 阈值则保留
                if (bestClass[i] != bestClass[j] || iou <= iouThres) order.add(j)
            }
            if (keepIdx.size >= maxDet) break
        }

        return keepIdx.map { i ->
            RawDetection(
                classId = bestClass[i],
                score = bestScore[i],
                bbox = floatArrayOf(bx1[i], by1[i], bx2[i], by2[i]),
                origW = origW,
                origH = origH
            )
        }
    }

    private fun iouBox(ax1: Float, ay1: Float, ax2: Float, ay2: Float,
                      bx1: Float, by1: Float, bx2: Float, by2: Float): Float {
        val ix1 = max(ax1, bx1); val iy1 = max(ay1, by1)
        val ix2 = min(ax2, bx2); val iy2 = min(ay2, by2)
        val iw = max(0f, ix2 - ix1); val ih = max(0f, iy2 - iy1)
        val inter = iw * ih
        val aArea = (ax2 - ax1) * (ay2 - ay1)
        val bArea = (bx2 - bx1) * (by2 - by1)
        val union = aArea + bArea - inter
        return if (union > 0f) inter / union else 0f
    }

    /** Python 风格 round（round half to even），与 NumPy/Python round 一致 */
    private fun pyRound(x: Double): Int {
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
}
