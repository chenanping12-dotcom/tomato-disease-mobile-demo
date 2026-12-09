package com.hqu.tomatovision.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val PrimaryGreen = Color(0xFF0E7A4B)
val LeafGreen = Color(0xFF26A269)
val DeepInk = Color(0xFF10231B)
val MutedInk = Color(0xFF5A6B63)

private val LightColors = lightColorScheme(
    primary = PrimaryGreen,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDEBD9),
    onPrimaryContainer = Color(0xFF05331D),
    secondary = Color(0xFF2F7A5A),
    onSecondary = Color.White,
    background = Color(0xFFF5F8F6),
    onBackground = DeepInk,
    surface = Color.White,
    onSurface = DeepInk,
    surfaceVariant = Color(0xFFE7EFEA),
    onSurfaceVariant = MutedInk,
    error = Color(0xFFB3261E),
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF6BD6A0),
    onPrimary = Color(0xFF05331D),
    primaryContainer = Color(0xFF0B5133),
    onPrimaryContainer = Color(0xFFCDEBD9),
    secondary = Color(0xFF8FD3B4),
    onSecondary = Color(0xFF05331D),
    background = Color(0xFF0E1713),
    onBackground = Color(0xFFE4EFE9),
    surface = Color(0xFF15221C),
    onSurface = Color(0xFFE4EFE9),
    surfaceVariant = Color(0xFF1F3129),
    onSurfaceVariant = Color(0xFFA9C2B6),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005)
)

@Composable
fun TomatoVisionTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = Typography(),
        content = content
    )
}

/** 严重度 → 颜色，与后端 severity 取值对齐。 */
fun severityColor(severity: String?): Color = when (severity) {
    "重度" -> Color(0xFFD94F4F)
    "中度" -> Color(0xFFE09F3E)
    "轻度" -> Color(0xFF26A269)
    else -> MutedInk
}

/** 后端返回的 #RRGGBB 颜色字符串 → Compose Color，解析失败给默认值。 */
fun parseHexColor(value: String?, fallback: Color = LeafGreen): Color {
    if (value.isNullOrBlank()) return fallback
    return try {
        Color(android.graphics.Color.parseColor(value))
    } catch (e: Exception) {
        fallback
    }
}
