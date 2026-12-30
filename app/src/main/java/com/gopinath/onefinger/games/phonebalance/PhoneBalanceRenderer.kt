package com.gopinath.onefinger.games.phonebalance

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit.centeredText
import com.gopinath.onefinger.games.RenderKit.dotGrid
import com.gopinath.onefinger.games.RenderKit.lerp
import com.gopinath.onefinger.games.RenderKit.verticalBackground
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sin

object PhoneBalanceRenderer {
    private val Skin = Color(0xFFD4A373)
    private val Case = Color(0xFF8B5CF6)
    private val Screen = Color(0xFF0F172A)

    /** Phone standing on a fingertip at [tip], tilted [angle] degrees. */
    private fun DrawScope.phoneOnFinger(tip: Offset, ph: Float, angle: Float, buzzT: Float, danger: Float, nowMs: Long) {
        val pw = ph * 0.5f
        // Forearm and finger from the bottom of the screen.
        drawLine(Skin, Offset(tip.x, size.height + ph * 0.2f), Offset(tip.x, tip.y + ph * 0.55f), pw * 0.9f, StrokeCap.Round)
        drawLine(Skin, Offset(tip.x, tip.y + ph * 0.6f), Offset(tip.x, tip.y + pw * 0.08f), pw * 0.22f, StrokeCap.Round)
        drawCircle(Color(0xFFF1C6A0), pw * 0.07f, Offset(tip.x, tip.y + pw * 0.06f))
        val shake = if (buzzT in 0f..1f) sin(nowMs / 18f) * pw * 0.04f * (1 - buzzT) else 0f
        rotate(angle, tip) {
            val left = tip.x - pw / 2 + shake
            val top = tip.y - ph
            drawRoundRect(lerpColor(Case, Color(0xFFEF4444), danger), Offset(left, top), Size(pw, ph), CornerRadius(pw * 0.16f))
            drawRoundRect(Screen, Offset(left + pw * 0.07f, top + pw * 0.1f), Size(pw * 0.86f, ph - pw * 0.2f), CornerRadius(pw * 0.1f))
            // A generic feed on the screen.
            for (i in 0..3) {
                val y = top + pw * 0.25f + i * ph * 0.2f
                drawRoundRect(Color.White.copy(alpha = 0.12f), Offset(left + pw * 0.16f, y), Size(pw * 0.68f, ph * 0.14f), CornerRadius(pw * 0.05f))
            }
            if (buzzT in 0f..1f) {
                // Notification bubble.
                drawRoundRect(Color(0xFF22C55E).copy(alpha = 1f - buzzT * 0.6f), Offset(left + pw * 0.12f, top + pw * 0.16f), Size(pw * 0.76f, pw * 0.22f), CornerRadius(pw * 0.08f))
                for (side in listOf(-1, 1)) {
                    val x = tip.x + side * pw * (0.62f + 0.06f * buzzT)
                    drawLine(Color.White.copy(alpha = 1f - buzzT), Offset(x, top + ph * 0.3f), Offset(x + side * pw * 0.06f, top + ph * 0.38f), pw * 0.03f, StrokeCap.Round)
                    drawLine(Color.White.copy(alpha = 1f - buzzT), Offset(x, top + ph * 0.46f), Offset(x + side * pw * 0.06f, top + ph * 0.54f), pw * 0.03f, StrokeCap.Round)
                }
            }
        }
    }

    private fun lerpColor(a: Color, b: Color, t: Float): Color {
        val k = t.coerceIn(0f, 1f)
        return Color(lerp(a.red, b.red, k), lerp(a.green, b.green, k), lerp(a.blue, b.blue, k), 1f)
    }

    fun DrawScope.render(g: PhoneBalanceLogic, text: TextMeasurer) {
        verticalBackground(Color(0xFF1E1B4B), Color(0xFF312E81))
        dotGrid(Color.White.copy(alpha = 0.05f), size.minDimension * 0.09f)
        val ph = min(size.height * 0.3f, size.width * 0.62f)
        val tip = Offset(size.width / 2, size.height * 0.66f)
        // Safe-zone arc.
        val r = ph * 1.05f
        drawArc(
            Color.White.copy(alpha = 0.08f), -90f - PhoneBalanceLogic.DROP_ANGLE, PhoneBalanceLogic.DROP_ANGLE * 2, false,
            topLeft = tip - Offset(r, r), size = Size(r * 2, r * 2), style = Stroke(ph * 0.03f, cap = StrokeCap.Round),
        )
        val danger = (abs(g.angle) / PhoneBalanceLogic.DROP_ANGLE - 0.5f) * 2f
        val buzzT = (g.elapsedMs - g.lastBuzzAtMs) / 900f
        phoneOnFinger(tip, ph, g.angle, if (buzzT < 1f) buzzT else -1f, danger, g.elapsedMs)

        // Nudge flash on the tapped side.
        val sinceNudge = g.elapsedMs - g.lastNudgeAtMs
        if (sinceNudge < 250) {
            val x = if (g.lastNudgeDir < 0) 0f else size.width / 2
            drawRect(Color.White.copy(alpha = 0.06f * (1 - sinceNudge / 250f)), Offset(x, 0f), Size(size.width / 2, size.height))
        }
        if (buzzT < 1f) centeredText(text, "Buzz!", Offset(size.width / 2, size.height * 0.22f), color = Color(0xFF4ADE80), size = 24.sp, alpha = 1f - buzzT)
        if (g.elapsedMs < 3_500) {
            val a = 1f - g.elapsedMs / 3_500f
            centeredText(text, "Tap the side it leans to", Offset(size.width / 2, size.height * 0.9f), alpha = a, size = 16.sp)
        }
        if (abs(g.angle) >= PhoneBalanceLogic.DROP_ANGLE) {
            centeredText(text, "DROPPED!", Offset(size.width / 2, size.height * 0.28f), color = Color(0xFFF87171), size = 38.sp)
        }
    }

    fun DrawScope.thumbnail(t: Float) {
        verticalBackground(Color(0xFF312E81), Color(0xFF6D28D9))
        val ph = size.height * 0.5f
        phoneOnFinger(Offset(size.width / 2, size.height * 0.72f), ph, sin(t * 1.3f) * 18f, -1f, 0f, (t * 1000).toLong())
    }
}
