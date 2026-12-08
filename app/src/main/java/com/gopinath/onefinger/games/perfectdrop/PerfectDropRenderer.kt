package com.gopinath.onefinger.games.perfectdrop

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit.centeredText
import com.gopinath.onefinger.games.RenderKit.hsv
import com.gopinath.onefinger.games.RenderKit.verticalBackground

object PerfectDropRenderer {
    private val Rail = Color(0xFFFDE68A)

    private fun blockColor(level: Int) = hsv(28f + level * 7f, 0.72f, 0.98f)

    fun DrawScope.render(g: PerfectDropLogic, text: TextMeasurer) {
        verticalBackground(Color(0xFF2E1065), Color(0xFFB45309))
        // Sun
        drawCircle(Color(0xFFFBBF24).copy(alpha = 0.18f), size.width * 0.45f, Offset(size.width * 0.5f, size.height * 0.95f))
        val lh = g.levelHeight
        // Keep the top of the stack around 60% of the screen height.
        val topLevel = g.stack.last().level
        val baseY = size.height * 0.62f
        fun yFor(level: Int): Float = baseY - (level - topLevel) * lh
        val radius = CornerRadius(lh * 0.18f)
        for (b in g.stack) {
            val y = yFor(b.level)
            if (y > size.height + lh) continue
            drawRoundRect(blockColor(b.level), Offset(b.left, y - lh), Size(b.width, lh * 0.94f), radius)
            drawRoundRect(Color.White.copy(alpha = 0.18f), Offset(b.left, y - lh), Size(b.width, lh * 0.22f), radius)
        }
        // Debris tumbling away
        for (d in g.debris) {
            val t = ((g.elapsedMs - d.atMs) / 900f).coerceIn(0f, 1f)
            val y = yFor(d.level) + t * t * size.height * 0.6f
            val x = d.left + d.dir * t * size.width * 0.15f
            rotate(d.dir * t * 50f, Offset(x + (d.right - d.left) / 2, y - lh / 2)) {
                drawRoundRect(blockColor(d.level).copy(alpha = 1f - t), Offset(x, y - lh), Size(d.right - d.left, lh * 0.94f), radius)
            }
        }
        // Crane rail and the moving block
        val railY = yFor(topLevel + 1) - g.railHeight
        drawLine(Rail.copy(alpha = 0.5f), Offset(0f, railY - lh * 1.2f), Offset(size.width, railY - lh * 1.2f), lh * 0.08f)
        if (g.phase != PerfectDropLogic.Phase.Landed) {
            val y = yFor(topLevel + 1) - g.fallHeight
            val cx = g.moverLeft + g.moverWidth / 2
            if (g.phase == PerfectDropLogic.Phase.Swinging) {
                drawLine(Rail, Offset(cx, railY - lh * 1.2f), Offset(cx, y - lh), lh * 0.05f)
                // Drop guide
                drawLine(Color.White.copy(alpha = 0.12f), Offset(g.moverLeft, y), Offset(g.moverLeft, yFor(topLevel)), lh * 0.03f)
                drawLine(Color.White.copy(alpha = 0.12f), Offset(g.moverLeft + g.moverWidth, y), Offset(g.moverLeft + g.moverWidth, yFor(topLevel)), lh * 0.03f)
            }
            drawRoundRect(blockColor(topLevel + 1), Offset(g.moverLeft, y - lh), Size(g.moverWidth, lh * 0.94f), radius)
            drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(g.moverLeft, y - lh), Size(g.moverWidth, lh * 0.22f), radius)
        }
        // Perfect flash
        val since = g.elapsedMs - g.lastPerfectAtMs
        if (since < 700) {
            val t = since / 700f
            val top = g.stack.last()
            drawRoundRect(
                Color.White.copy(alpha = (1 - t) * 0.8f), Offset(top.left - t * lh, yFor(top.level) - lh - t * lh * 0.5f),
                Size(top.width + 2 * t * lh, lh * (1 + t)), radius, style = androidx.compose.ui.graphics.drawscope.Stroke(lh * 0.08f),
            )
            centeredText(text, "PERFECT ×${PerfectDropLogic.multiplier(g.perfectStreak)}", Offset(size.width / 2, yFor(top.level) - lh * 3f - t * lh), color = Color.White, size = 22.sp, alpha = 1 - t)
        }
    }

    fun DrawScope.thumbnail(t: Float) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF4C1D95), Color(0xFFD97706))))
        val lh = size.height * 0.1f
        val widths = listOf(0.6f, 0.56f, 0.5f, 0.5f, 0.44f)
        widths.forEachIndexed { i, w ->
            val left = size.width * (0.5f - w / 2) + (if (i % 2 == 0) 0f else size.width * 0.02f)
            drawRoundRect(blockColor(i), Offset(left, size.height * 0.9f - (i + 1) * lh), Size(size.width * w, lh * 0.92f), CornerRadius(lh * 0.2f))
        }
        val x = size.width * (0.3f + 0.25f * (0.5f + 0.5f * kotlin.math.sin(t * 1.8f)))
        drawLine(Rail, Offset(x + size.width * 0.2f, 0f), Offset(x + size.width * 0.2f, size.height * 0.2f), lh * 0.06f)
        drawRoundRect(blockColor(6), Offset(x, size.height * 0.2f), Size(size.width * 0.4f, lh * 0.92f), CornerRadius(lh * 0.2f))
    }
}
