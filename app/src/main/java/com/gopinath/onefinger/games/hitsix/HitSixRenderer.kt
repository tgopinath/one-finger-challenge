package com.gopinath.onefinger.games.hitsix

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit.centeredText
import com.gopinath.onefinger.games.RenderKit.lerp
import com.gopinath.onefinger.games.RenderKit.verticalBackground
import kotlin.math.min
import kotlin.math.sin

object HitSixRenderer {
    private val Grass = Color(0xFF166534)
    private val GrassLight = Color(0xFF15803D)
    private val Pitch = Color(0xFFD6B77A)
    private val Ball = Color(0xFFDC2626)
    private val Bat = Color(0xFFF5DEB3)
    private val Kit = Color(0xFF2563EB)

    private class Field(val cx: Float, val farY: Float, val nearY: Float, val farW: Float, val nearW: Float) {
        fun y(p: Float) = lerp(farY, nearY, p)
        fun halfW(p: Float) = lerp(farW, nearW, p) / 2
    }

    private fun DrawScope.field(): Field {
        val w = size.width
        val h = size.height
        val nearW = min(w * 0.42f, h * 0.22f)
        return Field(w / 2, h * 0.3f, h * 0.84f, nearW * 0.45f, nearW)
    }

    private fun DrawScope.ground(f: Field) {
        verticalBackground(Color(0xFF0C4A6E), Color(0xFF38BDF8))
        val h = size.height
        // Outfield with mowing stripes.
        drawRect(Grass, Offset(0f, h * 0.24f), Size(size.width, h * 0.76f))
        var i = 0
        var y = h * 0.24f
        while (y < h) {
            val band = h * 0.04f * (1 + (y - h * 0.24f) / h * 2)
            if (i % 2 == 0) drawRect(GrassLight, Offset(0f, y), Size(size.width, band))
            y += band; i++
        }
        // Boundary rope.
        drawLine(Color.White.copy(alpha = 0.6f), Offset(0f, h * 0.245f), Offset(size.width, h * 0.245f), h * 0.004f)
        // Pitch strip in perspective.
        val pitch = Path().apply {
            moveTo(f.cx - f.halfW(-0.05f), f.y(-0.05f))
            lineTo(f.cx + f.halfW(-0.05f), f.y(-0.05f))
            lineTo(f.cx + f.halfW(1.08f), f.y(1.08f))
            lineTo(f.cx - f.halfW(1.08f), f.y(1.08f))
            close()
        }
        drawPath(pitch, Pitch)
        // Creases.
        for (p in listOf(0.02f, 0.93f)) drawLine(Color.White, Offset(f.cx - f.halfW(p) * 1.1f, f.y(p)), Offset(f.cx + f.halfW(p) * 1.1f, f.y(p)), size.height * 0.003f)
    }

    private fun DrawScope.stumps(f: Field, p: Float, scale: Float, knocked: Boolean) {
        val y = f.y(p)
        val sh = f.nearW * 0.38f * scale
        for (i in -1..1) {
            val x = f.cx + i * sh * 0.14f
            val lean = if (knocked) i * 14f + 8f else 0f
            rotate(lean, Offset(x, y)) {
                drawLine(Color(0xFFFEF3C7), Offset(x, y), Offset(x, y - sh), sh * 0.06f, StrokeCap.Round)
            }
        }
    }

