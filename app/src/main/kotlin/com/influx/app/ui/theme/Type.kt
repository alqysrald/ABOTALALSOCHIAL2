package com.influx.app.ui.theme

import android.graphics.Typeface
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.influx.app.R

object AppFonts {
    val Cairo = FontFamily(Font(R.font.cairo))
    val Tajawal = FontFamily(Font(R.font.tajawal))
    val ReadexPro = FontFamily(Font(R.font.readex_pro))
    val Almarai = FontFamily(Font(R.font.almarai))
    val Poppins = FontFamily(Font(R.font.poppins))

    data class FontOption(val key: String, val labelAr: String, val labelEn: String, val family: FontFamily)

    val options = listOf(
        FontOption("cairo", "القاهرة (Cairo)", "Cairo", Cairo),
        FontOption("tajawal", "تجوال (Tajawal)", "Tajawal", Tajawal),
        FontOption("readex_pro", "ريدكس برو (Readex Pro)", "Readex Pro", ReadexPro),
        FontOption("almarai", "المراعي (Almarai)", "Almarai", Almarai),
        FontOption("poppins", "بوبينز (Poppins)", "Poppins", Poppins),
        FontOption("system", "خط النظام", "System Default", FontFamily.Default)
    )

    fun resolve(fontKey: String?, customTypeface: Typeface? = null): FontFamily {
        if (fontKey == "custom" && customTypeface != null) {
            return FontFamily(customTypeface)
        }
        return when (fontKey?.lowercase()) {
            "tajawal" -> Tajawal
            "readex_pro" -> ReadexPro
            "almarai" -> Almarai
            "poppins" -> Poppins
            "system" -> FontFamily.Default
            else -> Cairo
        }
    }
}

fun buildInfluxTypography(fontFamily: FontFamily = AppFonts.Cairo): Typography = Typography(
    displaySmall = TextStyle(
        fontFamily = fontFamily,
        fontSize = 28.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 36.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = fontFamily,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = fontFamily,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = fontFamily,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 24.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = fontFamily,
        fontSize = 16.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 25.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = fontFamily,
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 21.sp
    ),
    bodySmall = TextStyle(
        fontFamily = fontFamily,
        fontSize = 12.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 17.sp
    ),
    labelMedium = TextStyle(
        fontFamily = fontFamily,
        fontSize = 12.sp,
        fontWeight = FontWeight.Medium,
        lineHeight = 17.sp
    ),
    labelSmall = TextStyle(
        fontFamily = fontFamily,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 14.sp
    )
)

val InfluxTypography = buildInfluxTypography(AppFonts.Cairo)
