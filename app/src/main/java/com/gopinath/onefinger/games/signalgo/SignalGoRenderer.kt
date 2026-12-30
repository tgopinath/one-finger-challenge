package com.gopinath.onefinger.games.signalgo

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit.centeredText
import com.gopinath.onefinger.games.RenderKit.glowCircle
import com.gopinath.onefinger.games.RenderKit.verticalBackground
import kotlin.math.min

object SignalGoRenderer {
    private val RedOn = Color(0xFFEF4444)
    private val AmberOn = Color(0xFFF59E0B)
    private val GreenOn = Color(0xFF22C55E)
    private val Off = Color(0xFF1F2937)
    private val Housing = Color(0xFF111827)

    private data class Lamps(val red: Boolean, val amber: Boolean, val green: Boolean, val walk: Boolean)

    private fun DrawScope.signal(cx: Float, top: Float, s: Float, l: Lamps) {
        // Pole
        drawLine(Color(0xFF6B7280), Offset(cx, top + s * 3.2f), Offset(cx, size.height * 0.8f), s * 0.18f)
        drawRoundRect(Housing, Offset(cx - s * 0.62f, top), Size(s * 1.24f, s * 3.3f), CornerRadius(s * 0.3f))
        val r = s * 0.42f
        val ys = listOf(top + s * 0.6f, top + s * 1.65f, top + s * 2.7f)
        if (l.red) glowCircle(RedOn, Offset(cx, ys[0]), r) else drawCircle(Off, r, Offset(cx, ys[0]))
        if (l.amber) glowCircle(AmberOn, Offset(cx, ys[1]), r) else drawCircle(Off, r, Offset(cx, ys[1]))
        if (l.green) glowCircle(GreenOn, Offset(cx, ys[2]), r) else drawCircle(Off, r, Offset(cx, ys[2]))
        // Pedestrian panel beside the pole.
        val px = cx + s * 0.9f
        val py = top + s * 3.6f
        drawRoundRect(Housing, Offset(px, py), Size(s * 1.1f, s * 1.1f), CornerRadius(s * 0.2f))
        walker(Offset(px + s * 0.55f, py + s * 0.55f), s * 0.42f, if (l.walk) Color(0xFF4ADE80) else Color(0xFF374151))
    }

    /** A simple walking figure. */
    private fun DrawScope.walker(c: Offset, s: Float, color: Color) {
        drawCircle(color, s * 0.16f, c + Offset(0f, -s * 0.7f))
        drawLine(color, c + Offset(0f, -s * 0.5f), c + Offset(-s * 0.05f, s * 0.1f), s * 0.16f, StrokeCap.Round)
        drawLine(color, c + Offset(-s * 0.05f, s * 0.1f), c + Offset(-s * 0.35f, s * 0.75f), s * 0.14f, StrokeCap.Round)
        drawLine(color, c + Offset(-s * 0.05f, s * 0.1f), c + Offset(s * 0.3f, s * 0.75f), s * 0.14f, StrokeCap.Round)
        drawLine(color, c + Offset(0f, -s * 0.35f), c + Offset(s * 0.35f, 0f), s * 0.12f, StrokeCap.Round)
        drawLine(color, c + Offset(0f, -s * 0.35f), c + Offset(-s * 0.3f, -s * 0.05f), s * 0.12f, StrokeCap.Round)
    }

    private fun DrawScope.car(cx: Float, cy: Float, w: Float, color: Color) {
        val h = w * 0.55f
        drawRoundRect(color, Offset(cx - w / 2, cy - h / 2), Size(w, h), CornerRadius(h * 0.3f))
        drawRoundRect(Color(0xFF93C5FD), Offset(cx - w * 0.32f, cy - h * 0.42f), Size(w * 0.64f, h * 0.3f), CornerRadius(h * 0.1f))
        drawCircle(Color(0xFF111827), h * 0.2f, Offset(cx - w * 0.3f, cy + h * 0.5f))
        drawCircle(Color(0xFF111827), h * 0.2f, Offset(cx + w * 0.3f, cy + h * 0.5f))
    }

    private fun DrawScope.street(stripeShift: Float) {
        verticalBackground(Color(0xFF0F172A), Color(0xFF1E293B))
        val roadTop = size.height * 0.72f
        drawRect(Color(0xFF374151), Offset(0f, roadTop), Size(size.width, size.height - roadTop))
        // Zebra crossing.
        val zw = size.width * 0.06f
        var x = -stripeShift
        while (x < size.width) {
            drawRect(Color.White.copy(alpha = 0.75f), Offset(x, roadTop + size.height * 0.02f), Size(zw, size.height * 0.05f))
            x += zw * 2
        }
    }