    fun DrawScope.render(g: HitSixLogic, text: TextMeasurer) {
        val f = field()
        ground(f)
        val now = g.elapsedMs
        val sinceResult = now - g.phaseStartMs
        val out = g.phase == HitSixLogic.Phase.Result && g.lastShot == HitSixLogic.Shot.Out

        // Bowler at the far end.
        val bowlerY = f.y(-0.02f)
        val bs = f.nearW * 0.22f
        val runT = if (g.phase == HitSixLogic.Phase.Runup) ((now - g.phaseStartMs) / HitSixLogic.RUNUP_MS.toFloat()).coerceIn(0f, 1f) else 1f
        val bob = sin(runT * 18f) * bs * 0.05f
        drawCircle(Color(0xFFFDE68A), bs * 0.22f, Offset(f.cx, bowlerY - bs * 1.2f + bob))
        drawRoundRect(Color(0xFFF97316), Offset(f.cx - bs * 0.2f, bowlerY - bs + bob), Size(bs * 0.4f, bs * 0.7f), CornerRadius(bs * 0.15f))
        stumps(f, 0.0f, 0.45f, false)
        stumps(f, 1.0f, 1f, out)

        // Sweet-spot marker on the pitch.
        val sy = f.y(HitSixLogic.SWEET)
        drawOval(Color.White.copy(alpha = 0.22f), Offset(f.cx - f.halfW(HitSixLogic.SWEET), sy - f.nearW * 0.06f), Size(f.halfW(HitSixLogic.SWEET) * 2, f.nearW * 0.12f), style = Stroke(size.height * 0.003f))

        // Batter (drawn before the ball so the ball passes in front).
        val bx = f.cx + f.nearW * 0.32f
        val by = f.y(0.93f)
        val bh = f.nearW * 0.9f
        drawCircle(Color(0xFF7C3F14), bh * 0.1f, Offset(bx, by - bh * 0.92f))
        drawRoundRect(Kit, Offset(bx - bh * 0.12f, by - bh * 0.8f), Size(bh * 0.24f, bh * 0.45f), CornerRadius(bh * 0.06f))
        drawLine(Color.White, Offset(bx - bh * 0.06f, by - bh * 0.36f), Offset(bx - bh * 0.08f, by), bh * 0.07f, StrokeCap.Round)
        drawLine(Color.White, Offset(bx + bh * 0.06f, by - bh * 0.36f), Offset(bx + bh * 0.08f, by), bh * 0.07f, StrokeCap.Round)
        val swingT = when {
            g.phase == HitSixLogic.Phase.Result && g.swung -> (sinceResult / 180f).coerceIn(0f, 1f)
            else -> 0f
        }
        val batAngle = lerp(35f, -110f, swingT)
        val hands = Offset(bx - bh * 0.1f, by - bh * 0.5f)
        rotate(batAngle, hands) {
            drawRoundRect(Bat, Offset(hands.x - bh * 0.045f, hands.y), Size(bh * 0.09f, bh * 0.5f), CornerRadius(bh * 0.03f))
            drawLine(Color(0xFF1F2937), hands, Offset(hands.x, hands.y + bh * 0.14f), bh * 0.05f)
        }

        // Ball
        val br = f.nearW * 0.05f
        when (g.phase) {
            HitSixLogic.Phase.Delivery -> {
                val p = g.progress
                val bounce = 0.62f
                val lift = if (p < bounce) sin(p / bounce * kotlin.math.PI.toFloat()) * f.nearW * 0.35f * (1 - p) else sin((p - bounce) / (1 - bounce) * kotlin.math.PI.toFloat() * 0.5f) * f.nearW * 0.25f
                val x = f.cx + g.line * f.halfW(p) * 0.25f * p
                val y = f.y(p)
                drawOval(Color.Black.copy(alpha = 0.25f), Offset(x - br * lerp(0.5f, 1.1f, p), y - br * 0.3f), Size(br * lerp(1f, 2.2f, p), br * 0.6f))
                drawCircle(Ball, br * lerp(0.45f, 1.1f, p), Offset(x, y - lift))
            }
            HitSixLogic.Phase.Result -> {
                val shot = g.lastShot
                val t = (sinceResult / HitSixLogic.RESULT_MS.toFloat()).coerceIn(0f, 1f)
                if (shot != null && shot != HitSixLogic.Shot.Out) {
                    // The ball flies away: high for a six, along the ground for a four.
                    val start = Offset(hands.x, f.y(HitSixLogic.SWEET) - f.nearW * 0.2f)
                    val dir = if (g.lastErrorMs < 0) -1f else 1f
                    val far = when (shot) {
                        HitSixLogic.Shot.Six -> Offset(size.width * (0.5f + dir * 0.35f), size.height * 0.05f)
                        HitSixLogic.Shot.Four -> Offset(size.width * (0.5f + dir * 0.55f), size.height * 0.3f)
                        else -> Offset(size.width * (0.5f + dir * 0.2f), size.height * 0.6f)
                    }
                    val arc = if (shot == HitSixLogic.Shot.Six) -size.height * 0.15f * sin(t * kotlin.math.PI.toFloat()) else 0f
                    drawCircle(Ball, br * lerp(1.1f, 0.4f, t), Offset(lerp(start.x, far.x, t), lerp(start.y, far.y, t) + arc))
                }
                if (shot != null) {
                    val color = when (shot) {
                        HitSixLogic.Shot.Six -> Color(0xFFFDE047)
                        HitSixLogic.Shot.Four -> Color(0xFF67E8F9)
                        HitSixLogic.Shot.Single -> Color.White
                        HitSixLogic.Shot.Out -> Color(0xFFF87171)
                    }
                    centeredText(text, shot.label, Offset(size.width / 2, size.height * 0.2f - t * size.height * 0.02f), color = color, size = 34.sp, alpha = 1.3f - t)
                }
            }
            HitSixLogic.Phase.Runup -> if (g.balls == 0) {
                centeredText(text, "Tap as the ball reaches the ring", Offset(size.width / 2, size.height * 0.2f), color = Color.White.copy(alpha = 0.85f), size = 18.sp)
            }
        }
        if (g.slowerBall && g.phase == HitSixLogic.Phase.Delivery) {
            centeredText(text, "slower ball", Offset(size.width / 2, size.height * 0.2f), color = Color.White.copy(alpha = 0.6f), size = 14.sp)
        }
    }

    fun DrawScope.thumbnail(t: Float) {
        val f = field()
        ground(f)
        stumps(f, 1f, 1f, false)
        val p = (t * 0.45f) % 1f
        drawCircle(Ball, f.nearW * 0.05f * lerp(0.5f, 1.1f, p), Offset(f.cx, f.y(p) - f.nearW * 0.2f * sin(p * 3f)))
        drawLine(Bat, Offset(f.cx + f.nearW * 0.25f, f.y(0.8f)), Offset(f.cx + f.nearW * 0.05f, f.y(0.98f)), f.nearW * 0.1f, StrokeCap.Round)
    }
}
