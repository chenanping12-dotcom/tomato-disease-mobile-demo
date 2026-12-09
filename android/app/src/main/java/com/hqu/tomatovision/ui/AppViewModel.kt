package com.hqu.tomatovision.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.google.gson.Gson
import com.hqu.tomatovision.ai.AIModelManager
import com.hqu.tomatovision.ai.ModelState
import com.hqu.tomatovision.data.ClassifyResult
import com.hqu.tomatovision.data.DiseaseResult
import com.hqu.tomatovision.data.HistoryStore
import com.hqu.tomatovision.data.NotImplementedResult
import com.hqu.tomatovision.util.Errors
import com.hqu.tomatovision.util.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 端侧离线识图的核心 ViewModel（取代旧的 C/S 版 RecognizeViewModel/SettingsViewModel/HistoryViewModel）。
 *
 * 它持有 [AIModelManager]（纯端侧 ONNX 推理，无任何网络依赖）与 [HistoryStore]（本地 JSON 历史），
 * 对外以单一 StateFlow 暴露识别状态机：
 *   IDLE -> IMAGE_SELECTED -> ANALYZING -> SUCCESS / NOT_IMPLEMENTED / ERROR
 *
 * 关于诚实性：果实成熟度识别 / 茎粗测量在原网页版中从未实现（无前端、无后端、无权重），
 * 因此 MATURITY / STEM 模式调用 [AIModelManager.detectMaturity] / [AIModelManager.detectStem]
 * 返回 [NotImplementedResult]，界面如实展示「未实现」，绝不伪造结果。
 */
class AppViewModel(private val appContext: Context) : AndroidViewModel(appContext.applicationContext as Application) {

    enum class Mode { DETECT, CLASSIFY, MATURITY, STEM }

    enum class Status { IDLE, IMAGE_SELECTED, ANALYZING, SUCCESS, NOT_IMPLEMENTED, ERROR }

    data class UiState(
        val status: Status = Status.IDLE,
        val bitmap: Bitmap? = null,
        val fileName: String = "capture",
        val mode: Mode = Mode.DETECT,
        val disease: DiseaseResult? = null,
        val classify: ClassifyResult? = null,
        val notImpl: NotImplementedResult? = null,
        val error: String? = null
    )

    private val gson = Gson()
    private val ai = AIModelManager(appContext)
    private val historyStore = HistoryStore(appContext)

    /** 模型加载 / 就绪状态机，供首页与设置页展示。 */
    val modelState: StateFlow<ModelState> = ai.state

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _history = MutableStateFlow<List<HistoryStore.Record>>(emptyList())
    val history: StateFlow<List<HistoryStore.Record>> = _history.asStateFlow()

    private val timeFmt = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)

    init {
        // 首次启动在后台线程加载 ONNX 权重并建立 ORT Session，避免阻塞 UI 线程。
        viewModelScope.launch(Dispatchers.IO) { ai.initialize() }
        reloadHistory()
    }

    fun setMode(mode: Mode) {
        if (_state.value.status == Status.ANALYZING) return
        _state.value = UiState(mode = mode)
    }

    fun onImagePicked(context: Context, uri: Uri) {
        if (_state.value.status == Status.ANALYZING) return
        val mode = _state.value.mode
        viewModelScope.launch {
            _state.value = UiState(mode = mode)
            try {
                val bmp = withContext(Dispatchers.IO) { ImageUtils.loadBitmap(context, uri) }
                if (bmp == null) {
                    _state.value = UiState(mode = mode, status = Status.ERROR, error = "无法读取该图片，请更换一张")
                } else {
                    _state.value = UiState(
                        mode = mode,
                        status = Status.IMAGE_SELECTED,
                        bitmap = bmp,
                        fileName = "img_${System.currentTimeMillis()}"
                    )
                }
            } catch (e: Exception) {
                _state.value = UiState(mode = mode, status = Status.ERROR, error = Errors.toMessage(e))
            }
        }
    }

    fun clearImage() {
        if (_state.value.status == Status.ANALYZING) return
        _state.value = UiState(mode = _state.value.mode)
    }

    fun analyze() {
        val snap = _state.value
        if (snap.status == Status.ANALYZING) return
        val bmp = snap.bitmap
        if (bmp == null) {
            _state.value = snap.copy(status = Status.ERROR, error = "请先选择一张图片")
            return
        }
        if (!ai.isReady()) {
            _state.value = snap.copy(status = Status.ERROR, error = "模型尚未就绪，请稍候或重启应用")
            return
        }
        val mode = snap.mode
        val fileName = snap.fileName
        viewModelScope.launch {
            _state.value = snap.copy(status = Status.ANALYZING, error = null)
            try {
                when (mode) {
                    Mode.DETECT -> {
                        val r = withContext(Dispatchers.IO) { ai.detectDisease(bmp, fileName) }
                        _state.value = snap.copy(status = Status.SUCCESS, disease = r, classify = null, notImpl = null)
                        persistDisease(r)
                    }
                    Mode.CLASSIFY -> {
                        val r = withContext(Dispatchers.IO) { ai.classify(bmp, fileName) }
                        _state.value = snap.copy(status = Status.SUCCESS, classify = r, disease = null, notImpl = null)
                        persistClassify(r)
                    }
                    Mode.MATURITY -> {
                        val r = ai.detectMaturity(bmp)
                        _state.value = snap.copy(status = Status.NOT_IMPLEMENTED, notImpl = r)
                    }
                    Mode.STEM -> {
                        val r = ai.detectStem(bmp)
                        _state.value = snap.copy(status = Status.NOT_IMPLEMENTED, notImpl = r)
                    }
                }
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _state.value = snap.copy(status = Status.ERROR, error = Errors.toMessage(e))
            }
        }
    }

    private fun persistDisease(r: DiseaseResult) {
        val top = r.top
        val summary = if (top != null) "${top.nameZh} ${(top.confidence * 100).toInt()}%" else "未检出病斑"
        val rec = HistoryStore.Record(
            id = System.nanoTime().toString(16),
            createdAt = System.currentTimeMillis(),
            mode = "detect",
            summary = summary,
            count = r.count,
            detailJson = gson.toJson(r)
        )
        historyStore.add(rec)
        reloadHistory()
    }

    private fun persistClassify(r: ClassifyResult) {
        val summary = "${r.nameZh} ${(r.confidence * 100).toInt()}%"
        val rec = HistoryStore.Record(
            id = System.nanoTime().toString(16),
            createdAt = System.currentTimeMillis(),
            mode = "classify",
            summary = summary,
            count = 1,
            detailJson = gson.toJson(r)
        )
        historyStore.add(rec)
        reloadHistory()
    }

    fun reloadHistory() {
        _history.value = historyStore.load()
    }

    fun clearHistory() {
        historyStore.clear()
        _history.value = emptyList()
    }

    /** 清理相机/压缩缓存图片（不影响识别历史）。 */
    fun clearCacheImages() {
        try {
            java.io.File(getApplication<android.app.Application>().cacheDir, "images").deleteRecursively()
        } catch (_: Exception) {
            // 清理失败不影响主流程
        }
    }

    fun formatTime(createdAt: Long): String = timeFmt.format(Date(createdAt))
}
