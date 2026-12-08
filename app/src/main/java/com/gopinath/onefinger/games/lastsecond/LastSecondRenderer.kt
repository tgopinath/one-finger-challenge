package com.gopinath.onefinger.games.lastsecond

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit.centeredText
import com.gopinath.onefinger.games.lastsecond.LastSecondLogic.Phase

object LastSecondRenderer {
    private val Amber = Color(0xFFFBBF24)
    private val Dim = Color(0xFF3F3F46)

    fun DrawScope.render(g: LastSecondLogic, text: TextMeasurer) {
        drawRect(Color(0xFF09090B))
        val c = Offset(size.width / 2, size.height * 0.5f)
        val u = size.minDimension
        val r = u * 0.36f
        // Dial: progress toward the target, visible only while digits are shown.
        drawCircle(Dim, r, c, style = Stroke(u * 0.012f))
        val frac = (g.clockMs.toFloat() / g.targetMs).coerceIn(0f, 1.1f)
        if (g.digitsVisible) {
            drawArc(Amber, -90f, 360f * frac.coerceAtMost(1f), false, c - Offset(r, r), Size(r * 2, r * 2), style = Stroke(u * 0.02f, cap = StrokeCap.Round))
        }
        // Target tick at 12 o'clock
        drawLine(Amber, c - Offset(0f, r + u * 0.03f), c - Offset(0f, r - u * 0.03f), u * 0.012f, StrokeCap.Round)
        centeredText(text, "STOP AT ${LastSecondLogic.format(g.targetMs)}", Offset(c.x, c.y - r - u * 0.12f), color = Amber, size = 16.sp, weight = FontWeight.Bold)
        when (g.phase) {
            Phase.Running -> {
                val digits = if (g.digitsVisible) LastSecondLogic.format(g.clockMs) else "?.??"
                centeredText(text, digits, c, color = Color.White, size = 76.sp)
                if (!g.digitsVisible) centeredText(text, "Feel it…", c + Offset(0f, u * 0.16f), color = Color.White.copy(alpha = 0.5f), size = 14.sp, weight = FontWeight.Medium)
                else centeredText(text, "Tap anywhere to stop", c + Offset(0f, u * 0.16f), color = Color.White.copy(alpha = 0.5f), size = 14.sp, weight = FontWeight.Medium)
            }
            Phase.Result, Phase.Done -> {
                val stop = g.lastStopMs ?: 0
                val diff = g.lastDiffMs ?: 0
                centeredText(text, LastSecondLogic.format(stop), c, color = Color.White, size = 76.sp)
                val sign = if (stop >= g.targetMs) "+" else "−"
                val col = when {
                    diff <= 20 -> Color(0xFF22C55E)
                    diff <= 150 -> Color(0xFF22D3EE)
                    else -> Color(0xFFEF4444)
                }
                centeredText(text, "$sign$diff ms", c + Offset(0f, u * 0.16f), color = col, size = 24.sp)
                centeredText(text, "+${LastSecondLogic.pointsFor(diff)}", c - Offset(0f, u * 0.17f), color = Amber, size = 20.sp)
            }
        }
    }

    fun DrawScope.thumbnail(t: Float) {
        drawRect(Color(0xFF09090B))
        val c = Offset(size.width / 2, size.height / 2)
        val r = size.minDimension * 0.32f
        drawCircle(Dim, r, c, style = Stroke(size.minDimension * 0.03f))
        val sweep = (t * 90f) % 360f
        drawArc(Amber, -90f, sweep, false, c - Offset(r, r), Size(r * 2, r * 2), style = Stroke(size.minDimension * 0.045f, cap = StrokeCap.Round))
        drawLine(Amber, c - Offset(0f, r + size.minDimension * 0.06f), c - Offset(0f, r - size.minDimension * 0.06f), size.minDimension * 0.03f, StrokeCap.Round)
    }
}
