package com.hqu.tomatovision.ai

import android.content.Context
import android.graphics.Bitmap
import com.hqu.tomatovision.data.ClassifyResult
import com.hqu.tomatovision.data.DiseaseResult
import com.hqu.tomatovision.data.NotImplementedResult
import com.hqu.tomatovision.data.buildDetections
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.nio.FloatBuffer
import java.util.Collections

/**
 * 端侧 AI 推理管理器（完全离线）。
 *
 * 对外状态机：IDLE -> (initialize) -> MODEL_LOADING -> MODEL_READY -> (detect) -> INFERENCE_RUNNING
 *           -> INFERENCE_SUCCESS / INFERENCE_FAILED -> MODEL_READY -> (release) -> IDLE
 *
 * 对外接口严格按迁移要求实现：
 *   initialize() / isReady() / detectDisease() / detectMaturity() / detectStem() / release()
 *
 * 说明：detectMaturity / detectStem 对应的「果实成熟度识别」「茎粗测量」在原网页版中**从未实现**
 * （无前端入口、无后端接口、无权重文件），因此此处诚实返回 NotImplementedResult，绝不伪造结果。
 */
class AIModelManager(private val context: Context) {

    private val _state = MutableStateFlow(ModelState.IDLE)
    val state: StateFlow<ModelState> = _state

    var lastError: String? = null
        private set

    private var env: OrtEnvironment? = null
    private var detectSession: OrtSession? = null
    private var classifySession: OrtSession? = null
    private var detectModelPath: String? = null
    private var classifyModelPath: String? = null

    fun isReady(): Boolean = _state.value == ModelState.MODEL_READY

    /** 首次启动：把 assets 中的 ONNX 拷到内部存储并建立 ORT Session */
    fun initialize() {
        if (_state.value == ModelState.MODEL_LOADING || _state.value == ModelState.MODEL_READY) return
        _state.value = ModelState.MODEL_LOADING
        try {
            detectModelPath = ensureModel("models", AiConfig.DETECT_MODEL_FILE)
            classifyModelPath = ensureModel("models", AiConfig.CLASSIFY_MODEL_FILE)
            env = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions()
            // 移动端 ORT（ai.onnxruntime）的 addCPU 只接收 boolean（是否启用 arena 分配器），
            // 与桌面端 com.microsoft.onnxruntime 的 addCPU(int threads) 签名不同。
            opts.addCPU(true)
            detectSession = env!!.createSession(detectModelPath!!, opts)
            classifySession = env!!.createSession(classifyModelPath!!, opts)
            lastError = null
            _state.value = ModelState.MODEL_READY
        } catch (e: Exception) {
            e.printStackTrace()
            lastError = e.message ?: e.javaClass.simpleName
            _state.value = ModelState.MODEL_ERROR
            releaseSessions()
        }
    }

    private fun ensureModel(subDir: String, assetName: String): String {
        val outDir = File(context.filesDir, subDir)
        outDir.mkdirs()
        val outFile = File(outDir, assetName)
        if (!outFile.exists() || outFile.length() == 0L) {
            context.assets.open(assetName).use { input ->
                outFile.outputStream().use { output -> input.copyTo(output) }
            }
        }
        return outFile.absolutePath
    }

    /** 病害检测（主链路）：返回与网页版一致的结果 */
    fun detectDisease(bitmap: Bitmap, fileName: String = "capture"): DiseaseResult {
        val session = detectSession
            ?: throw IllegalStateException("模型尚未就绪，请先调用 initialize()")
        if (bitmap.width < AiConfig.MIN_IMAGE_EDGE || bitmap.height < AiConfig.MIN_IMAGE_EDGE) {
            throw IllegalArgumentException("图像尺寸过小（至少 ${AiConfig.MIN_IMAGE_EDGE}px）")
        }
        _state.value = ModelState.INFERENCE_RUNNING
        try {
            val (pixels, w, h) = bitmapToArgb(bitmap)
            val lb = YoloLetterbox.apply(pixels, w, h)
            val input = YoloLetterbox.toNchwFloat(lb.pixels, lb.width, lb.height)
            val t0 = System.currentTimeMillis()
            val raw = runDetect(session, input, lb.width, lb.height)
            val inferenceMs = System.currentTimeMillis() - t0
            val anchors = raw.size / 14
            val detections = YoloPostprocessor.decode(raw, anchors, lb.width, lb.height, w, h)
            val objs = buildDetections(detections, w, h, useClassifier = false)
            val top = objs.firstOrNull()
            _state.value = ModelState.INFERENCE_SUCCESS
            return DiseaseResult(
                requestId = System.nanoTime().toString(16).take(12),
                fileName = fileName,
                imageWidth = w,
                imageHeight = h,
                modelLabel = "YOLOv8s 检测模型 (best_dynamic.onnx)",
                inferenceMs = inferenceMs,
                count = objs.size,
                top = top,
                predictions = objs
            )
        } catch (e: Exception) {
            e.printStackTrace()
            lastError = e.message ?: e.javaClass.simpleName
            _state.value = ModelState.INFERENCE_FAILED
            throw e
        }
    }