    fun DrawScope.render(g: SignalGoLogic, text: TextMeasurer) {
        street(0f)
        val s = min(size.width * 0.16f, size.height * 0.075f)
        val cx = size.width / 2
        val top = size.height * 0.24f
        val lamps = when (g.phase) {
            SignalGoLogic.Phase.Red -> Lamps(red = true, amber = g.amberOn, green = false, walk = false)
            SignalGoLogic.Phase.Green -> Lamps(red = false, amber = false, green = true, walk = false)
            SignalGoLogic.Phase.Walk -> Lamps(red = true, amber = false, green = false, walk = true)
            SignalGoLogic.Phase.Result -> when (g.lastOutcome) {
                SignalGoLogic.Outcome.Go, SignalGoLogic.Outcome.Honked -> Lamps(false, false, true, false)
                SignalGoLogic.Outcome.Blocked, SignalGoLogic.Outcome.Waited -> Lamps(true, false, false, true)
                else -> Lamps(true, false, false, false)
            }
        }
        signal(cx, top, s, lamps)

        // Your car at the front of the queue; it pulls away on a good start.
        val since = g.elapsedMs - g.resultAtMs
        val go = g.phase == SignalGoLogic.Phase.Result && g.lastOutcome == SignalGoLogic.Outcome.Go
        val carW = min(size.width * 0.3f, size.height * 0.15f)
        val carY = size.height * 0.86f
        val drive = if (go) (since / SignalGoLogic.RESULT_MS.toFloat()) * size.width * 0.7f else 0f
        car(size.width * 0.32f - carW * 1.3f, carY, carW * 0.9f, Color(0xFF64748B))
        car(size.width * 0.32f + drive, carY, carW, Color(0xFFF59E0B))

        // Status text.
        val msgY = size.height * 0.17f
        when (g.phase) {
            SignalGoLogic.Phase.Red -> centeredText(text, "Wait for green…", Offset(cx, msgY), color = Color.White.copy(alpha = 0.7f), size = 20.sp)
            SignalGoLogic.Phase.Green -> {
                centeredText(text, "GO!", Offset(cx, msgY), color = GreenOn, size = 34.sp)
                // Remaining window as a shrinking bar.
                val left = 1f - (g.elapsedMs - g.signalAtMs).toFloat() / g.windowMs()
                val bw = size.width * 0.5f
                drawRoundRect(Color.White.copy(alpha = 0.12f), Offset(cx - bw / 2, msgY + s * 0.6f), Size(bw, s * 0.12f), CornerRadius(s))
                drawRoundRect(GreenOn, Offset(cx - bw / 2, msgY + s * 0.6f), Size(bw * left.coerceIn(0f, 1f), s * 0.12f), CornerRadius(s))
            }
            SignalGoLogic.Phase.Walk -> centeredText(text, "Pedestrians! Hold…", Offset(cx, msgY), color = Color(0xFF4ADE80), size = 22.sp)
            SignalGoLogic.Phase.Result -> g.lastOutcome?.let { o ->
                val t = (since / SignalGoLogic.RESULT_MS.toFloat()).coerceIn(0f, 1f)
                val good = o == SignalGoLogic.Outcome.Go || o == SignalGoLogic.Outcome.Waited
                val line = if (o == SignalGoLogic.Outcome.Go) "${g.lastReactionMs} ms · +${g.lastPoints}" else o.label
                centeredText(text, line, Offset(cx, msgY), color = if (good) Color.White else Color(0xFFF87171), size = 24.sp, alpha = 1.3f - t)
                if (o == SignalGoLogic.Outcome.Honked) {
                    drawCircle(Color.White.copy(alpha = 0.2f * (1 - t)), carW * (0.6f + t), Offset(size.width * 0.32f - carW * 1.3f, carY), style = Stroke(carW * 0.04f))
                }
            }
        }
    }

    fun DrawScope.thumbnail(t: Float) {
        street(0f)
        val s = size.height * 0.16f
        val phase = (t * 0.5f) % 3f
        signal(size.width * 0.4f, size.height * 0.08f, s, Lamps(phase < 1.5f, phase in 1.2f..1.5f, phase >= 1.5f, false))
    }
}
