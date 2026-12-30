package com.gopinath.onefinger.games.rickshawrush

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit.centeredText
import kotlin.math.min

object RickshawRushRenderer {
    private val Asphalt = Color(0xFF374151)
    private val Verge = Color(0xFF65A30D)
    private val Auto = Color(0xFFFACC15)
    private val AutoTop = Color(0xFF15803D)
    private val Token = Color(0xFFF59E0B)

    /** A top-down auto-rickshaw: three wheels, a rounded canopy and a small windscreen. */
    fun DrawScope.rickshaw(cx: Float, cy: Float, w: Float, h: Float) {
        val wheel = Color(0xFF111827)
        drawRoundRect(wheel, Offset(cx - w * 0.12f, cy - h * 0.56f), Size(w * 0.24f, h * 0.16f), CornerRadius(w * 0.06f))
        drawRoundRect(wheel, Offset(cx - w * 0.6f, cy + h * 0.18f), Size(w * 0.2f, h * 0.26f), CornerRadius(w * 0.06f))
        drawRoundRect(wheel, Offset(cx + w * 0.4f, cy + h * 0.18f), Size(w * 0.2f, h * 0.26f), CornerRadius(w * 0.06f))
        val body = Path().apply {
            moveTo(cx - w * 0.22f, cy - h * 0.5f)
            lineTo(cx + w * 0.22f, cy - h * 0.5f)
            lineTo(cx + w * 0.5f, cy - h * 0.05f)
            lineTo(cx + w * 0.5f, cy + h * 0.5f)
            lineTo(cx - w * 0.5f, cy + h * 0.5f)
            lineTo(cx - w * 0.5f, cy - h * 0.05f)
            close()
        }
        drawPath(body, Auto)
        drawRoundRect(AutoTop, Offset(cx - w * 0.46f, cy - h * 0.12f), Size(w * 0.92f, h * 0.58f), CornerRadius(w * 0.2f))
        drawRoundRect(Color(0xFF93C5FD), Offset(cx - w * 0.3f, cy - h * 0.3f), Size(w * 0.6f, h * 0.14f), CornerRadius(w * 0.05f))
    }

    private fun DrawScope.cow(cx: Float, cy: Float, w: Float, h: Float) {
        drawRoundRect(Color(0xFFF5F5F4), Offset(cx - w / 2, cy - h / 2), Size(w, h), CornerRadius(h * 0.4f))
        drawCircle(Color(0xFF57534E), h * 0.18f, Offset(cx - w * 0.15f, cy - h * 0.1f))
        drawCircle(Color(0xFF57534E), h * 0.12f, Offset(cx + w * 0.2f, cy + h * 0.12f))
        // Head with horns, facing left.
        drawRoundRect(Color(0xFFE7E5E4), Offset(cx - w * 0.68f, cy - h * 0.25f), Size(w * 0.28f, h * 0.5f), CornerRadius(h * 0.15f))
        drawLine(Color(0xFFD6D3D1), Offset(cx - w * 0.6f, cy - h * 0.25f), Offset(cx - w * 0.7f, cy - h * 0.48f), h * 0.07f, StrokeCap.Round)
        drawLine(Color(0xFFD6D3D1), Offset(cx - w * 0.6f, cy + h * 0.25f), Offset(cx - w * 0.7f, cy + h * 0.48f), h * 0.07f, StrokeCap.Round)
    }

    private fun DrawScope.bus(cx: Float, cy: Float, w: Float, h: Float) {
        drawRoundRect(Color(0xFFDC2626), Offset(cx - w / 2, cy - h / 2), Size(w, h), CornerRadius(w * 0.15f))
        drawRoundRect(Color(0xFFFDE68A), Offset(cx - w * 0.38f, cy - h * 0.46f), Size(w * 0.76f, h * 0.08f), CornerRadius(w * 0.05f))
        var y = cy - h * 0.3f
        while (y < cy + h * 0.42f) {
            drawRoundRect(Color(0xFF7F1D1D), Offset(cx - w * 0.36f, y), Size(w * 0.72f, h * 0.05f), CornerRadius(w * 0.03f))
            y += h * 0.12f
        }
    }

