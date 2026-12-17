package com.influx.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class InfluxExtendedColors(
    val isDark: Boolean,
    val cardBg: Color,
    val textMain: Color,
    val textSecondary: Color,
    val divider: Color,
    val primary: Color = AppColors.Primary,
    val brandBlue: Color = AppColors.BrandBlue,
    val success: Color = AppColors.Success,
    val error: Color = AppColors.Error,
    val warning: Color = AppColors.Warning
)

val LocalInfluxColors = staticCompositionLocalOf {
    InfluxExtendedColors(
        isDark = false,
        cardBg = AppColors.LightCardBg,
        textMain = AppColors.LightTextMain,
        textSecondary = AppColors.LightTextSecondary,
        divider = AppColors.LightDivider
    )
}

private val LightColorScheme = lightColorScheme(
    primary = AppColors.Primary,
    onPrimary = Color.White,
    secondary = AppColors.Accent,
    onSecondary = Color.White,
    background = AppColors.LightBackground,
    onBackground = AppColors.LightTextMain,
    surface = AppColors.LightCardBg,
    onSurface = AppColors.LightTextMain,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = AppColors.LightTextSecondary,
    error = AppColors.Error,
    onError = Color.White,
    outlineVariant = AppColors.LightDivider
)

private val DarkColorScheme = darkColorScheme(
    primary = AppColors.Primary,
    onPrimary = Color.White,
    secondary = AppColors.Accent,
    onSecondary = Color.White,
    background = AppColors.DarkBackground,
    onBackground = AppColors.DarkTextMain,
    surface = AppColors.DarkCardBg,
    onSurface = AppColors.DarkTextMain,
    surfaceVariant = AppColors.DarkSurfaceVariant,
    onSurfaceVariant = AppColors.DarkTextSecondary,
    error = AppColors.Error,
    onError = Color.White,
    outlineVariant = AppColors.DarkDivider
)

private val InfluxShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp)
)

@Composable
fun InfluxTheme(
    themeMode: String = "system", // "system", "light", "dark"
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }

    val extended = if (isDark) {
        InfluxExtendedColors(
            isDark = true,
            cardBg = AppColors.DarkCardBg,
            textMain = AppColors.DarkTextMain,
            textSecondary = AppColors.DarkTextSecondary,
            divider = AppColors.DarkDivider
        )
    } else {
        InfluxExtendedColors(
            isDark = false,
            cardBg = AppColors.LightCardBg,
            textMain = AppColors.LightTextMain,
            textSecondary = AppColors.LightTextSecondary,
            divider = AppColors.LightDivider
        )
    }

    CompositionLocalProvider(LocalInfluxColors provides extended) {
        MaterialTheme(
            colorScheme = if (isDark) DarkColorScheme else LightColorScheme,
            typography = InfluxTypography,
            shapes = InfluxShapes,
            content = content
        )
    }
}
