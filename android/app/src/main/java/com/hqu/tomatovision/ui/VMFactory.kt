package com.hqu.tomatovision.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider

/**
 * 极简 ViewModel 工厂：本项目未引入 Hilt，避免额外依赖与编译风险。
 * 仅负责创建离线版 [AppViewModel]（内部持有 AIModelManager + HistoryStore）。
 */
@Suppress("UNCHECKED_CAST")
class AppVMFactory(private val appContext: Context) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(AppViewModel::class.java)) {
            return AppViewModel(appContext) as T
        }
        throw IllegalArgumentException("Unknown ViewModel: ${modelClass.name}")
    }
}
