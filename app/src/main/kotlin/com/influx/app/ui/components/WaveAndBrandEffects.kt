package com.influx.app.ui.components

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.influx.app.ui.theme.LocalInfluxColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Luxury animated Royal Blue / Crisp White / Vibrant Red layered wave banner.
 * Automatically honors the Admin-controlled enableGradients and enableWaves toggles.
 */
@Composable
fun AnimatedBrandWaveHeader(
    modifier: Modifier = Modifier,
    height: Dp = 150.dp,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val ext = LocalInfluxColors.current
    val infinite = rememberInfiniteTransition(label = "brand_wave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )
    val shimmerX by infinite.animateFloat(
        initialValue = -0.3f,
        targetValue = 1.3f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "wave_shimmer"
    )

    val bgBrush = if (ext.enableGradients) {
        Brush.linearGradient(
            colors = listOf(ext.brandBlue, ext.primary, ext.accentRed.copy(alpha = 0.88f)),
            start = Offset(0f, 0f),
            end = Offset(1100f * shimmerX.coerceIn(0.4f, 1.3f), 500f)
        )
    } else {
        Brush.linearGradient(listOf(ext.brandBlue, ext.brandBlue))
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .background(bgBrush)
    ) {
        if (ext.enableWaves) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height

                // Back white translucent wave
                val path1 = Path().apply {
                    moveTo(0f, h * 0.72f)
                    var x = 0f
                    while (x <= w + 24f) {
                        val y = h * 0.72f + sin((x / w) * 2.2 * PI + phase).toFloat() * (h * 0.10f)
                        lineTo(x, y)
                        x += 24f
                    }
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(path1, color = Color.White.copy(alpha = 0.14f))

                // Accent red ribbon wave
                val path2 = Path().apply {
                    moveTo(0f, h * 0.84f)
                    var x = 0f
                    while (x <= w + 24f) {
                        val y = h * 0.84f + sin((x / w) * 2.8 * PI - phase * 1.2f).toFloat() * (h * 0.08f)
                        lineTo(x, y)
                        x += 24f
                    }
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(path2, color = ext.accentRed.copy(alpha = 0.25f))

                // Front crisp white subtle wave
                val path3 = Path().apply {
                    moveTo(0f, h * 0.91f)
                    var x = 0f
                    while (x <= w + 24f) {
                        val y = h * 0.91f + sin((x / w) * 1.8 * PI + phase * 0.9f + 1.1).toFloat() * (h * 0.06f)
                        lineTo(x, y)
                        x += 24f
                    }
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(path3, color = Color.White.copy(alpha = 0.22f))
            }
        }
        content()
    }
}

/**
 * Subtle decorative accent strip in Royal Blue -> White -> Red for top bars and card tops.
 */
@Composable
fun BrandTricolorStrip(modifier: Modifier = Modifier, height: Dp = 3.dp) {
    val ext = LocalInfluxColors.current
    val brush = if (ext.enableGradients) {
        Brush.horizontalGradient(
            listOf(ext.brandBlue, ext.primary, Color.White.copy(alpha = 0.85f), ext.accentRed)
        )
    } else {
        Brush.horizontalGradient(listOf(ext.primary, ext.primary))
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(brush)
    )
}

/**
 * Elevated glass/white card with optional royal-blue/red border tint.
 */
@Composable
fun BrandGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(18.dp),
    highlightAccent: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val ext = LocalInfluxColors.current
    val borderBrush = if (ext.enableGlass && highlightAccent) {
        Brush.linearGradient(
            listOf(ext.primary.copy(alpha = 0.45f), ext.accentRed.copy(alpha = 0.35f))
        )
    } else {
        Brush.linearGradient(
            listOf(ext.divider, ext.divider)
        )
    }
    Surface(
        modifier = modifier
            .clip(shape)
            .border(1.dp, borderBrush, shape),
        color = if (ext.enableGlass && ext.isDark) ext.cardBg.copy(alpha = 0.90f) else ext.cardBg,
        shape = shape,
        shadowElevation = if (ext.isDark) 0.dp else 2.dp
    ) {
        Column(content = content)
    }
}
