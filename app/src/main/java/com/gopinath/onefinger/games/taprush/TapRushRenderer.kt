package com.gopinath.onefinger.games.taprush

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit
import com.gopinath.onefinger.games.RenderKit.centeredText
import com.gopinath.onefinger.games.RenderKit.dotGrid
import com.gopinath.onefinger.games.RenderKit.glowCircle
import com.gopinath.onefinger.games.RenderKit.verticalBackground

object TapRushRenderer {
    private val Cyan = Color(0xFF22D3EE)
    private val Magenta = Color(0xFFE879F9)
    private val Skull = Color(0xFFEF4444)

    fun DrawScope.render(g: TapRushLogic, text: TextMeasurer) {
        verticalBackground(Color(0xFF0B1030), Color(0xFF1A0B2E))
        dotGrid(Color.White.copy(alpha = 0.05f), size.minDimension * 0.08f)
        val now = g.elapsedMs
        for (t in g.targets) {
            val life = 1f - t.progress(now)
            val born = ((now - t.bornMs) / 120f).coerceIn(0f, 1f)
            val r = t.radius * (0.4f + 0.6f * born) * (0.55f + 0.45f * life)
            val c = Offset(t.x, t.y)
            if (t.danger) {
                glowCircle(Skull, c, r)
                drawCircle(Color(0xFF7F1D1D), r * 0.78f, c)
                // Danger glyph: an X with spikes around the rim.
                val k = r * 0.38f
                drawLine(Color.White, c + Offset(-k, -k), c + Offset(k, k), r * 0.16f, StrokeCap.Round)
                drawLine(Color.White, c + Offset(k, -k), c + Offset(-k, k), r * 0.16f, StrokeCap.Round)
                for (i in 0 until 8) {
                    val a = RenderKit.radians(i * 45.0 + now / 8.0)
                    val o = Offset(kotlin.math.cos(a).toFloat(), kotlin.math.sin(a).toFloat())
                    drawLine(Skull, c + o * (r * 1.02f), c + o * (r * 1.25f), r * 0.1f, StrokeCap.Round)
                }
            } else {
                val color = if (t.id % 2 == 0) Cyan else Magenta
                glowCircle(color, c, r)
                drawCircle(Color.White, r * 0.62f, c)
                drawCircle(color, r * 0.4f, c)
                drawCircle(Color.White, r * 0.16f, c)
                // Remaining-time ring.
                drawArc(
                    Color.White.copy(alpha = 0.9f), -90f, 360f * life, false,
                    topLeft = c - Offset(r * 1.25f, r * 1.25f), size = Size(r * 2.5f, r * 2.5f),
                    style = Stroke(r * 0.09f, cap = StrokeCap.Round),
                )
            }
        }
        for (p in g.pops) {
            val t = ((now - p.atMs) / 600f).coerceIn(0f, 1f)
            val c = Offset(p.x, p.y)
            val color = if (p.good) Cyan else Skull
            drawCircle(color.copy(alpha = (1f - t) * 0.8f), p.radius * (1f + t * 1.2f), c, style = Stroke(p.radius * 0.12f * (1f - t)))
            centeredText(
                text, if (p.points > 0) "+${p.points}" else "${p.points}", c - Offset(0f, p.radius * (0.6f + t * 1.4f)),
                color = if (p.good) Color.White else Skull, size = 20.sp, alpha = 1f - t,
            )
        }
    }

    fun DrawScope.thumbnail(t: Float) {
        verticalBackground(Color(0xFF0B1030), Color(0xFF2A0B4A))
        dotGrid(Color.White.copy(alpha = 0.07f), size.minDimension * 0.14f)
        val u = size.minDimension
        val pts = listOf(Offset(0.28f, 0.38f) to Cyan, Offset(0.7f, 0.3f) to Magenta, Offset(0.55f, 0.7f) to Cyan)
        pts.forEachIndexed { i, (p, col) ->
            val pulse = 1f + 0.08f * kotlin.math.sin(t * 3f + i)
            val c = Offset(p.x * size.width, p.y * size.height)
            glowCircle(col, c, u * 0.11f * pulse)
            drawCircle(Color.White, u * 0.07f * pulse, c)
            drawCircle(col, u * 0.045f * pulse, c)
        }
        val s = Offset(size.width * 0.24f, size.height * 0.74f)
        glowCircle(Skull, s, u * 0.08f)
        drawLine(Color.White, s + Offset(-u * 0.03f, -u * 0.03f), s + Offset(u * 0.03f, u * 0.03f), u * 0.018f, StrokeCap.Round)
        drawLine(Color.White, s + Offset(u * 0.03f, -u * 0.03f), s + Offset(-u * 0.03f, u * 0.03f), u * 0.018f, StrokeCap.Round)
    }
}
