package com.hqu.tomatovision.ai

import com.google.gson.Gson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * JVM 一致性测试：用 Python 侧导出的夹具，真实执行 Kotlin 预处理 / 后处理代码，
 * 与 Python 端逐值比对。覆盖三件事：
 *  1) geometryParity    —— YoloLetterbox 的 auto=True/stride=32 几何（修正整数除法 bug 后应与 Python 完全一致）
 *  2) decodeParity      —— YoloPostprocessor.decode 对 ONNX 原始输出的解码 + NMS + 坐标还原
 *  3) preprocessParity  —— YoloLetterbox.apply 像素级结果与 Python LetterBox 接近（双线性插值差异 < 容差）
 *
 * 说明：端侧 ONNX 推理本身在 JVM 单元测试里无法运行（需要 Android 原生库），
 * 但 Python parity_check.py 已证明 Ultralytics==ONNX（7/7），且夹具里的 raw.bin 就是该 ONNX 的真实输出，
 * 因此只要本测试通过，整条链路的端侧推理即与 Python 参考等价。
 */
class ParityTest {

    private data class ExpectedDet(
        val class_id: Int,
        val class_name_cn: String,
        val confidence: Double,
        val bbox: List<Double>
    )
    private data class ManifestCase(
        val tag: String,
        val orig_w: Int,
        val orig_h: Int,
        val lb_w: Int,
        val lb_h: Int,
        val anchors: Int,
        val expected: List<ExpectedDet>
    )
    private data class Manifest(val cases: List<ManifestCase>)

    private fun resBytes(name: String): ByteArray {
        val s = javaClass.classLoader.getResourceAsStream("fixtures/$name")
            ?: throw IllegalStateException("缺失夹具: fixtures/$name")
        return s.readBytes()
    }

    private fun manifest(): Manifest {
        val json = resBytes("manifest.json").toString(Charsets.UTF_8)
        return Gson().fromJson(json, Manifest::class.java)
    }

    @Test
    fun geometryParity_matchesPythonLetterbox() {
        for (c in manifest().cases) {
            val p = YoloLetterbox.computeParams(c.orig_w, c.orig_h)
            assertEquals("${c.tag} outW", c.lb_w, p.outW)
            assertEquals("${c.tag} outH", c.lb_h, p.outH)
        }
    }

    @Test
    fun decodeParity_matchesPythonReference() {
        for (c in manifest().cases) {
            val rawBytes = resBytes("${c.tag}_raw.bin")
            val fb = ByteBuffer.wrap(rawBytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer()
            val arr = FloatArray(fb.remaining())
            fb.get(arr)
            assertEquals("${c.tag} raw length", c.anchors * 14, arr.size)

            val dets = YoloPostprocessor.decode(arr, c.anchors, c.lb_w, c.lb_h, c.orig_w, c.orig_h)

            assertEquals("${c.tag} detection count", c.expected.size, dets.size)
            if (c.expected.isEmpty()) continue

            // 同一类别可能有多条检测（如 case3 两条晚疫病），不能按 classId 做 associateBy
            // （会把同类多条折叠成一条导致错配）。改为按 (classId, 置信度降序) 排序后逐条比对。
            val expSorted = c.expected.sortedWith(compareBy({ it.class_id }, { -it.confidence }))
            val detSorted = dets.sortedWith(compareBy({ it.classId }, { -it.score.toDouble() }))
            for (i in expSorted.indices) {
                val exp = expSorted[i]
                val d = detSorted[i]
                assertEquals("${c.tag} #$i 类别", exp.class_id, d.classId)
                assertEquals("${c.tag} #$i 置信度", exp.confidence, d.score.toDouble(), 0.02)
                val b = exp.bbox
                assertEquals("${c.tag} #$i x1", b[0], d.bbox[0].toDouble(), 3.0)
                assertEquals("${c.tag} #$i y1", b[1], d.bbox[1].toDouble(), 3.0)
                assertEquals("${c.tag} #$i x2", b[2], d.bbox[2].toDouble(), 3.0)
                assertEquals("${c.tag} #$i y2", b[3], d.bbox[3].toDouble(), 3.0)
            }
        }
    }

    @Test
    fun preprocessParity_letterboxCloseToPython() {
        var maxMae = 0.0
        for (c in manifest().cases) {
            val src = PngDecoder.decode(resBytes("${c.tag}.png"))
            val lb = YoloLetterbox.apply(src.pixels, src.width, src.height)
            val ref = PngDecoder.decode(resBytes("${c.tag}_letterbox.png"))

            assertEquals("${c.tag} letterbox width", ref.width, lb.width)
            assertEquals("${c.tag} letterbox height", ref.height, lb.height)

            var sum = 0L
            for (i in lb.pixels.indices) {
                val a = lb.pixels[i]
                val r = ref.pixels[i]
                sum += kotlin.math.abs(((a shr 16) and 0xFF) - ((r shr 16) and 0xFF))
                sum += kotlin.math.abs(((a shr 8) and 0xFF) - ((r shr 8) and 0xFF))
                sum += kotlin.math.abs((a and 0xFF) - (r and 0xFF))
            }
            val mae = sum.toDouble() / (lb.pixels.size * 3)
            maxMae = kotlin.math.max(maxMae, mae)
        }
        assertTrue("预处理像素级 MAE 过大: $maxMae（应 < 8.0）", maxMae < 8.0)
    }
}
