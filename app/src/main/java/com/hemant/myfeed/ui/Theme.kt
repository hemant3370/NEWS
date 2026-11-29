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
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import com.hemant.myfeed.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// Newsprint palette: paper, ink, sepia rules and a crimson stamp colour; the night edition inverts paper and ink.
private val LightColors = lightColorScheme(
    primary = Color(0xFF8B2626), onPrimary = Color(0xFFF4EFE6),
    primaryContainer = Color(0xFFEBD9D0), onPrimaryContainer = Color(0xFF5A1414),
    background = Color(0xFFF4EFE6), onBackground = Color(0xFF1A1918),
    surface = Color(0xFFF4EFE6), onSurface = Color(0xFF1A1918),
    surfaceVariant = Color(0xFFEAE2D3), onSurfaceVariant = Color(0xFF5C5346),
    outline = Color(0xFF5C5346), outlineVariant = Color(0xFFC9BEAA),
    secondary = Color(0xFF5C5346), onSecondary = Color(0xFFF4EFE6),
    secondaryContainer = Color(0xFFE3D9C6), onSecondaryContainer = Color(0xFF1A1918),
    surfaceContainer = Color(0xFFEFE8DB), surfaceContainerHigh = Color(0xFFEAE2D3),
    surfaceContainerHighest = Color(0xFFE3D9C6), surfaceContainerLow = Color(0xFFF1EBE0),
)
private val DarkColors = darkColorScheme(
    primary = Color(0xFFE07A70), onPrimary = Color(0xFF2A0D0B),
    primaryContainer = Color(0xFF5A1C18), onPrimaryContainer = Color(0xFFF6D6D0),
    background = Color(0xFF1C1A17), onBackground = Color(0xFFEDE6D8),
    surface = Color(0xFF1C1A17), onSurface = Color(0xFFEDE6D8),
    surfaceVariant = Color(0xFF2A2621), onSurfaceVariant = Color(0xFFB3A690),
    outline = Color(0xFFB3A690), outlineVariant = Color(0xFF4A4339),
    secondary = Color(0xFFB3A690), onSecondary = Color(0xFF1C1A17),
    secondaryContainer = Color(0xFF3A342C), onSecondaryContainer = Color(0xFFEDE6D8),
    surfaceContainer = Color(0xFF24211D), surfaceContainerHigh = Color(0xFF2A2621),
    surfaceContainerHighest = Color(0xFF332E27), surfaceContainerLow = Color(0xFF201E1A),
)

private fun weight(res: Int, weight: Int, style: FontStyle = FontStyle.Normal) =
    Font(res, FontWeight(weight), style, variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val MastheadFont = FontFamily(Font(R.font.masthead_blackletter))
val HeadlineFont = FontFamily(weight(R.font.headline_oswald, 400), weight(R.font.headline_oswald, 500),
    weight(R.font.headline_oswald, 600), weight(R.font.headline_oswald, 700))
val BodyFont = FontFamily(weight(R.font.body_baskerville, 400), weight(R.font.body_baskerville, 700),
    weight(R.font.body_baskerville_italic, 400, FontStyle.Italic))

private val EditorialTypography = Typography(
    displayLarge = TextStyle(fontFamily = MastheadFont, fontSize = 42.sp, lineHeight = 48.sp),
    displayMedium = TextStyle(fontFamily = MastheadFont, fontSize = 32.sp, lineHeight = 38.sp),
    headlineLarge = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 36.sp),
    headlineMedium = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 30.sp),
    headlineSmall = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 26.sp),
    titleLarge = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 24.sp),
    titleMedium = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 20.sp),
    titleSmall = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp),
    bodyLarge = TextStyle(fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 26.sp),
    bodyMedium = TextStyle(fontFamily = BodyFont, fontSize = 14.sp, lineHeight = 21.sp),
    bodySmall = TextStyle(fontFamily = BodyFont, fontSize = 12.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 18.sp, letterSpacing = 1.sp),
    labelMedium = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 1.sp),
    labelSmall = TextStyle(fontFamily = HeadlineFont, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.5.sp),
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
