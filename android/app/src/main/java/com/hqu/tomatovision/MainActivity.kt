package com.hqu.tomatovision

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.hqu.tomatovision.ui.AppNav
import com.hqu.tomatovision.ui.theme.TomatoVisionTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // 完全离线：主题 + 端侧导航，不依赖任何后端或网络。
            TomatoVisionTheme {
                AppNav(applicationContext)
            }
        }
    }
}
