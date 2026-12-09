package com.hqu.tomatovision.data

import com.hqu.tomatovision.ai.DiseaseCatalog
import com.hqu.tomatovision.ai.Severity

/** 定位框（原图像素坐标） */
data class BoundingBox(
    val x1: Float, val y1: Float, val x2: Float, val y2: Float
) {
    fun areaRatio(imageWidth: Int, imageHeight: Int): Float {
        val a = maxOf(0f, x2 - x1) * maxOf(0f, y2 - y1)
        val total = (imageWidth * imageHeight).toFloat()
        return if (total <= 0f) 0f else a / total
    }
}

/** 单条病害检测结果 */
data class DetectedObject(
    val classId: Int,
    val nameZh: String,
    val nameEn: String,
    val colorHex: String,
    val colorArgb: Long,
    val confidence: Float,
    val severity: String,
    val advice: String,
    val bbox: BoundingBox
)

/** 病害检测完整结果（对应原网页 /api/predict 的业务语义） */
data class DiseaseResult(
    val requestId: String,
    val fileName: String,
    val imageWidth: Int,
    val imageHeight: Int,
    val modelLabel: String,
    val inferenceMs: Long,
    val count: Int,
    val top: DetectedObject?,
    val predictions: List<DetectedObject>
)

/** 整图分类结果 */
data class ClassifyResult(
    val classId: Int,
    val nameZh: String,
    val nameEn: String,
    val confidence: Float,
    val colorHex: String,
    val colorArgb: Long,
    val advice: String
)

/** 未实现功能的占位结果（诚实声明，不伪造） */
data class NotImplementedResult(
    val feature: String,
    val reason: String
)

/** 根据检测原始结果构建前端的 DetectedObject 列表 */
fun buildDetections(
    detections: List<com.hqu.tomatovision.ai.YoloPostprocessor.RawDetection>,
    imageWidth: Int,
    imageHeight: Int,
    useClassifier: Boolean
): List<DetectedObject> {
    return detections.map { d ->
        val info = DiseaseCatalog.info(d.classId, useClassifier)
        val bbox = BoundingBox(d.bbox[0], d.bbox[1], d.bbox[2], d.bbox[3])
        DetectedObject(
            classId = d.classId,
            nameZh = info.nameZh,
            nameEn = info.nameEn,
            colorHex = info.colorHex,
            colorArgb = info.colorArgb,
            confidence = d.score,
            severity = Severity.fromAreaRatio(d.bbox, imageWidth, imageHeight, useClassifier),
            advice = info.advice,
            bbox = bbox
        )
    }.sortedByDescending { it.confidence }
}
