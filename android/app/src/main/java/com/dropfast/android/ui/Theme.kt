package com.dropfast.android.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dropfast.android.R
import com.dropfast.android.model.AccentTheme

object DropfastColors {
    // Exact Dropfast desktop palette (tubefast/src/ui.rs)
    val Base = Color(0xFF111112)
    val Panel = Color(0xFF0B0B0C)
    val Raised = Color(0xFF1C1C1E)
    val GlassPanel = Color(0x461C1C20)
    val GlassBar = Color(0x6E16161A)
    val GlassSticky = Color(0x981A1A1E)
    val GlassCard = Color(0x16FFFFFF)
    val GlassControl = Color(0x20FFFFFF)
    val GlassModal = Color(0xCC222228)
    val RimTop = Color(0x5AFFFFFF)
    val RimMid = Color(0x1DFFFFFF)
    val RimBottom = Color(0x2EFFFFFF)
    val EdgeOuter = Color(0x4D000000)
    val Text = Color(0xFFF5F2EE)
    val Muted = Color(0xD4D2D2D4)
    val Faint = Color(0xB2B2B2B4)
    var Accent by mutableStateOf(Color(0xFFEEEEF0))
        private set
    val OnAccent = Color(0xFF121214)
    val LiveGreen = Color(0xFF4EC286) // Reserved strictly for active online/connected indicators
    val WarnAmber = Color(0xFFE8B949)

    fun applyAccent(theme: AccentTheme) {
        Accent = Color(theme.colorHex)
    }
}

val DisplayFont = FontFamily(
    Font(R.font.big_shoulders_display_extrabold, FontWeight.ExtraBold)
)

val OnestFont = FontFamily(
    Font(R.font.onest_regular, FontWeight.Normal),
    Font(R.font.onest_medium, FontWeight.Medium),
    Font(R.font.onest_semibold, FontWeight.SemiBold)
)

private val DropfastColorScheme = darkColorScheme(
    primary = DropfastColors.Accent,
    onPrimary = DropfastColors.OnAccent,
    background = DropfastColors.Base,
    onBackground = DropfastColors.Text,
    surface = DropfastColors.Raised,
    onSurface = DropfastColors.Text,
    surfaceVariant = Color(0xFF232327),
    onSurfaceVariant = DropfastColors.Muted,
    secondary = DropfastColors.Accent,
    outline = DropfastColors.RimMid
)

private val DropfastTypography = Typography(
    displaySmall = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 36.sp, lineHeight = 40.sp, letterSpacing = 0.2.sp),
    headlineMedium = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 35.sp, letterSpacing = 0.2.sp),
    headlineSmall = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 26.sp, lineHeight = 31.sp, letterSpacing = 0.2.sp),
    titleLarge = TextStyle(fontFamily = DisplayFont, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 29.sp, letterSpacing = 0.3.sp),
    titleMedium = TextStyle(fontFamily = OnestFont, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontFamily = OnestFont, fontWeight = FontWeight.Normal, fontSize = 14.5.sp, lineHeight = 20.sp),
    bodyMedium = TextStyle(fontFamily = OnestFont, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 18.sp),
    bodySmall = TextStyle(fontFamily = OnestFont, fontWeight = FontWeight.Normal, fontSize = 11.5.sp, lineHeight = 15.sp),
    labelMedium = TextStyle(fontFamily = OnestFont, fontWeight = FontWeight.SemiBold, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = OnestFont, fontWeight = FontWeight.Medium, fontSize = 10.5.sp)
)

@Composable
fun DropfastTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DropfastColorScheme,
        typography = DropfastTypography,
        content = content
    )
}
