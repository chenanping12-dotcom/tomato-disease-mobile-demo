package com.hqu.tomatovision.ui

import android.content.Context
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.hqu.tomatovision.R
import com.hqu.tomatovision.ui.screens.HistoryScreen
import com.hqu.tomatovision.ui.screens.HomeScreen
import com.hqu.tomatovision.ui.screens.RecognizeScreen
import com.hqu.tomatovision.ui.screens.SettingsScreen

private data class BottomItem(
    val route: String,
    val labelRes: Int,
    val icon: ImageVector
)

/**
 * 端侧离线导航根。三个旧 ViewModel（C/S 版）已被合并为单一 [AppViewModel]，
 * 由 [AppVMFactory] 创建并挂在 Activity 作用域，跨页面共享状态。
 */
@Composable
fun AppNav(appContext: Context) {
    val nav = rememberNavController()
    val factory = remember(appContext) { AppVMFactory(appContext) }
    val vm: AppViewModel = viewModel(factory = factory)

    val backStackEntry by nav.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val items = listOf(
        BottomItem("home", R.string.tab_home, Icons.Default.Home),
        BottomItem("recognize", R.string.tab_recognize, Icons.Default.CameraAlt),
        BottomItem("history", R.string.tab_history, Icons.Default.History),
        BottomItem("settings", R.string.tab_settings, Icons.Default.Settings)
    )

    Scaffold(
        bottomBar = {
            if (items.any { it.route == currentRoute }) {
                NavigationBar {
                    items.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute == item.route,
                            onClick = {
                                if (currentRoute != item.route) {
                                    nav.navigate(item.route) {
                                        launchSingleTop = true
                                        restoreState = true
                                        popUpTo("home") { saveState = true }
                                    }
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = null) },
                            label = { Text(stringResource(item.labelRes)) }
                        )
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = "home",
            modifier = Modifier.padding(padding)
        ) {
            composable("home") {
                HomeScreen(
                    vm = vm,
                    onStart = { nav.navigate("recognize") },
                    onOpenHistory = { nav.navigate("history") }
                )
            }
            composable("recognize") {
                RecognizeScreen(vm = vm, onBack = { nav.popBackStack() })
            }
            composable("history") { HistoryScreen(vm) }
            composable("settings") { SettingsScreen(vm) }
        }
    }
}

private typealias NavController = NavHostController
