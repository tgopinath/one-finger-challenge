package com.gopinath.onefinger.games

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.math.min

/** Small drawing helpers shared by the game renderers. */
object RenderKit {
    /** Set by the app to show in-game words in the chosen language (this file is also compiled for the web build). */
    var translate: (String) -> String = { it }

    fun DrawScope.verticalBackground(top: Color, bottom: Color) {
        drawRect(Brush.verticalGradient(listOf(top, bottom)))
    }

    /** A soft glow: a few translucent rings behind the solid circle. */
    fun DrawScope.glowCircle(color: Color, center: Offset, radius: Float, glow: Float = 0.9f) {
        drawCircle(Brush.radialGradient(listOf(color.copy(alpha = 0.35f * glow), Color.Transparent), center, radius * 2.2f), radius * 2.2f, center)
        drawCircle(color, radius, center)
    }

    fun DrawScope.centeredText(
        measurer: TextMeasurer,
        text: String,
        center: Offset,
        color: Color = Color.White,
        size: TextUnit = 18.sp,
        weight: FontWeight = FontWeight.Black,
        alpha: Float = 1f,
    ) {
        val layout = measurer.measure(translate(text), TextStyle(color = color, fontSize = size, fontWeight = weight, fontFeatureSettings = "tnum"))
        drawText(layout, topLeft = Offset(center.x - layout.size.width / 2f, center.y - layout.size.height / 2f), alpha = alpha.coerceIn(0f, 1f))
    }

    /** A faint dotted grid used by several arcade backdrops. */
    fun DrawScope.dotGrid(color: Color, spacing: Float, offsetY: Float = 0f) {
        val r = spacing * 0.05f
        var y = (offsetY % spacing) - spacing
        while (y < size.height + spacing) {
            var x = spacing / 2
            while (x < size.width) {
                drawCircle(color, r, Offset(x, y))
                x += spacing
            }
            y += spacing
        }
    }

    val DrawScope.unit: Float get() = min(size.width, size.height)

    fun radians(degrees: Double): Double = degrees * kotlin.math.PI / 180

    fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

    fun hsv(h: Float, s: Float, v: Float, a: Float = 1f): Color = Color.hsv(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f), a)

    fun DrawScope.roundRectShadow(color: Color, topLeft: Offset, size: Size, radius: Float) {
        drawRoundRect(color.copy(alpha = 0.25f), topLeft + Offset(0f, radius * 0.4f), size, androidx.compose.ui.geometry.CornerRadius(radius))
    }
}
