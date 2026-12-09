package com.hqu.tomatovision.ai

/**
 * 模型状态机。
 *
 * 状态流转：
 *   IDLE --initialize()--> MODEL_LOADING --> MODEL_READY
 *                                       \-> MODEL_ERROR
 *   MODEL_READY --detect*()--> INFERENCE_RUNNING --> INFERENCE_SUCCESS --> MODEL_READY
 *                                                \-> INFERENCE_FAILED --> MODEL_READY
 *   MODEL_READY --release()--> IDLE
 */
enum class ModelState {
    /** 未初始化 / 已释放 */
    IDLE,

    /** 正在从 assets 拷贝并加载模型权重 */
    MODEL_LOADING,

    /** 模型加载完成，可推理 */
    MODEL_READY,

    /** 模型加载失败（缺文件 / 权重损坏 / 运行时异常） */
    MODEL_ERROR,

    /** 正在执行推理 */
    INFERENCE_RUNNING,

    /** 推理成功 */
    INFERENCE_SUCCESS,

    /** 推理失败（图片无效 / 推理异常），模型仍可用 */
    INFERENCE_FAILED;

    val isBusy: Boolean
        get() = this == MODEL_LOADING || this == INFERENCE_RUNNING

    val isReady: Boolean
        get() = this == MODEL_READY || this == INFERENCE_SUCCESS || this == INFERENCE_FAILED
}
