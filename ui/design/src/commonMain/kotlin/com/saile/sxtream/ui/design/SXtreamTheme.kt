package com.saile.sxtream.ui.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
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

/** Superfícies e destaque do tema escuro: fundo quase preto para as capas aparecerem, azul-celeste para a ação. */
object SxColors {
    val Background = Color(0xFF0A0D14)
    val Surface = Color(0xFF141922)
    val SurfaceVariant = Color(0xFF1F2632)
    val Muted = Color(0xFF9AA7B8)
    val Accent = Color(0xFF38BDF8)
    val OnAccent = Color(0xFF04202E)
    val Star = Color(0xFFFBBF24)
    val Live = Color(0xFFD92D3A)
    val BrandBrush = Brush.horizontalGradient(listOf(Color(0xFF38BDF8), Color(0xFF818CF8)))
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
    surface = Color.White,
    onSurface = SlatePalette.Slate900,
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = SlatePalette.Slate500,
    outline = SlatePalette.Slate500,
    error = SlatePalette.Danger,
    onError = SlatePalette.Slate50,
)

private val DarkColors = darkColorScheme(
    primary = SxColors.Accent,
    onPrimary = SxColors.OnAccent,
    primaryContainer = SxColors.SurfaceVariant,
    onPrimaryContainer = SlatePalette.Slate50,
    secondary = SxColors.Muted,
    onSecondary = SxColors.Background,
    secondaryContainer = SxColors.SurfaceVariant,
    onSecondaryContainer = SlatePalette.Slate50,
    background = SxColors.Background,
    onBackground = SlatePalette.Slate50,
    surface = SxColors.Surface,
    onSurface = SlatePalette.Slate50,
    surfaceVariant = SxColors.SurfaceVariant,
    onSurfaceVariant = SxColors.Muted,
    outline = SlatePalette.Slate500,
    error = Color(0xFFF87171),
    onError = SxColors.Background,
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
