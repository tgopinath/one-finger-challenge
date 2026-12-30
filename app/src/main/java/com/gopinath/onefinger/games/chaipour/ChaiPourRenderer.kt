package com.gopinath.onefinger.games.chaipour

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit.centeredText
import com.gopinath.onefinger.games.RenderKit.verticalBackground
import kotlin.math.min
import kotlin.math.sin

object ChaiPourRenderer {
    private val Tea = Color(0xFFB45309)
    private val TeaDark = Color(0xFF78350F)
    private val Foam = Color(0xFFFDE7C3)
    private val Kettle = Color(0xFFCBD5E1)
    private val Line = Color(0xFFFDE047)

    /** Tumbler outline: wider at the top, like a cutting-chai glass. */
    private fun glassPath(cx: Float, top: Float, bottom: Float, topW: Float): Path {
        val botW = topW * 0.74f
        return Path().apply {
            moveTo(cx - topW / 2, top)
            lineTo(cx + topW / 2, top)
            lineTo(cx + botW / 2, bottom)
            lineTo(cx - botW / 2, bottom)
            close()
        }
    }

    private fun DrawScope.glass(cx: Float, top: Float, bottom: Float, topW: Float, fill: Float, wobble: Float) {
        val path = glassPath(cx, top, bottom, topW)
        drawPath(path, Color.White.copy(alpha = 0.08f))
        val h = bottom - top
        val level = bottom - h * fill.coerceIn(0f, 1f)
        clipPath(path) {
            if (fill > 0f) {
                drawRect(Tea, Offset(cx - topW, level), Size(topW * 2, bottom - level))
                drawRect(TeaDark.copy(alpha = 0.35f), Offset(cx - topW, bottom - h * 0.12f), Size(topW * 2, h * 0.12f))
                // Foam line with a gentle wave.
                val foam = Path().apply {
                    moveTo(cx - topW, level)
                    var x = cx - topW
                    while (x <= cx + topW) {
                        lineTo(x, level - h * 0.018f * (1 + sin(x / topW * 9f + wobble)))
                        x += topW / 24f
                    }
                    lineTo(cx + topW, level + h * 0.03f)
                    lineTo(cx - topW, level + h * 0.03f)
                    close()
                }
                drawPath(foam, Foam)
            }
            // Fluted glass ridges.
            for (i in -3..3) {
                val x = cx + i * topW * 0.12f
                drawLine(Color.White.copy(alpha = 0.07f), Offset(x, top), Offset(x * 0.98f + cx * 0.02f, bottom), topW * 0.025f)
            }
        }
        drawPath(path, Color.White.copy(alpha = 0.55f), style = Stroke(topW * 0.025f))
    }

    fun DrawScope.render(g: ChaiPourLogic, text: TextMeasurer) {
        verticalBackground(Color(0xFF3B1F0E), Color(0xFF1C1917))
        val w = size.width
        val h = size.height
        // Glass sized to fit both narrow and wide screens.
        val glassH = min(h * 0.4f, w * 0.85f)
        val topW = glassH * 0.62f * g.glassScale
        val cx = w / 2
        val bottom = h * 0.86f
        val top = bottom - glassH
        // Counter
        drawRect(Color(0xFF57301A), Offset(0f, bottom), Size(w, h - bottom))
        drawRect(Color.White.copy(alpha = 0.06f), Offset(0f, bottom), Size(w, h * 0.008f))

        // Good band and target line.
        val tol = g.tolerance()
        val bandTop = bottom - glassH * (g.target + tol).coerceAtMost(1f)
        val bandBot = bottom - glassH * (g.target - tol)
        drawRect(Line.copy(alpha = 0.10f), Offset(cx - topW * 0.75f, bandTop), Size(topW * 1.5f, bandBot - bandTop))
        val ty = bottom - glassH * g.target
        drawLine(
            Line, Offset(cx - topW * 0.78f, ty), Offset(cx + topW * 0.78f, ty), glassH * 0.008f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(glassH * 0.03f, glassH * 0.02f)),
        )
        centeredText(text, "FILL", Offset(cx + topW * 0.78f + glassH * 0.08f, ty), color = Line, size = 12.sp)

