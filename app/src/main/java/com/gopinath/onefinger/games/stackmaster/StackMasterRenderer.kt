package com.gopinath.onefinger.games.stackmaster

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit.centeredText
import com.gopinath.onefinger.games.RenderKit.hsv

object StackMasterRenderer {

    /** Draws a 3D slab: front face plus a slanted top face for depth. */
    private fun DrawScope.slab(left: Float, right: Float, bottom: Float, h: Float, hue: Float, alpha: Float = 1f) {
        val depth = h * 0.9f
        val front = hsv(hue, 0.55f, 0.85f, alpha)
        val top = hsv(hue, 0.4f, 1f, alpha)
        val side = hsv(hue, 0.6f, 0.65f, alpha)
        drawRect(front, Offset(left, bottom - h), Size(right - left, h))
        val topPath = Path().apply {
            moveTo(left, bottom - h)
            lineTo(left + depth * 0.6f, bottom - h - depth * 0.5f)
            lineTo(right + depth * 0.6f, bottom - h - depth * 0.5f)
            lineTo(right, bottom - h)
            close()
        }
        drawPath(topPath, top)
        val sidePath = Path().apply {
            moveTo(right, bottom - h)
            lineTo(right + depth * 0.6f, bottom - h - depth * 0.5f)
            lineTo(right + depth * 0.6f, bottom - depth * 0.5f)
            lineTo(right, bottom)
            close()
        }
        drawPath(sidePath, side)
    }

    fun DrawScope.render(g: StackMasterLogic, text: TextMeasurer) {
        val topHue = g.layers.last().hue
        drawRect(Brush.verticalGradient(listOf(hsv(topHue + 180f, 0.35f, 0.32f), hsv(topHue + 200f, 0.45f, 0.12f))))
        val h = size.minDimension * 0.06f
        val topIndex = g.layers.lastIndex
        val anchor = size.height * 0.58f
        fun bottomFor(i: Int) = anchor + (topIndex - i) * h
        for (i in g.layers.indices) {
            val b = bottomFor(i)
            if (b - h > size.height) continue
            val l = g.layers[i]
            slab(l.left, l.right, b, h, l.hue)
        }
        for (c in g.chips) {
            val t = ((g.elapsedMs - c.atMs) / 1000f).coerceIn(0f, 1f)
            slab(c.left, c.right, bottomFor(c.layer) + t * t * size.height * 0.7f, h, c.hue, 1f - t)
        }
        if (g.status == com.gopinath.onefinger.core.engine.RunStatus.Running) {
            slab(g.sliderLeft, g.sliderLeft + g.sliderWidth, bottomFor(topIndex + 1), h, (topHue + 9f) % 360f)
        }
        val since = g.elapsedMs - g.lastPerfectAtMs
        if (since < 600) {
            val t = since / 600f
            val top = g.layers.last()
            drawRect(
                Color.White.copy(alpha = 0.7f * (1 - t)), Offset(top.left - t * h, bottomFor(topIndex) - h - t * h * 0.5f),
                Size(top.width + 2 * t * h, h + t * h), style = androidx.compose.ui.graphics.drawscope.Stroke(h * 0.08f),
            )
        }
        centeredText(text, "${g.towerHeight}", Offset(size.width / 2, size.height * 0.24f), color = Color.White.copy(alpha = 0.18f), size = 96.sp)
    }

    fun DrawScope.thumbnail(t: Float) {
        drawRect(Brush.verticalGradient(listOf(Color(0xFF134E4A), Color(0xFF042F2E))))
        val h = size.height * 0.09f
        for (i in 0 until 6) {
            val w = size.width * (0.5f - i * 0.02f)
            val left = size.width * 0.22f + i * size.width * 0.01f
            slab(left, left + w, size.height * 0.92f - i * h, h, 160f + i * 14f)
        }
        val x = size.width * (0.1f + 0.4f * (0.5f + 0.5f * kotlin.math.sin(t * 2f)))
        slab(x, x + size.width * 0.38f, size.height * 0.92f - 6 * h - h * 0.6f, h, 160f + 6 * 14f)
    }
}
