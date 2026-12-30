package com.gopinath.onefinger.games.reelrush

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit
import com.gopinath.onefinger.games.RenderKit.centeredText
import com.gopinath.onefinger.games.RenderKit.verticalBackground
import com.gopinath.onefinger.games.reelrush.ReelRushLogic.Topic
import kotlin.math.cos
import kotlin.math.sin

object ReelRushRenderer {
    private val Heart = Color(0xFFF43F5E)

    fun colorOf(t: Topic): Color = when (t) {
        Topic.Food -> Color(0xFFF97316)
        Topic.Pets -> Color(0xFFA16207)
        Topic.Music -> Color(0xFF8B5CF6)
        Topic.Travel -> Color(0xFF0EA5E9)
        Topic.Sport -> Color(0xFF16A34A)
        Topic.Dance -> Color(0xFFEC4899)
    }

    /** Simple original glyphs for each topic, drawn inside a circle of radius [r]. */
    fun DrawScope.icon(t: Topic, c: Offset, r: Float) {
        val ink = Color.White
        when (t) {
            Topic.Food -> {
                drawArc(ink, 0f, 180f, true, c - Offset(r * 0.7f, r * 0.55f), Size(r * 1.4f, r * 1.1f))
                for (i in -1..1) drawLine(ink.copy(alpha = 0.8f), c + Offset(i * r * 0.3f, -r * 0.1f), c + Offset(i * r * 0.3f + r * 0.08f, -r * 0.6f), r * 0.1f, StrokeCap.Round)
            }
            Topic.Pets -> {
                drawOval(ink, c + Offset(-r * 0.35f, -r * 0.05f), Size(r * 0.7f, r * 0.6f))
                for ((dx, dy) in listOf(-0.5f to -0.35f, -0.18f to -0.62f, 0.18f to -0.62f, 0.5f to -0.35f)) drawCircle(ink, r * 0.15f, c + Offset(dx * r, dy * r))
            }
            Topic.Music -> {
                drawCircle(ink, r * 0.22f, c + Offset(-r * 0.2f, r * 0.35f))
                drawLine(ink, c + Offset(r * 0.0f, r * 0.35f), c + Offset(0f, -r * 0.6f), r * 0.1f)
                drawLine(ink, c + Offset(0f, -r * 0.6f), c + Offset(r * 0.4f, -r * 0.35f), r * 0.12f, StrokeCap.Round)
            }
            Topic.Travel -> {
                drawLine(ink, c + Offset(0f, -r * 0.7f), c + Offset(0f, r * 0.6f), r * 0.16f, StrokeCap.Round)
                drawLine(ink, c + Offset(-r * 0.65f, r * 0.05f), c + Offset(r * 0.65f, r * 0.05f), r * 0.14f, StrokeCap.Round)
                drawLine(ink, c + Offset(-r * 0.3f, r * 0.55f), c + Offset(r * 0.3f, r * 0.55f), r * 0.1f, StrokeCap.Round)
            }
            Topic.Sport -> {
                drawCircle(ink, r * 0.6f, c, style = Stroke(r * 0.1f))
                drawLine(ink, c + Offset(-r * 0.6f, 0f), c + Offset(r * 0.6f, 0f), r * 0.08f)
                drawArc(ink, -60f, 120f, false, c - Offset(r * 0.9f, r * 0.6f), Size(r * 0.9f, r * 1.2f), style = Stroke(r * 0.08f))
                drawArc(ink, 120f, 120f, false, c - Offset(0f, r * 0.6f), Size(r * 0.9f, r * 1.2f), style = Stroke(r * 0.08f))
            }
            Topic.Dance -> {
                val path = Path()
                for (i in 0 until 10) {
                    val a = RenderKit.radians(-90.0 + i * 36.0)
                    val rr = if (i % 2 == 0) r * 0.7f else r * 0.3f
                    val p = c + Offset((cos(a) * rr).toFloat(), (sin(a) * rr).toFloat())
                    if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y)
                }
                path.close()
                drawPath(path, ink)
            }
        }
    }

    private fun DrawScope.heart(c: Offset, r: Float, color: Color) {
        drawCircle(color, r * 0.5f, c + Offset(-r * 0.45f, -r * 0.2f))
        drawCircle(color, r * 0.5f, c + Offset(r * 0.45f, -r * 0.2f))
        val p = Path().apply {
            moveTo(c.x - r * 0.93f, c.y - r * 0.05f)
            lineTo(c.x + r * 0.93f, c.y - r * 0.05f)
            lineTo(c.x, c.y + r * 0.9f)
            close()
        }
        drawPath(p, color)
    }

    private fun DrawScope.card(left: Float, top: Float, w: Float, h: Float, topic: Topic, text: TextMeasurer?, alpha: Float = 1f) {
        val col = colorOf(topic)
        drawRoundRect(
            Brush.verticalGradient(listOf(col.copy(alpha = alpha), col.copy(red = col.red * 0.5f, green = col.green * 0.5f, blue = col.blue * 0.5f, alpha = alpha)), top, top + h),
            Offset(left, top), Size(w, h), CornerRadius(h * 0.12f),
        )
        icon(topic, Offset(left + w * 0.28f, top + h * 0.5f), h * 0.3f)
        // Fake progress bar of a short video.
        drawRoundRect(Color.White.copy(alpha = 0.25f), Offset(left + w * 0.08f, top + h * 0.86f), Size(w * 0.84f, h * 0.035f), CornerRadius(h))
        text?.let { centeredText(it, "#${topic.label.lowercase()}", Offset(left + w * 0.68f, top + h * 0.45f), size = 20.sp) }
    }

    fun DrawScope.render(g: ReelRushLogic, text: TextMeasurer) {
        verticalBackground(Color(0xFF0A0A0A), Color(0xFF1F1F2E))
        val now = g.elapsedMs
        val ch = g.cardHeight
        clipRect(top = g.feedTop) {
            for (c in g.cards) {
                if (c.top > size.height || c.top + ch < g.feedTop) continue
                val shake = if (c.wrongAtMs >= 0 && now - c.wrongAtMs < 300) sin((now - c.wrongAtMs) / 20f) * ch * 0.05f else 0f
                card(g.cardLeft + shake, c.top, g.cardWidth, ch, c.topic, text, if (c.handled) 0.55f else 1f)
                if (c.likedAtMs >= 0) {
                    val t = ((now - c.likedAtMs) / 500f).coerceIn(0f, 1f)
                    heart(Offset(g.cardLeft + g.cardWidth * 0.86f, c.top + ch * 0.25f), ch * 0.14f * (1 + 0.3f * (1 - t)), Heart)
                }
                if (c.wrongAtMs >= 0) {
                    centeredText(text, "Not trending!", Offset(g.cardLeft + g.cardWidth / 2, c.top + ch * 0.8f), color = Color.White, size = 14.sp)
                }
            }
        }
        // Trend banner under the HUD.
        val bh = size.height * 0.06f
        val by = g.feedTop - bh - size.height * 0.012f
        val sinceSwitch = now - g.trendChangedAtMs
        val pulse = if (sinceSwitch < 600) 1f - sinceSwitch / 600f else 0f
        val bw = g.cardWidth
        drawRoundRect(colorOf(g.trend), Offset(g.cardLeft, by), Size(bw, bh), CornerRadius(bh / 2))
        if (pulse > 0) drawRoundRect(Color.White.copy(alpha = pulse * 0.6f), Offset(g.cardLeft - pulse * bh * 0.3f, by - pulse * bh * 0.15f), Size(bw + pulse * bh * 0.6f, bh * (1 + pulse * 0.3f)), CornerRadius(bh / 2), style = Stroke(bh * 0.06f))
        icon(g.trend, Offset(g.cardLeft + bh * 0.7f, by + bh / 2), bh * 0.38f)
        centeredText(text, "Trending now: #${g.trend.label.lowercase()}", Offset(g.cardLeft + bw / 2 + bh * 0.3f, by + bh / 2), size = 16.sp)
        if (now < 3_000) {
            centeredText(text, "Tap only the trending reels", Offset(size.width / 2, size.height * 0.95f), alpha = 1f - now / 3_000f, size = 16.sp)
        }
    }

    fun DrawScope.thumbnail(t: Float) {
        verticalBackground(Color(0xFF111827), Color(0xFF4C0519))
        val ch = size.height * 0.34f
        val cw = size.width * 0.8f
        val left = (size.width - cw) / 2
        val scroll = (t * 0.25f % 1f) * (ch * 1.1f)
        val topics = listOf(Topic.Music, Topic.Food, Topic.Dance, Topic.Pets)
        for (i in topics.indices) {
            val top = size.height * 0.1f + i * ch * 1.1f - scroll
            if (top > size.height || top + ch < 0) continue
            card(left, top, cw, ch, topics[i], null)
        }
        heart(Offset(size.width * 0.78f, size.height * 0.28f), size.height * 0.08f, Heart)
    }
}
