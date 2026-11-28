package com.colorhurry.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import com.colorhurry.core.Rgb
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal fun Rgb.toColor() = Color(r, g, b)

/** The ten LEDs of the board, clockwise from the top, as in the web shell. */
@Composable
fun LedRing(leds: List<Rgb>, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.aspectRatio(1f)) {
        val sizePx = min(size.width, size.height)
        val center = Offset(size.width / 2f, size.height / 2f)
        val radius = sizePx / 2f
        drawCircle(
            brush = Brush.radialGradient(
                listOf(Color(0xFF2A3542), Color(0xFF151C24), Color(0xFF0C1016)),
                center = center,
                radius = radius,
            ),
            radius = radius,
            center = center,
        )
        drawCircle(AppColors.RingBorder, radius - 1.5f, center, style = Stroke(width = 3f))
        drawCircle(Color(0xFF2A3542), radius * 0.18f, center)

        val ledR = sizePx * 0.06f
        val orbit = radius * 0.72f
        leds.forEachIndexed { i, rgb ->
            val angle = -PI / 2 + i * (2 * PI / leds.size)
            val pos = Offset(center.x + cos(angle).toFloat() * orbit, center.y + sin(angle).toFloat() * orbit)
            val fill = rgb.toColor()
            if (rgb != Rgb.OFF) {
                drawCircle(
                    Brush.radialGradient(listOf(fill.copy(alpha = 0.55f), Color.Transparent), pos, ledR * 2f),
                    ledR * 2f,
                    pos,
                )
            }
            drawCircle(if (rgb == Rgb.OFF) Color(0xFF111111) else fill, ledR, pos)
            drawCircle(AppColors.LedBorder, ledR, pos, style = Stroke(width = 1f))
        }
    }
}