    private fun DrawScope.pothole(cx: Float, cy: Float, w: Float, h: Float) {
        drawOval(Color(0xFF1F2937), Offset(cx - w / 2, cy - h / 2), Size(w, h))
        drawOval(Color(0xFF111827), Offset(cx - w * 0.35f, cy - h * 0.3f), Size(w * 0.7f, h * 0.6f))
    }

    private fun DrawScope.road(roadLeft: Float, roadW: Float, laneW: Float, scroll: Float) {
        drawRect(Verge)
        // Roadside trees scroll with the road.
        val step = size.height * 0.16f
        var y = (scroll % step) - step
        while (y < size.height + step) {
            drawCircle(Color(0xFF3F6212), min(roadLeft, laneW) * 0.35f + 4f, Offset(roadLeft * 0.5f, y))
            drawCircle(Color(0xFF3F6212), min(roadLeft, laneW) * 0.35f + 4f, Offset(size.width - roadLeft * 0.5f, y + step / 2))
            y += step
        }
        drawRect(Asphalt, Offset(roadLeft, 0f), Size(roadW, size.height))
        drawRect(Color.White.copy(alpha = 0.7f), Offset(roadLeft, 0f), Size(laneW * 0.03f, size.height))
        drawRect(Color.White.copy(alpha = 0.7f), Offset(roadLeft + roadW - laneW * 0.03f, 0f), Size(laneW * 0.03f, size.height))
        val dash = size.height * 0.05f
        for (i in 1 until RickshawRushLogic.LANES) {
            val x = roadLeft + laneW * i
            drawLine(
                Color.White.copy(alpha = 0.55f), Offset(x, -dash * 2 + (scroll % (dash * 2))), Offset(x, size.height), laneW * 0.025f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)),
            )
        }
    }

    fun DrawScope.render(g: RickshawRushLogic, text: TextMeasurer) {
        road(g.roadLeft, g.roadWidth, g.laneWidth, g.distance)
        for (t in g.things) {
            val (w, h) = g.sizeOf(t.kind)
            val cx = g.laneCenter(t.lane)
            when (t.kind) {
                RickshawRushLogic.Kind.Cow -> cow(cx, t.y, w, h)
                RickshawRushLogic.Kind.Bus -> bus(cx, t.y, w, h)
                RickshawRushLogic.Kind.Pothole -> pothole(cx, t.y, w, h)
                RickshawRushLogic.Kind.Token -> if (!t.taken) {
                    drawCircle(Token, w / 2, Offset(cx, t.y))
                    drawCircle(Color(0xFFFDE68A), w * 0.3f, Offset(cx, t.y))
                }
            }
        }
        rickshaw(g.playerX, g.playerY, g.playerW, g.playerH)
        val sinceToken = g.elapsedMs - g.lastTokenAtMs
        if (sinceToken < 500) {
            centeredText(text, "+${RickshawRushLogic.TOKEN_POINTS}", Offset(g.playerX, g.playerY - g.playerH * (0.8f + sinceToken / 500f)), color = Token, size = 18.sp, alpha = 1f - sinceToken / 500f)
        }
        // Tap-side hints for the first seconds.
        if (g.elapsedMs < 3_000) {
            val a = 1f - g.elapsedMs / 3_000f
            centeredText(text, "‹ tap left", Offset(size.width * 0.25f, size.height * 0.93f), alpha = a, size = 16.sp)
            centeredText(text, "tap right ›", Offset(size.width * 0.75f, size.height * 0.93f), alpha = a, size = 16.sp)
        }
        g.crashedInto?.let {
            centeredText(text, "BUMP!", Offset(size.width / 2, size.height * 0.4f), color = Color(0xFFF87171), size = 40.sp)
        }
    }

    fun DrawScope.thumbnail(t: Float) {
        val roadW = min(size.width * 0.9f, size.height * 0.9f)
        val laneW = roadW / 3
        val left = (size.width - roadW) / 2
        road(left, roadW, laneW, t * size.height * 0.4f)
        cow(left + laneW * 2.5f, size.height * 0.3f, laneW * 0.62f, laneW * 0.5f)
        pothole(left + laneW * 0.5f, size.height * 0.4f, laneW * 0.56f, laneW * 0.3f)
        val sway = (kotlin.math.sin(t * 1.5f) * 0.5f + 0.5f)
        rickshaw(left + laneW * (0.5f + sway), size.height * 0.75f, laneW * 0.52f, laneW * 0.72f)
    }
}
