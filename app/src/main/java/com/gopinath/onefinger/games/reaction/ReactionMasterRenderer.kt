package com.gopinath.onefinger.games.reaction

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit.centeredText
import com.gopinath.onefinger.games.reaction.ReactionMasterLogic.Phase

object ReactionMasterRenderer {
    private val Wait = Color(0xFF7F1D1D)
    private val Go = Color(0xFF16A34A)
    private val Neutral = Color(0xFF1E1B4B)

    fun DrawScope.render(g: ReactionMasterLogic, text: TextMeasurer) {
        val c = Offset(size.width / 2, size.height / 2)
        val u = size.minDimension
        when (g.phase) {
            Phase.Waiting -> {
                drawRect(Brush.radialGradient(listOf(Color(0xFF991B1B), Wait), c, size.maxDimension * 0.7f))
                val pulse = 0.5f + 0.5f * kotlin.math.sin(g.elapsedMs / 260f)
                drawCircle(Color.White.copy(alpha = 0.06f + 0.05f * pulse), u * (0.32f + 0.03f * pulse), c)
                centeredText(text, "Wait for green…", c, size = 30.sp)
                centeredText(text, "Tapping early is a false start", c + Offset(0f, u * 0.12f), color = Color.White.copy(alpha = 0.7f), size = 14.sp, weight = FontWeight.Medium)
            }
            Phase.Signal -> {
                drawRect(Brush.radialGradient(listOf(Color(0xFF4ADE80), Go), c, size.maxDimension * 0.7f))
                drawCircle(Color.White.copy(alpha = 0.25f), u * 0.34f, c, style = Stroke(u * 0.02f))
                centeredText(text, "TAP!", c, size = 72.sp)
            }
            Phase.Result -> {
                drawRect(Brush.radialGradient(listOf(Color(0xFF312E81), Neutral), c, size.maxDimension * 0.7f))
                val ms = g.lastMs ?: 0
                centeredText(text, "$ms ms", c, size = 64.sp)
                centeredText(text, verdict(ms), c + Offset(0f, u * 0.14f), color = Color(0xFF22D3EE), size = 18.sp, weight = FontWeight.Bold)
                centeredText(text, "+${ReactionMasterLogic.pointsFor(ms)}", c - Offset(0f, u * 0.16f), color = Color(0xFFFBBF24), size = 22.sp)
            }
            Phase.FalseStart -> {
                drawRect(Color(0xFF450A0A))
                centeredText(text, "False start", c, size = 40.sp)
                centeredText(text, "Wait for the green screen", c + Offset(0f, u * 0.12f), color = Color.White.copy(alpha = 0.7f), size = 14.sp, weight = FontWeight.Medium)
            }
            Phase.Done -> drawRect(Neutral)
        }
        // Round history dots
        val n = g.times.size + g.falseStarts
        val dotR = u * 0.014f
        for (i in 0 until n.coerceAtMost(12)) {
            val x = size.width / 2 + (i - (n.coerceAtMost(12) - 1) / 2f) * dotR * 3.2f
            drawCircle(Color.White.copy(alpha = 0.8f), dotR, Offset(x, size.height * 0.84f))
        }
    }

    fun verdict(ms: Long) = when {
        ms < 180 -> "Lightning!"
        ms < 230 -> "Speed demon"
        ms < 280 -> "Sharp"
        ms < 350 -> "Good"
        else -> "Keep practising"
    }

    fun DrawScope.thumbnail(t: Float) {
        val on = (t % 2.4f) > 1.4f
        drawRect(if (on) Go else Wait)
        val c = Offset(size.width / 2, size.height / 2)
        drawCircle(Color.White.copy(alpha = 0.18f), size.minDimension * 0.3f, c)
        drawCircle(Color.White, size.minDimension * 0.12f, c, style = Stroke(size.minDimension * 0.025f))
        drawLine(Color.White, c, c + Offset(0f, -size.minDimension * 0.09f), size.minDimension * 0.025f)
    }
}
