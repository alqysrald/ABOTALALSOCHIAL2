package com.influx.app.ui.theme

import android.graphics.Typeface
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class DynamicBrandTheme(
    val appName: String = "ABOTALAL",
    val tagline: String = "منصة التواصل والمبدعين",
    val logoUrl: String = "",
    val primaryHex: String = "#1565C0",
    val secondaryHex: String = "#0D47A1",
    val accentHex: String = "#D32F2F",
    val fontFamilyKey: String = "cairo",
    val customFontUrl: String = "",
    val enableGradients: Boolean = true,
    val enableWaves: Boolean = true,
    val enableGlass: Boolean = true
)

data class InfluxExtendedColors(
    val isDark: Boolean,
    val cardBg: Color,
    val textMain: Color,
    val textSecondary: Color,
    val divider: Color,
    val primary: Color = AppColors.Primary,
    val brandBlue: Color = AppColors.BrandBlue,
    val accentRed: Color = AppColors.Accent,
    val success: Color = AppColors.Success,
    val error: Color = AppColors.Error,
    val warning: Color = AppColors.Warning,
    val enableGradients: Boolean = true,
    val enableWaves: Boolean = true,
    val enableGlass: Boolean = true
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

val LocalBrandTheme = staticCompositionLocalOf { DynamicBrandTheme() }

private val InfluxShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp)
)

@Composable
fun InfluxTheme(
    themeMode: String = "system", // "system", "light", "dark"
    brandTheme: DynamicBrandTheme = DynamicBrandTheme(),
    customTypeface: Typeface? = null,
    content: @Composable () -> Unit
) {
    val isDark = when (themeMode) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }

    val primaryColor = remember(brandTheme.primaryHex) { AppColors.parseHex(brandTheme.primaryHex, AppColors.Primary) }
    val secondaryColor = remember(brandTheme.secondaryHex) { AppColors.parseHex(brandTheme.secondaryHex, AppColors.BrandBlue) }
    val accentColor = remember(brandTheme.accentHex) { AppColors.parseHex(brandTheme.accentHex, AppColors.Accent) }

    val lightScheme = remember(primaryColor, secondaryColor, accentColor) {
        lightColorScheme(
            primary = primaryColor,
            onPrimary = Color.White,
            secondary = accentColor,
            onSecondary = Color.White,
            tertiary = secondaryColor,
            onTertiary = Color.White,
            background = AppColors.LightBackground,
            onBackground = AppColors.LightTextMain,
            surface = AppColors.LightCardBg,
            onSurface = AppColors.LightTextMain,
            surfaceVariant = Color(0xFFE7EFFA),
            onSurfaceVariant = AppColors.LightTextSecondary,
            error = accentColor,
            onError = Color.White,
            outlineVariant = AppColors.LightDivider
        )
    }

    val darkScheme = remember(primaryColor, secondaryColor, accentColor) {
        darkColorScheme(
            primary = primaryColor,
            onPrimary = Color.White,
            secondary = accentColor,
            onSecondary = Color.White,
            tertiary = secondaryColor,
            onTertiary = Color.White,
            background = AppColors.DarkBackground,
            onBackground = AppColors.DarkTextMain,
            surface = AppColors.DarkCardBg,
            onSurface = AppColors.DarkTextMain,
            surfaceVariant = AppColors.DarkSurfaceVariant,
            onSurfaceVariant = AppColors.DarkTextSecondary,
            error = accentColor,
            onError = Color.White,
            outlineVariant = AppColors.DarkDivider
        )
    }

    val typography = remember(brandTheme.fontFamilyKey, customTypeface) {
        buildInfluxTypography(AppFonts.resolve(brandTheme.fontFamilyKey, customTypeface))
    }

    val extended = remember(isDark, primaryColor, secondaryColor, accentColor, brandTheme) {
        if (isDark) {
            InfluxExtendedColors(
                isDark = true,
                cardBg = AppColors.DarkCardBg,
                textMain = AppColors.DarkTextMain,
                textSecondary = AppColors.DarkTextSecondary,
                divider = AppColors.DarkDivider,
                primary = primaryColor,
                brandBlue = secondaryColor,
                accentRed = accentColor,
                enableGradients = brandTheme.enableGradients,
                enableWaves = brandTheme.enableWaves,
                enableGlass = brandTheme.enableGlass
            )
        } else {
            InfluxExtendedColors(
                isDark = false,
                cardBg = AppColors.LightCardBg,
                textMain = AppColors.LightTextMain,
                textSecondary = AppColors.LightTextSecondary,
                divider = AppColors.LightDivider,
                primary = primaryColor,
                brandBlue = secondaryColor,
                accentRed = accentColor,
                enableGradients = brandTheme.enableGradients,
                enableWaves = brandTheme.enableWaves,
                enableGlass = brandTheme.enableGlass
            )
        }
    }

    CompositionLocalProvider(
        LocalInfluxColors provides extended,
        LocalBrandTheme provides brandTheme
    ) {
        MaterialTheme(
            colorScheme = if (isDark) darkScheme else lightScheme,
            typography = typography,
            shapes = InfluxShapes,
            content = content
        )
    }
}
