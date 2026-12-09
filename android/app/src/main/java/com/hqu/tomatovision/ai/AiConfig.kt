package com.hqu.tomatovision.ai

/**
 * 端侧推理常量。
 *
 * 所有阈值必须与 Python 后端保持一致：
 *   - CONF_THRES / IOU_THRES 对应 backend/config.py 的 MODEL_CONFIDENCE / MODEL_IOU
 *   - IMG_SIZE / PAD_VALUE / STRIDE 对应 ultralytics LetterBox(640, auto=True, stride=32, padding_value=114)
 *   - CLASS_OFFSET 对应 ultralytics non_max_suppression 的类感知 NMS 偏移（max_wh = 7680）
 */
object AiConfig {
    /** 置信度阈值，与后端 MODEL_CONFIDENCE 一致 */
    const val CONF_THRES = 0.35f

    /** NMS IoU 阈值，与后端 MODEL_IOU 一致 */
    const val IOU_THRES = 0.45f

    /** 检测模型基准尺寸 */
    const val IMG_SIZE = 640

    /** letterbox 填充灰度值（ultralytics 默认 114） */
    const val PAD_VALUE = 114

    /** letterbox 对齐步长（auto 最小矩形模式按 32 对齐） */
    const val STRIDE = 32

    /** 类感知 NMS 的类别偏移量（ultralytics max_wh） */
    const val CLASS_OFFSET = 7680f

    /** 单张图最大保留框数（ultralytics max_det 默认 300） */
    const val MAX_DET = 300

    /** 分类模型输入尺寸 */
    const val CLS_SIZE = 224

    /** 图像最小边（后端 model_service.py 要求 >= 32） */
    const val MIN_IMAGE_EDGE = 32

    /** 单图最大字节数（后端 max_upload_mb = 12） */
    const val MAX_IMAGE_BYTES = 12 * 1024 * 1024

    /** 检测模型文件名（打包在 assets 中） */
    const val DETECT_MODEL_FILE = "best_dynamic.onnx"

    /** 分类模型文件名（打包在 assets 中） */
    const val CLASSIFY_MODEL_FILE = "best_n_cls.onnx"
}
