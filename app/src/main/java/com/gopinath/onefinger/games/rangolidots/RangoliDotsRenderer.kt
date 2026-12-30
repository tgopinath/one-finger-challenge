package com.gopinath.onefinger.games.rangolidots

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit.centeredText
import com.gopinath.onefinger.games.RenderKit.glowCircle
import com.gopinath.onefinger.games.RenderKit.hsv
import com.gopinath.onefinger.games.RenderKit.verticalBackground
import kotlin.math.cos
import kotlin.math.sin

object RangoliDotsRenderer {
    private val Chalk = Color(0xFFFFF7ED)

    private fun strokeColor(i: Int) = hsv(330f + i * 38f, 0.75f, 1f)

    /** A small flower drawn where a pattern stroke lands. */
    private fun DrawScope.petals(c: Offset, r: Float, color: Color, turn: Float) {
        for (k in 0 until 8) {
            val a = turn + k * kotlin.math.PI.toFloat() / 4f
            drawCircle(color.copy(alpha = 0.85f), r * 0.32f, c + Offset(cos(a) * r * 0.55f, sin(a) * r * 0.55f))
        }
        drawCircle(Color(0xFFFDE047), r * 0.3f, c)
    }

    fun DrawScope.render(g: RangoliDotsLogic, text: TextMeasurer) {
        verticalBackground(Color(0xFF3F1D0B), Color(0xFF1C0F08))
        val s = g.spacing
        val dotR = s * 0.11f
        val now = g.elapsedMs
        val sincePhase = now - g.phaseStartMs

        // Base kolam dots.
        for (d in g.dots) drawCircle(Chalk.copy(alpha = 0.75f), dotR, Offset(d.x, d.y))

        // Strokes the player has drawn so far (or the full rangoli when finished).
        val drawn = when (g.phase) {
            RangoliDotsLogic.Phase.Input -> g.entered
            RangoliDotsLogic.Phase.Result -> if (g.lastSuccess) g.pattern.size else g.entered
            else -> 0
        }
        for (i in 1 until drawn) {
            val a = g.dots[g.pattern[i - 1]]
            val b = g.dots[g.pattern[i]]
            drawLine(strokeColor(i), Offset(a.x, a.y), Offset(b.x, b.y), s * 0.07f, StrokeCap.Round)
        }
        for (i in 0 until drawn) {
            val d = g.dots[g.pattern[i]]
            petals(Offset(d.x, d.y), s * 0.32f, strokeColor(i), now / 900f + i)
        }

        // Show phase: light the current dot.
        val lit = g.litIndex
        if (lit >= 0) {
            val d = g.dots[g.pattern[lit]]
            glowCircle(strokeColor(lit), Offset(d.x, d.y), s * 0.26f)
            centeredText(text, "${lit + 1}", Offset(d.x, d.y), color = Color.White, size = 18.sp)
        }

        val msgY = size.height * 0.2f
        when (g.phase) {
            RangoliDotsLogic.Phase.Show -> centeredText(text, "Watch the pattern", Offset(size.width / 2, msgY), color = Color.White.copy(alpha = 0.8f), size = 20.sp)
            RangoliDotsLogic.Phase.Input -> {
                centeredText(text, "Your turn · ${g.entered}/${g.pattern.size}", Offset(size.width / 2, msgY), color = Color.White.copy(alpha = 0.8f), size = 20.sp)
                // Time left for the next dot.
                val left = ((g.inputDeadlineMs - now).toFloat() / RangoliDotsLogic.INPUT_TIMEOUT_MS).coerceIn(0f, 1f)
                if (left < 0.6f) {
                    val c = Offset(size.width / 2, msgY + size.height * 0.05f)
                    drawArc(Color(0xFFF87171), -90f, 360f * left, false, c - Offset(s * 0.12f, s * 0.12f), androidx.compose.ui.geometry.Size(s * 0.24f, s * 0.24f), style = Stroke(s * 0.04f))
                }
            }
            RangoliDotsLogic.Phase.Result -> {
                val t = (sincePhase / 800f).coerceIn(0f, 1f)
                if (g.lastSuccess) {
                    centeredText(text, "Beautiful! +${RangoliDotsLogic.bonusFor(g.pattern.size)}", Offset(size.width / 2, msgY), color = Color(0xFFFDE047), size = 26.sp, alpha = 1.3f - t)
                } else {
                    centeredText(text, "Wrong dot", Offset(size.width / 2, msgY), color = Color(0xFFF87171), size = 24.sp, alpha = 1.3f - t)
                    if (g.wrongDot >= 0) {
                        val d = g.dots[g.wrongDot]
                        drawCircle(Color(0xFFF87171), s * 0.22f, Offset(d.x, d.y), style = Stroke(s * 0.05f))
                    }
                    // Show where the right dot was.
                    if (g.entered < g.pattern.size) {
                        val d = g.dots[g.pattern[g.entered]]
                        drawCircle(Color(0xFF4ADE80), s * 0.22f, Offset(d.x, d.y), style = Stroke(s * 0.05f))
                    }
                }
            }
        }
    }

    fun DrawScope.thumbnail(t: Float) {
        verticalBackground(Color(0xFF7C2D12), Color(0xFF3F1D0B))
        val cx = size.width / 2
        val cy = size.height / 2
        val s = size.minDimension * 0.22f
        val k = s / 1.414f
        val pts = ArrayList<Offset>()
        for (i in 0..2) for (j in 0..2) pts += Offset(cx + (i - j) * k, cy + (i + j - 2) * k)
        for (p in pts) drawCircle(Chalk, s * 0.08f, p)
        val order = listOf(4, 1, 5, 7, 3, 1)
        val shown = ((t * 1.5f) % (order.size + 2)).toInt().coerceAtMost(order.size)
        for (i in 1 until shown) drawLine(strokeColor(i), pts[order[i - 1]], pts[order[i]], s * 0.08f, StrokeCap.Round)
        for (i in 0 until shown) petals(pts[order[i]], s * 0.3f, strokeColor(i), t + i)
    }
}