        // Kettle and stream
        val kettleY = top - glassH * 0.32f
        val kx = cx - topW * 0.2f
        val ks = glassH * 0.16f
        drawRoundRect(Kettle, Offset(kx - ks * 1.6f, kettleY - ks), Size(ks * 1.9f, ks * 1.3f), CornerRadius(ks * 0.4f))
        drawLine(Kettle, Offset(kx + ks * 0.2f, kettleY - ks * 0.1f), Offset(kx + ks * 0.75f, kettleY + ks * 0.45f), ks * 0.22f, StrokeCap.Round)
        drawArc(Kettle, 90f, 180f, false, Offset(kx - ks * 2.1f, kettleY - ks * 0.8f), Size(ks * 0.9f, ks * 0.9f), style = Stroke(ks * 0.14f))
        val pouring = g.phase == ChaiPourLogic.Phase.Pouring
        if (pouring) {
            val level = bottom - glassH * g.fill
            drawLine(Tea, Offset(kx + ks * 0.78f, kettleY + ks * 0.5f), Offset(kx + ks * 0.78f, level), ks * 0.14f, StrokeCap.Round)
        }
        glass(cx, top, bottom, topW, g.fill, g.elapsedMs / 160f)

        // Steam
        for (i in 0..2) {
            val t = ((g.elapsedMs / 1400f) + i / 3f) % 1f
            val sx = cx + (i - 1) * topW * 0.2f + sin(t * 6f + i) * topW * 0.05f
            drawCircle(Color.White.copy(alpha = 0.12f * (1 - t)), glassH * 0.03f * (1 + t), Offset(sx, top - t * glassH * 0.25f))
        }

        val hintY = h * 0.24f
        when (g.phase) {
            ChaiPourLogic.Phase.Ready -> centeredText(text, "Tap to pour", Offset(cx, hintY), color = Color.White.copy(alpha = 0.85f), size = 22.sp)
            ChaiPourLogic.Phase.Pouring -> centeredText(text, "Tap to stop on the line", Offset(cx, hintY), color = Color.White.copy(alpha = 0.6f), size = 18.sp)
            ChaiPourLogic.Phase.Result -> {
                val v = g.lastVerdict
                if (v != null) {
                    val t = ((g.elapsedMs - g.resultAtMs) / ChaiPourLogic.RESULT_MS.toFloat()).coerceIn(0f, 1f)
                    val good = v == ChaiPourLogic.Verdict.Perfect || v == ChaiPourLogic.Verdict.Good
                    centeredText(text, v.label, Offset(cx, hintY - t * h * 0.02f), color = if (good) Line else Color(0xFFF87171), size = 28.sp, alpha = 1.2f - t)
                    if (g.lastPoints > 0) centeredText(text, "+${g.lastPoints}", Offset(cx, hintY + h * 0.05f), size = 20.sp, alpha = 1.2f - t)
                }
            }
        }
    }

    fun DrawScope.thumbnail(t: Float) {
        verticalBackground(Color(0xFF7C2D12), Color(0xFF1C1917))
        val gh = size.height * 0.56f
        val cx = size.width / 2
        val bottom = size.height * 0.88f
        val fill = 0.35f + 0.3f * (0.5f + 0.5f * sin(t * 1.4f))
        val ty = bottom - gh * 0.7f
        drawLine(Line, Offset(cx - gh * 0.45f, ty), Offset(cx + gh * 0.45f, ty), gh * 0.02f)
        glass(cx, bottom - gh, bottom, gh * 0.62f, fill, t * 6f)
        drawLine(Tea, Offset(cx - gh * 0.08f, size.height * 0.05f), Offset(cx - gh * 0.08f, bottom - gh * fill), gh * 0.04f, StrokeCap.Round)
    }
}
