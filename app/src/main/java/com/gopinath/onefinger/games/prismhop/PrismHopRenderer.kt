package com.gopinath.onefinger.games.prismhop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextMeasurer
import com.gopinath.onefinger.games.RenderKit
import com.gopinath.onefinger.games.RenderKit.glowCircle
import com.gopinath.onefinger.games.RenderKit.verticalBackground

object PrismHopRenderer {
    val Colors = listOf(Color(0xFF22D3EE), Color(0xFFF472B6), Color(0xFFFBBF24), Color(0xFFA78BFA))

    fun DrawScope.render(g: PrismHopLogic, @Suppress("UNUSED_PARAMETER") text: TextMeasurer) {
        verticalBackground(Color(0xFF05060A), Color(0xFF111827))
        // Parallax stars
        val star = Color.White.copy(alpha = 0.35f)
        for (i in 0 until 40) {
            val sx = ((i * 97) % 100) / 100f * size.width
            val sy = (((i * 53) % 100) / 100f * size.height + g.cameraY * 0.2f) % size.height
            drawCircle(star, 1.5f + (i % 3), Offset(sx, size.height - sy))
        }
        fun screenY(worldY: Float) = size.height - (worldY - g.cameraY)
        val bandW = size.width / PrismHopLogic.COLORS * 2f
        for (gate in g.gates) {
            if (gate.smashed) continue
            val y = screenY(gate.y)
            if (y < -50 || y > size.height + 50) continue
            val th = gate.thickness
            clipRect(0f, y - th / 2, size.width, y + th / 2) {
                val pattern = bandW * gate.bands.size
                var start = (gate.offset % pattern)
                if (start > 0) start -= pattern
                var x = start
                var i = 0
                while (x < size.width) {
                    val col = Colors[gate.bands[i % gate.bands.size]]
                    drawRect(col, Offset(x, y - th / 2), Size(bandW + 1f, th))
                    x += bandW
                    i++
                }
            }
            drawRect(Color.White.copy(alpha = 0.15f), Offset(0f, y - th / 2), Size(size.width, th * 0.2f))
        }
        for (p in g.prisms) {
            if (p.taken) continue
            val c = Offset(p.x, screenY(p.y))
            val r = size.minDimension * 0.035f
            rotate(g.elapsedMs / 6f, c) {
                for (q in 0 until 4) {
                    val path = Path().apply {
                        moveTo(c.x, c.y)
                        val a1 = RenderKit.radians(q * 90.0)
                        val a2 = RenderKit.radians(q * 90.0 + 90)
                        lineTo(c.x + (kotlin.math.cos(a1) * r).toFloat(), c.y + (kotlin.math.sin(a1) * r).toFloat())
                        lineTo(c.x + (kotlin.math.cos(a2) * r).toFloat(), c.y + (kotlin.math.sin(a2) * r).toFloat())
                        close()
                    }
                    drawPath(path, Colors[q])
                }
            }
        }
        val ball = Offset(g.ballX, screenY(g.ballY))
        if (g.blazing) {
            // Prism Blaze: white-hot ball with a pulsing halo; it fades in the last second.
            val left = (g.blazeEndsAtMs - g.elapsedMs).coerceAtLeast(0)
            val a = if (left < 1000) left / 1000f else 1f
            drawCircle(Color.White.copy(alpha = (0.18f + 0.1f * kotlin.math.sin(g.elapsedMs / 90f)) * a), g.ballRadius * 2.6f, ball)
            glowCircle(Color.White, ball, g.ballRadius * 1.1f, glow = 2f)
        } else glowCircle(Colors[g.ballColor], ball, g.ballRadius, glow = 1.2f)
        if (!g.blazing && g.streak > 0) {
            // streak pips under the ball: how close the next blaze is
            val r = g.ballRadius * 0.22f
            for (i in 0 until PrismHopLogic.BLAZE_STREAK) {
                val c = Offset(ball.x + (i - (PrismHopLogic.BLAZE_STREAK - 1) / 2f) * r * 3f, ball.y + g.ballRadius * 2.2f)
                drawCircle(if (i < g.streak) Color.White else Color.White.copy(alpha = 0.2f), r, c)
            }
        }
        drawCircle(Color.White.copy(alpha = 0.5f), g.ballRadius * 0.35f, ball - Offset(g.ballRadius * 0.3f, g.ballRadius * 0.3f))
        if (!g.started) {
            drawCircle(Color.White.copy(alpha = 0.12f + 0.08f * kotlin.math.sin(g.elapsedMs / 200f)), g.ballRadius * 2.4f, ball)
        }
    }

    fun DrawScope.thumbnail(t: Float) {
        verticalBackground(Color(0xFF05060A), Color(0xFF1E1B4B))
        val bandW = size.width / 2f
        listOf(0.3f, 0.66f).forEachIndexed { gi, gy ->
            val y = size.height * gy
            val shift = (t * 40f * (if (gi == 0) 1 else -1)) % (bandW * 4)
            for (i in -1..4) {
                drawRect(Colors[(i + 4 + gi) % 4], Offset(i * bandW + shift - bandW * 2, y), Size(bandW + 1, size.height * 0.07f))
            }
        }
        glowCircle(Colors[0], Offset(size.width / 2, size.height * (0.86f - 0.05f * kotlin.math.abs(kotlin.math.sin(t * 3f)))), size.minDimension * 0.06f, 1.3f)
    }
}
