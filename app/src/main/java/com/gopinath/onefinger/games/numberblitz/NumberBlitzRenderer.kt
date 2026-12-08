package com.gopinath.onefinger.games.numberblitz

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit.centeredText

object NumberBlitzRenderer {
    private val Tile = Color(0xFFF8FAFC)
    private val Ink = Color(0xFF1E1B4B)
    private val Next = Color(0xFF22D3EE)

    fun DrawScope.render(g: NumberBlitzLogic, text: TextMeasurer) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF312E81), Color(0xFF1E1B4B))))
        val wrongFlash = ((g.elapsedMs - g.lastWrongAtMs) / 250f).coerceIn(0f, 1f)
        if (wrongFlash < 1f) drawRect(Color(0xFFEF4444).copy(alpha = 0.3f * (1 - wrongFlash)))
        g.boardTimeFraction?.let { f ->
            val col = if (f < 0.25f) Color(0xFFEF4444) else Color(0xFFFBBF24)
            drawRect(col, Offset(0f, size.height - size.height * 0.008f), Size(size.width * f, size.height * 0.008f))
        }
        val r = g.tileRadius
        for (t in g.tiles) {
            val appear = ((g.elapsedMs - t.appearAtMs) / 140f)
            if (appear < 0f) continue
            val s = appear.coerceIn(0f, 1f)
            val c = Offset(t.x, t.y)
            if (t.cleared) {
                drawCircle(Color.White.copy(alpha = 0.06f), r, c)
                continue
            }
            val isNext = t.value == g.next
            val rr = r * (0.6f + 0.4f * s)
            drawRoundRect(Color.Black.copy(alpha = 0.25f), Offset(c.x - rr, c.y - rr + rr * 0.12f), Size(rr * 2, rr * 2), CornerRadius(rr * 0.45f))
            drawRoundRect(Tile, Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2), CornerRadius(rr * 0.45f))
            if (isNext) drawRoundRect(Next, Offset(c.x - rr, c.y - rr), Size(rr * 2, rr * 2), CornerRadius(rr * 0.45f), style = Stroke(rr * 0.1f))
            centeredText(text, t.value.toString(), c, color = Ink, size = if (t.value >= 10) 26.sp else 30.sp, alpha = s)
        }
    }

    fun DrawScope.thumbnail(t: Float) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF4338CA), Color(0xFF1E1B4B))))
        val r = size.minDimension * 0.11f
        val spots = listOf(Offset(0.28f, 0.32f), Offset(0.68f, 0.28f), Offset(0.5f, 0.62f), Offset(0.22f, 0.74f), Offset(0.78f, 0.72f))
        spots.forEachIndexed { i, p ->
            val c = Offset(p.x * size.width, p.y * size.height)
            val bob = kotlin.math.sin(t * 2f + i) * r * 0.06f
            drawRoundRect(Tile, Offset(c.x - r, c.y - r + bob), Size(r * 2, r * 2), CornerRadius(r * 0.45f))
            if (i == 0) drawRoundRect(Next, Offset(c.x - r, c.y - r + bob), Size(r * 2, r * 2), CornerRadius(r * 0.45f), style = Stroke(r * 0.14f))
        }
    }
}
