package com.hqu.tomatovision.util

/**
 * 错误文案映射：把异常转换为用户可见的中文提示。
 * 对应原网页版 api.py 的 HTTP 错误码（invalid_image / unsupported_image / file_too_large 等）。
 */
object Errors {

    fun toMessage(e: Throwable): String {
        val msg = e.message ?: e.javaClass.simpleName
        return when {
            msg.contains("尚未就绪") || msg.contains("模型") && msg.contains("就绪") -> "模型尚未就绪，请稍候或重启应用。"
            msg.contains("尺寸过小") || msg.contains("至少") -> "图像尺寸过小，请选择更清晰的图片。"
            msg.contains("JPG") || msg.contains("PNG") || msg.contains("WEBP") || msg.contains("支持") ->
                "仅支持 JPG、PNG 和 WEBP 图像。"
            msg.contains("MB") || msg.contains("过大") || msg.contains("超过") -> "图像过大，请选择不超过 12MB 的图。"
            msg.contains("IllegalState") || msg.contains("Session") || msg.contains("ONNX") ->
                "模型加载失败，请检查安装包是否完整。"
            else -> "识别失败：${msg.take(60)}"
        }
    }

    const val MODEL_LOADING = "模型加载中，请稍候…"
    const val MODEL_ERROR = "模型加载失败"
    const val NETWORK_NONE = "本应用完全离线运行，无需联网。"
}
