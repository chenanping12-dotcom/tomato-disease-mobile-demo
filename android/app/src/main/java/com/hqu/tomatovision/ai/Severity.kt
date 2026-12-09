package com.hqu.tomatovision.ai

/**
 * 严重程度分级。
 *
 * 规则逐行对应 Python 后端 backend/model_service.py：
 *   area_ratio = max(0, (x2-x1)*(y2-y1)) / (image.width * image.height)
 *   severity   = "待评估" if task == classify
 *                else "重度" if area_ratio >= 0.35
 *                else "中度" if area_ratio >= 0.15
 *                else "轻度"
 */
object Severity {

    const val SEVERE = "重度"
    const val MODERATE = "中度"
    const val MILD = "轻度"
    const val PENDING = "待评估"

    private const val SEVERE_RATIO = 0.35f
    private const val MODERATE_RATIO = 0.15f

    /**
     * @param bbox 原图坐标 [x1, y1, x2, y2]
     * @param imageWidth 原图宽
     * @param imageHeight 原图高
     * @param isClassification true 表示整图分类任务（无定位框）
     */
    fun fromAreaRatio(
        bbox: FloatArray,
        imageWidth: Int,
        imageHeight: Int,
        isClassification: Boolean = false
    ): String {
        if (isClassification) return PENDING
        val area = kotlin.math.max(0f, bbox[2] - bbox[0]) * kotlin.math.max(0f, bbox[3] - bbox[1])
        val total = (imageWidth * imageHeight).toFloat()
        if (total <= 0f) return PENDING
        val ratio = area / total
        return when {
            ratio >= SEVERE_RATIO -> SEVERE
            ratio >= MODERATE_RATIO -> MODERATE
            else -> MILD
        }
    }

    /** 分类结果的严重程度固定为「待评估」 */
    fun forClassification(): String = PENDING
}
