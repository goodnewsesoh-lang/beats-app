package com.beats.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.beats.app.data.ThemeMode

// Beats palette: deep aubergine for the night studio, amber and coral for the stage lights, teal for playback.
val Amber = Color(0xFFFFB84D)
val Coral = Color(0xFFFF6B8B)
val Teal = Color(0xFF4FD8C4)

private val Aubergine = Color(0xFF1B1126)
private val Plum = Color(0xFF271A36)
private val PlumHigh = Color(0xFF33234A)
private val Cream = Color(0xFFF4EDFA)
private val Muted = Color(0xFFB8A8CC)

private val DarkColors = darkColorScheme(
    primary = Amber,
    onPrimary = Color(0xFF2A1600),
    primaryContainer = Color(0xFF4A3000),
    onPrimaryContainer = Color(0xFFFFDDB0),
    secondary = Coral,
    onSecondary = Color(0xFF3A0016),
    secondaryContainer = Color(0xFF5A1530),
    onSecondaryContainer = Color(0xFFFFD9E1),
    tertiary = Teal,
    onTertiary = Color(0xFF00382F),
    tertiaryContainer = Color(0xFF00504A),
    onTertiaryContainer = Color(0xFFB4F2E8),
    background = Aubergine,
    onBackground = Cream,
    surface = Aubergine,
    onSurface = Cream,
    surfaceVariant = PlumHigh,
    onSurfaceVariant = Muted,
    outline = Color(0xFF7D6B94),
    outlineVariant = Color(0xFF3F2F56),
    surfaceContainerLowest = Color(0xFF150D1E),
    surfaceContainerLow = Color(0xFF21172E),
    surfaceContainer = Plum,
    surfaceContainerHigh = Color(0xFF2E2040),
    surfaceContainerHighest = PlumHigh,
    error = Color(0xFFFF8A80),
    onError = Color(0xFF410002),
    errorContainer = Color(0xFF5C1A1A),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFF9A5400),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDDB8),
    onPrimaryContainer = Color(0xFF2E1500),
    secondary = Color(0xFFB8335A),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD9E1),
    onSecondaryContainer = Color(0xFF3A0016),
    tertiary = Color(0xFF00695C),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFB4F2E8),
    onTertiaryContainer = Color(0xFF00201C),
    background = Color(0xFFFFF8F3),
    onBackground = Color(0xFF211A2B),
    surface = Color(0xFFFFF8F3),
    onSurface = Color(0xFF211A2B),
    surfaceVariant = Color(0xFFEFE3F5),
    onSurfaceVariant = Color(0xFF5B4B6B),
    outline = Color(0xFF8B7B9B),
    outlineVariant = Color(0xFFD9CCE3),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFBF1F6),
    surfaceContainer = Color(0xFFF6ECF3),
    surfaceContainerHigh = Color(0xFFF0E5EE),
    surfaceContainerHighest = Color(0xFFEADFE8),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val BeatsTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = (-0.3).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 21.sp,
    ),
)

@Composable
fun BeatsTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val view = LocalView.current
    SideEffect {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = BeatsTypography,
        content = content,
    )
}