    /** 整图分类（模型切换能力，对应网页版 best_n 分类模型） */
    fun classify(bitmap: Bitmap, fileName: String = "capture"): ClassifyResult {
        val session = classifySession
            ?: throw IllegalStateException("模型尚未就绪，请先调用 initialize()")
        _state.value = ModelState.INFERENCE_RUNNING
        try {
            val (pixels, w, h) = bitmapToArgb(bitmap)
            val input = ClassifyPreprocessor.toInput(pixels, w, h)
            val probs = runClassify(session, input)
            var bestC = 0
            var bestV = probs[0]
            for (i in probs.indices) if (probs[i] > bestV) { bestV = probs[i]; bestC = i }
            val info = DiseaseCatalog.classifyInfo(bestC)
            _state.value = ModelState.INFERENCE_SUCCESS
            return ClassifyResult(
                classId = bestC,
                nameZh = info.nameZh,
                nameEn = info.nameEn,
                confidence = bestV,
                colorHex = info.colorHex,
                colorArgb = info.colorArgb,
                advice = info.advice
            )
        } catch (e: Exception) {
            e.printStackTrace()
            lastError = e.message ?: e.javaClass.simpleName
            _state.value = ModelState.INFERENCE_FAILED
            throw e
        }
    }

    /** 果实成熟度识别：原网页版未实现，无对应模型，诚实返回未实现（不伪造） */
    fun detectMaturity(bitmap: Bitmap): NotImplementedResult =
        NotImplementedResult(
            feature = "果实成熟度识别",
            reason = "原网页版未实现该功能，项目中无成熟度模型权重；本 App 不提供伪造结果。"
        )

    /** 茎粗测量：原网页版未实现，无对应模型，诚实返回未实现（不伪造） */
    fun detectStem(bitmap: Bitmap): NotImplementedResult =
        NotImplementedResult(
            feature = "茎粗测量",
            reason = "原网页版未实现该功能，项目中无茎粗测量模型权重；本 App 不提供伪造结果。"
        )

    private fun runDetect(session: OrtSession, input: FloatArray, w: Int, h: Int): FloatArray {
        val shape = longArrayOf(1, 3, h.toLong(), w.toLong())
        val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(input), shape)
        val inputName = session.inputNames.iterator().next()
        val results = session.run(Collections.singletonMap(inputName, tensor))
        try {
            val out = results[0].value as Array<Array<FloatArray>>
            val rows = out[0].size      // 14
            val cols = out[0][0].size   // anchors
            val flat = FloatArray(rows * cols)
            for (r in 0 until rows) {
                val row = out[0][r]
                for (c in 0 until cols) flat[r * cols + c] = row[c]
            }
            return flat
        } finally {
            results.close()
            tensor.close()
        }
    }

    private fun runClassify(session: OrtSession, input: FloatArray): FloatArray {
        val shape = longArrayOf(1, 3, AiConfig.CLS_SIZE.toLong(), AiConfig.CLS_SIZE.toLong())
        val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(input), shape)
        val inputName = session.inputNames.iterator().next()
        val results = session.run(Collections.singletonMap(inputName, tensor))
        try {
            val out = results[0].value as Array<FloatArray>
            return out[0]
        } finally {
            results.close()
            tensor.close()
        }
    }

    private fun bitmapToArgb(bitmap: Bitmap): Triple<IntArray, Int, Int> {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        return Triple(pixels, w, h)
    }

    /** 释放所有 ORT 资源，回到 IDLE */
    fun release() {
        releaseSessions()
        env?.close()
        env = null
        _state.value = ModelState.IDLE
    }

    private fun releaseSessions() {
        detectSession?.close(); detectSession = null
        classifySession?.close(); classifySession = null
    }
}
