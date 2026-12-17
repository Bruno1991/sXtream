package com.saile.sxtream.ui.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Paleta oficial Slate do sXtream (#F8FAFC, #EEF2F6, #334155, #64748B, #0F172A). */
object SlatePalette {
    val Slate50 = Color(0xFFF8FAFC)
    val Slate100 = Color(0xFFEEF2F6)
    val Slate500 = Color(0xFF64748B)
    val Slate700 = Color(0xFF334155)
    val Slate800 = Color(0xFF1E293B)
    val Slate900 = Color(0xFF0F172A)
    val Success = Color(0xFF16A34A)
    val Danger = Color(0xFFDC2626)
}

object SXtreamSpacing {
    val Xs = 4.dp
    val Sm = 8.dp
    val Md = 16.dp
    val Lg = 24.dp
    val Xl = 32.dp
    val TvSafeHorizontal = 48.dp
    val TvSafeVertical = 27.dp
}

private val LightColors = lightColorScheme(
    primary = SlatePalette.Slate700,
    onPrimary = SlatePalette.Slate50,
    primaryContainer = SlatePalette.Slate100,
    onPrimaryContainer = SlatePalette.Slate900,
    secondary = SlatePalette.Slate500,
    onSecondary = SlatePalette.Slate50,
    background = SlatePalette.Slate50,
    onBackground = SlatePalette.Slate900,
    surface = SlatePalette.Slate100,
    onSurface = SlatePalette.Slate900,
    surfaceVariant = SlatePalette.Slate100,
    onSurfaceVariant = SlatePalette.Slate500,
    outline = SlatePalette.Slate500,
    error = SlatePalette.Danger,
    onError = SlatePalette.Slate50,
)

private val DarkColors = darkColorScheme(
    primary = SlatePalette.Slate50,
    onPrimary = SlatePalette.Slate900,
    primaryContainer = SlatePalette.Slate700,
    onPrimaryContainer = SlatePalette.Slate50,
    secondary = SlatePalette.Slate500,
    onSecondary = SlatePalette.Slate50,
    background = SlatePalette.Slate900,
    onBackground = SlatePalette.Slate50,
    surface = SlatePalette.Slate800,
    onSurface = SlatePalette.Slate50,
    surfaceVariant = SlatePalette.Slate700,
    onSurfaceVariant = SlatePalette.Slate100,
    outline = SlatePalette.Slate500,
    error = SlatePalette.Danger,
    onError = SlatePalette.Slate50,
)

private val SXtreamTypography = Typography(
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
)

@Composable
fun SXtreamTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = SXtreamTypography,
        content = content,
    )
}
