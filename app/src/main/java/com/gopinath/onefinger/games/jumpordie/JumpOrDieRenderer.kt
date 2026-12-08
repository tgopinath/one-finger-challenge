package com.gopinath.onefinger.games.jumpordie

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import com.gopinath.onefinger.games.jumpordie.JumpOrDieLogic.Kind

object JumpOrDieRenderer {
    private val Runner = Color(0xFFFB923C)
    private val Ground = Color(0xFF0F172A)
    private val Hazard = Color(0xFFF43F5E)

    private fun DrawScope.hills(offset: Float, baseY: Float, amp: Float, wave: Float, color: Color) {
        val path = Path().apply {
            moveTo(0f, size.height)
            var x = 0f
            while (x <= size.width + 10) {
                val y = baseY - amp * (0.5f + 0.5f * kotlin.math.sin((x + offset) / wave))
                lineTo(x, y)
                x += 10f
            }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path, color)
    }

    fun DrawScope.render(g: JumpOrDieLogic, @Suppress("UNUSED_PARAMETER") text: TextMeasurer) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF1E1B4B), Color(0xFF7C2D12), Color(0xFFF97316))))
        drawCircle(Color(0xFFFDE68A).copy(alpha = 0.9f), size.minDimension * 0.12f, Offset(size.width * 0.75f, g.groundY * 0.45f))
        hills(g.distance * 0.15f, g.groundY * 0.82f, size.height * 0.12f, size.width * 0.18f, Color(0xFF431407).copy(alpha = 0.7f))
        hills(g.distance * 0.35f, g.groundY * 0.95f, size.height * 0.08f, size.width * 0.1f, Color(0xFF1C1917).copy(alpha = 0.85f))
        drawRect(Ground, Offset(0f, g.groundY), Size(size.width, size.height - g.groundY))
        // Ground stripes scrolling
        val stripe = size.minDimension * 0.12f
        var sx = -(g.distance % stripe)
        while (sx < size.width) {
            drawLine(Color.White.copy(alpha = 0.06f), Offset(sx, g.groundY + 6), Offset(sx + stripe * 0.5f, g.groundY + 6), 4f)
            sx += stripe
        }
        for (o in g.obstacles) {
            val l = o.box.left - g.distance
            if (l > size.width || o.box.right - g.distance < 0) continue
            val w = o.box.width
            when (o.kind) {
                Kind.Spike, Kind.DoubleSpike -> {
                    val count = if (o.kind == Kind.DoubleSpike) (w / (g.runnerSize * 0.8f)).toInt().coerceAtLeast(2) else 1
                    val sw = w / count
                    for (i in 0 until count) {
                        val p = Path().apply {
                            moveTo(l + i * sw, o.box.bottom)
                            lineTo(l + i * sw + sw / 2, o.box.top)
                            lineTo(l + (i + 1) * sw, o.box.bottom)
                            close()
                        }
                        drawPath(p, Hazard)
                    }
                }
                Kind.Crate -> {
                    drawRoundRect(Color(0xFFA16207), Offset(l, o.box.top), Size(w, o.box.height), CornerRadius(w * 0.08f))
                    drawLine(Color(0xFF713F12), Offset(l, o.box.top), Offset(l + w, o.box.bottom), w * 0.08f)
                    drawLine(Color(0xFF713F12), Offset(l + w, o.box.top), Offset(l, o.box.bottom), w * 0.08f)
                }
                Kind.Pit -> drawRect(Color(0xFF020617), Offset(l, o.box.top), Size(w, o.box.height))
                Kind.LowBar -> {
                    drawRoundRect(Hazard, Offset(l, o.box.top), Size(w, o.box.height), CornerRadius(o.box.height * 0.4f))
                    drawLine(Color.White.copy(alpha = 0.3f), Offset(l + w / 2, 0f), Offset(l + w / 2, o.box.top), 3f)
                }
            }
        }
        // Runner: a rounded body that squashes on landing and spins in the air.
        val s = g.runnerSize
        val bottom = g.groundY - g.runnerLift
        val cx = g.runnerX
        val airborne = g.runnerLift > 0f
        val angle = if (airborne) (g.runnerLift / (s * 3f)) * 180f else 0f
        rotate(angle, Offset(cx, bottom - s / 2)) {
            drawRoundRect(Runner, Offset(cx - s / 2, bottom - s), Size(s, s), CornerRadius(s * 0.28f))
            drawCircle(Color.White, s * 0.13f, Offset(cx + s * 0.18f, bottom - s * 0.65f))
            drawCircle(Color.Black, s * 0.06f, Offset(cx + s * 0.22f, bottom - s * 0.65f))
        }
        if (!airborne) {
            val leg = kotlin.math.sin(g.distance / (s * 0.35f)) * s * 0.18f
            drawLine(Runner, Offset(cx - s * 0.15f, bottom), Offset(cx - s * 0.15f + leg, bottom + s * 0.12f), s * 0.12f)
            drawLine(Runner, Offset(cx + s * 0.15f, bottom), Offset(cx + s * 0.15f - leg, bottom + s * 0.12f), s * 0.12f)
        }
    }

    fun DrawScope.thumbnail(t: Float) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF312E81), Color(0xFFEA580C))))
        val gy = size.height * 0.74f
        drawRect(Ground, Offset(0f, gy), Size(size.width, size.height - gy))
        val s = size.minDimension * 0.16f
        val lift = kotlin.math.abs(kotlin.math.sin(t * 2.2f)) * s * 1.3f
        drawRoundRect(Runner, Offset(size.width * 0.3f - s / 2, gy - lift - s), Size(s, s), CornerRadius(s * 0.28f))
        val p = Path().apply {
            moveTo(size.width * 0.58f, gy); lineTo(size.width * 0.64f, gy - s * 0.9f); lineTo(size.width * 0.7f, gy); close()
        }
        drawPath(p, Hazard)
    }
}
