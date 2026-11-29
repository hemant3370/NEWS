package com.hemant.myfeed.ui

import androidx.activity.compose.LocalActivity

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val LightColors = lightColorScheme(
    primary = Color(0xFF335C42), onPrimary = Color.White,
    primaryContainer = Color(0xFFE0EAD9), onPrimaryContainer = Color(0xFF163523),
    background = Color(0xFFF7F5F0), onBackground = Color(0xFF20271F),
    surface = Color(0xFFFFFDF8), onSurface = Color(0xFF20271F),
    surfaceVariant = Color(0xFFECEEE5), onSurfaceVariant = Color(0xFF5D665A),
    outlineVariant = Color(0xFFD8DDCF), secondary = Color(0xFF335C42),
    secondaryContainer = Color(0xFFE0EAD9), onSecondaryContainer = Color(0xFF163523),
    surfaceContainer = Color(0xFFF0F1E9), surfaceContainerHigh = Color(0xFFECEEE5),
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFFB3D3A7), onPrimary = Color(0xFF20371E),
    primaryContainer = Color(0xFF324B30), onPrimaryContainer = Color(0xFFD6EDCB),
    background = Color(0xFF141B17), onBackground = Color(0xFFE5E9DD),
    surface = Color(0xFF1E2821), onSurface = Color(0xFFE5E9DD),
    surfaceVariant = Color(0xFF303B31), onSurfaceVariant = Color(0xFFBCC7B8),
    outlineVariant = Color(0xFF455144), secondary = Color(0xFFB3D3A7),
    secondaryContainer = Color(0xFF324B30), onSecondaryContainer = Color(0xFFD6EDCB),
    surfaceContainer = Color(0xFF253128), surfaceContainerHigh = Color(0xFF303B31),
)
private val EditorialTypography = Typography(
    headlineLarge = TextStyle(fontFamily = FontFamily.Serif, fontSize = 36.sp, lineHeight = 41.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontSize = 29.sp, lineHeight = 35.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontFamily = FontFamily.Serif, fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontSize = 17.sp, lineHeight = 27.sp),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 16.sp, letterSpacing = 1.5.sp, fontWeight = FontWeight.Bold),
)

@Composable
fun NewsTheme(mode: String = "System", content: @Composable () -> Unit) {
    val dark = mode == "Dark" || (mode == "System" && isSystemInDarkTheme())
    val activity = LocalActivity.current
    val view = LocalView.current
    SideEffect {
        if (activity != null && !view.isInEditMode) {
            WindowCompat.getInsetsController(activity.window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }
    MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, typography = EditorialTypography, content = content)
}
