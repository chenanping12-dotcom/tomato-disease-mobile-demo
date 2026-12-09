package com.hqu.tomatovision.ai

/**
 * 病害知识库。
 *
 * 逐条对应 Python 后端 backend/disease_catalog.py 的 DISEASE_CATALOG / MODEL_CLASSES，
 * 顺序与 Ultralytics 检测模型 best.pt 的 10 个类别 id 严格一一对应（不可调整顺序）。
 */
data class DiseaseInfo(
    val id: String,
    val modelName: String,
    val nameZh: String,
    val nameEn: String,
    /** 十六进制颜色，如 #A7553A */
    val colorHex: String,
    val advice: String
) {
    /** #RRGGBB -> 0xAARRGGBB */
    val colorArgb: Long
        get() = (0xFF000000L or (colorHex.removePrefix("#").toLong(16)))
}

object DiseaseCatalog {

    /** 检测模型 10 个类别，索引即 class_id */
    val DETECT_CLASSES: List<DiseaseInfo> = listOf(
        DiseaseInfo("bacterial_spot", "Bacterial Spot", "细菌性斑点病", "Bacterial Spot", "#A7553A",
            "避免叶面喷水，清除病残体并做好工具消毒。"),
        DiseaseInfo("early_blight", "Early Blight", "早疫病", "Early Blight", "#E09F3E",
            "清除重病叶，降低叶面湿度并加强通风。"),
        DiseaseInfo("healthy", "Healthy", "健康", "Healthy", "#26A269",
            "叶片状态良好，维持当前水肥与通风管理。"),
        DiseaseInfo("late_blight", "Late Blight", "晚疫病", "Late Blight", "#D94F4F",
            "隔离病株并清除病残体，避免高湿环境扩散。"),
        DiseaseInfo("leaf_mold", "Leaf Mold", "叶霉病", "Leaf Mold", "#8B6F47",
            "加强温室通风控湿，及时摘除病叶。"),
        DiseaseInfo("leaf_miner", "Leaf Miner", "斑潜蝇", "Leaf Miner", "#B7791F",
            "清除受害叶片并监测成虫，按规范采取防治措施。"),
        DiseaseInfo("mosaic_virus", "Mosaic Virus", "花叶病毒病", "Mosaic Virus", "#789F4A",
            "隔离疑似病株，消毒工具并控制传毒害虫。"),
        DiseaseInfo("septoria", "Septoria", "斑枯病", "Septoria", "#B65C46",
            "清理落叶和病残体，减少雨水飞溅传播。"),
        DiseaseInfo("spider_mites", "Spider Mites", "红蜘蛛", "Spider Mites", "#D36B32",
            "检查叶背虫口密度，优先采用物理和生物防治。"),
        DiseaseInfo("yellow_leaf_curl_virus", "Yellow Leaf Curl Virus", "黄叶卷曲病毒病",
            "Yellow Leaf Curl Virus", "#C7A62D", "清除重病株，重点监测并控制烟粉虱。")
    )

    /**
     * 分类模型 best_n 的 8 个类别（索引即 class_id）。
     * 注意：分类模型相比检测模型少了 Leaf Miner 与 Spider Mites 两类，
     * 'tomato leaf' 对应健康。
     */
    val CLASSIFY_CLASSES: List<DiseaseInfo> = listOf(
        DiseaseInfo("bacterial_spot", "tomato bacterial leaf spot", "细菌性斑点病", "Bacterial Spot", "#A7553A",
            "避免叶面喷水，清除病残体并做好工具消毒。"),
        DiseaseInfo("early_blight", "tomato early blight", "早疫病", "Early Blight", "#E09F3E",
            "清除重病叶，降低叶面湿度并加强通风。"),
        DiseaseInfo("late_blight", "tomato late blight", "晚疫病", "Late Blight", "#D94F4F",
            "隔离病株并清除病残体，避免高湿环境扩散。"),
        DiseaseInfo("healthy", "tomato leaf", "健康", "Healthy", "#26A269",
            "叶片状态良好，维持当前水肥与通风管理。"),
        DiseaseInfo("leaf_mold", "tomato leaf mold", "叶霉病", "Leaf Mold", "#8B6F47",
            "加强温室通风控湿，及时摘除病叶。"),
        DiseaseInfo("mosaic_virus", "tomato mosaic virus", "花叶病毒病", "Mosaic Virus", "#789F4A",
            "隔离疑似病株，消毒工具并控制传毒害虫。"),
        DiseaseInfo("septoria", "tomato septoria leaf spot", "斑枯病", "Septoria", "#B65C46",
            "清理落叶和病残体，减少雨水飞溅传播。"),
        DiseaseInfo("yellow_leaf_curl_virus", "tomato yellow leaf curl virus", "黄叶卷曲病毒病",
            "Yellow Leaf Curl Virus", "#C7A62D", "清除重病株，重点监测并控制烟粉虱。")
    )

    /** 未知类别兜底，与后端 catalog_entry 的默认分支一致 */
    private val FALLBACK = DiseaseInfo(
        "unknown", "unknown", "未知类别", "Unknown", "#4C7A68",
        "请结合田间症状与专业植保意见进一步确认。"
    )

    fun detectInfo(classId: Int): DiseaseInfo =
        DETECT_CLASSES.getOrElse(classId) { FALLBACK }

    fun classifyInfo(classId: Int): DiseaseInfo =
        CLASSIFY_CLASSES.getOrElse(classId) { FALLBACK }

    fun info(classId: Int, useClassifier: Boolean): DiseaseInfo =
        if (useClassifier) classifyInfo(classId) else detectInfo(classId)
}
