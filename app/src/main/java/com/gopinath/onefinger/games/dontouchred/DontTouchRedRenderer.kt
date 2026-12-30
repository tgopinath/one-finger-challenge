package com.gopinath.onefinger.games.dontouchred

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit.centeredText
import com.gopinath.onefinger.games.RenderKit.glowCircle
import com.gopinath.onefinger.games.RenderKit.verticalBackground
import com.gopinath.onefinger.games.dontouchred.DontTouchRedLogic.Kind

object DontTouchRedRenderer {
    private val Green = Color(0xFF22C55E)
    private val Blue = Color(0xFF3B82F6)
    private val Red = Color(0xFFEF4444)

    fun color(k: Kind) = when (k) { Kind.Green -> Green; Kind.Blue -> Blue; Kind.Red -> Red }

    fun DrawScope.render(g: DontTouchRedLogic, text: TextMeasurer) {
        verticalBackground(Color(0xFF15161C), Color(0xFF0C0D11))
        val now = g.elapsedMs
        for (c in g.circles) {
            val p = c.progress(now)
            val grow = ((now - c.bornMs) / 160f).coerceIn(0f, 1f)
            val col = color(c.kind)
            val center = Offset(c.x, c.y)
            val r = c.radius * grow
            // Fade warning: circles blink in their last 25%.
            val alpha = if (p > 0.75f && c.kind != Kind.Red) (0.55f + 0.45f * kotlin.math.abs(kotlin.math.sin(now / 70f))) else 1f
            glowCircle(col.copy(alpha = alpha), center, r, glow = if (c.kind == Kind.Red) 1.3f else 0.8f)
            drawCircle(Color.White.copy(alpha = 0.22f * alpha), r * 0.45f, center - Offset(r * 0.25f, r * 0.25f))
            drawCircle(Color.White.copy(alpha = 0.6f), r * (1f - p) + r * 0.05f, center, style = Stroke(r * 0.06f))
        }
        for (b in g.bursts) {
            val t = ((now - b.atMs) / 500f).coerceIn(0f, 1f)
            val col = color(b.kind)
            for (i in 0 until 10) {
                val a = i * 36.0 * kotlin.math.PI / 180
                val d = size.minDimension * 0.12f * t
                drawCircle(col.copy(alpha = 1f - t), size.minDimension * 0.012f, Offset(b.x + kotlin.math.cos(a).toFloat() * d, b.y + kotlin.math.sin(a).toFloat() * d))
            }
            if (b.points > 0) centeredText(text, "+${b.points}", Offset(b.x, b.y - size.minDimension * 0.08f * t), size = 18.sp, alpha = 1f - t)
        }
        g.redHitAt?.let { (x, y) ->
            drawCircle(Red.copy(alpha = 0.35f), size.maxDimension, Offset(x, y))
        }
    }

    fun DrawScope.thumbnail(t: Float) {
        verticalBackground(Color(0xFF1B1D26), Color(0xFF0C0D11))
        val u = size.minDimension
        val items = listOf(Triple(0.3f, 0.35f, Green), Triple(0.72f, 0.42f, Blue), Triple(0.5f, 0.72f, Red), Triple(0.22f, 0.75f, Blue))
        items.forEachIndexed { i, (x, y, c) ->
            val s = 1f + 0.06f * kotlin.math.sin(t * 2.5f + i * 1.3f)
            glowCircle(c, Offset(x * size.width, y * size.height), u * (if (c == Red) 0.13f else 0.09f) * s, glow = 1.1f)
        }
    }
}
