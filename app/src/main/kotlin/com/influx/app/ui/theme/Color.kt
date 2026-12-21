package com.influx.app.ui.theme

import androidx.compose.ui.graphics.Color

object AppColors {
    // ABOTALAL Signature Royal Blue, Crisp White & Vibrant Red Palette
    val Primary = Color(0xFF1565C0)      // Royal Blue
    val BrandBlue = Color(0xFF0D47A1)    // Deep Royal Blue
    val SkyBlue = Color(0xFF1E88E5)      // Vivid Blue
    val Accent = Color(0xFFD32F2F)       // Signature Vibrant Red
    val AccentBright = Color(0xFFEF4444) // Bright Crimson Red
    val PureWhite = Color(0xFFFFFFFF)

    val Success = Color(0xFF10B981)
    val Error = Color(0xFFD32F2F)
    val Warning = Color(0xFFF59E0B)
    val LivePurple = Color(0xFFD32F2F)
    val GreenQuick = Color(0xFF16A34A)
    val PurpleQuick = Color(0xFF1D4ED8)

    // Light palette (crisp white surfaces with subtle cool blue-tint background)
    val LightBackground = Color(0xFFF1F5FB)
    val LightCardBg = Color(0xFFFFFFFF)
    val LightTextMain = Color(0xFF0A192F)
    val LightTextSecondary = Color(0xFF526685)
    val LightDivider = Color(0x140D47A1)

    // Dark palette (deep navy-slate matching royal blue + red highlights)
    val DarkBackground = Color(0xFF0A1020)
    val DarkCardBg = Color(0xFF121B31)
    val DarkSurfaceVariant = Color(0xFF1A2744)
    val DarkTextMain = Color(0xFFF8FAFC)
    val DarkTextSecondary = Color(0xFF9FB2CE)
    val DarkDivider = Color(0x2260A5FA)

    fun parseHex(hex: String?, fallback: Color): Color {
        if (hex.isNullOrBlank()) return fallback
        val clean = hex.trim().removePrefix("#")
        return runCatching {
            when (clean.length) {
                6 -> Color(("FF$clean").toLong(16))
                8 -> Color(clean.toLong(16))
                else -> fallback
            }
        }.getOrDefault(fallback)
    }

    fun toHex(color: Color): String {
        val r = (color.red * 255).toInt().coerceIn(0, 255)
        val g = (color.green * 255).toInt().coerceIn(0, 255)
        val b = (color.blue * 255).toInt().coerceIn(0, 255)
        return String.format("#%02X%02X%02X", r, g, b)
    }
}
