package com.hqu.tomatovision.data

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File

/**
 * 本地历史记录存储（完全离线，JSON 文件落库于 App 私有目录）。
 * 对应原网页版「识别历史」，原文仅存于浏览器内存，本 App 增强为持久化存储。
 */
class HistoryStore(private val context: Context) {

    private val file = File(context.filesDir, "history.json")
    private val gson = Gson()
    private val maxRecords = 50

    data class Record(
        val id: String,
        val createdAt: Long,
        val mode: String,        // "detect" / "classify"
        val summary: String,     // 例如 "早疫病 89.4%"
        val count: Int,          // 检测框数量（分类为 1）
        val detailJson: String   // DiseaseResult 或 ClassifyResult 的完整 JSON
    )

    fun load(): List<Record> {
        if (!file.exists()) return emptyList()
        return try {
            val type = object : TypeToken<List<Record>>() {}.type
            gson.fromJson<List<Record>>(file.readText(), type) ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun add(record: Record) {
        val list = (load() + record).takeLast(maxRecords)
        file.writeText(gson.toJson(list))
    }

    fun clear() {
        if (file.exists()) file.delete()
    }
}
