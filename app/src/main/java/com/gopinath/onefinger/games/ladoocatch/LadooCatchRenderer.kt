package com.gopinath.onefinger.games.ladoocatch

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.games.RenderKit.centeredText
import com.gopinath.onefinger.games.RenderKit.verticalBackground
import kotlin.math.cos
import kotlin.math.sin

object LadooCatchRenderer {
    private val Ladoo = Color(0xFFF59E0B)
    private val LadooDot = Color(0xFFFCD34D)
    private val Gold = Color(0xFFFFE066)
    private val Chilli = Color(0xFF16A34A)
    private val Plate = Color(0xFFE5E7EB)

    fun DrawScope.ladoo(c: Offset, r: Float, golden: Boolean, spin: Float) {
        if (golden) drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = 0.5f), Color.Transparent), c, r * 2.2f), r * 2.2f, c)
        drawCircle(if (golden) Gold else Ladoo, r, c)
        // Little speckles of boondi.
        for (i in 0 until 7) {
            val a = spin + i * 0.9f
            val d = r * (0.25f + 0.5f * ((i * 37) % 10) / 10f)
            drawCircle(if (golden) Color.White else LadooDot, r * 0.12f, c + Offset(cos(a) * d, sin(a) * d))
        }
    }

    fun DrawScope.chilli(c: Offset, r: Float, spin: Float) {
        val dx = cos(spin) * r
        val dy = sin(spin) * r
        val body = Path().apply {
            moveTo(c.x - dx, c.y - dy)
            quadraticTo(c.x + dy * 0.6f, c.y - dx * 0.6f, c.x + dx * 1.1f, c.y + dy * 1.1f)
        }
        drawPath(body, Chilli, style = Stroke(r * 0.55f, cap = StrokeCap.Round))
        drawLine(Color(0xFF365314), Offset(c.x - dx, c.y - dy), Offset(c.x - dx * 1.4f, c.y - dy * 1.4f - r * 0.2f), r * 0.2f, StrokeCap.Round)
    }

    fun DrawScope.render(g: LadooCatchLogic, text: TextMeasurer) {
        verticalBackground(Color(0xFF7C2D12), Color(0xFF431407))
        // Festive bunting along the top.
        val n = 9
        for (i in 0 until n) {
            val x = size.width * (i + 0.5f) / n
            val y = size.height * 0.15f
            val s = size.width / n * 0.35f
            val p = Path().apply { moveTo(x - s, y); lineTo(x + s, y); lineTo(x, y + s * 1.4f); close() }
            drawPath(p, if (i % 2 == 0) Color(0xFFFACC15).copy(alpha = 0.5f) else Color(0xFFF472B6).copy(alpha = 0.5f))
        }
        // Column guides.
        for (c in 1 until LadooCatchLogic.COLUMNS) {
            val x = g.columnWidth * c
            drawLine(Color.White.copy(alpha = 0.05f), Offset(x, size.height * 0.2f), Offset(x, g.plateY), size.width * 0.003f)
        }
        val spin = g.elapsedMs / 300f
        for (d in g.drops) {
            val c = Offset(g.columnCenter(d.column), d.y)
            when (d.kind) {
                LadooCatchLogic.Kind.Ladoo -> ladoo(c, g.radius, false, spin + d.id)
                LadooCatchLogic.Kind.Golden -> ladoo(c, g.radius, true, spin + d.id)
                LadooCatchLogic.Kind.Chilli -> chilli(c, g.radius, spin * 0.6f + d.id)
            }
        }
        // Plate (a steel thali).
        val pw = g.plateWidth
        val ph = g.plateHeight
        drawOval(Color.Black.copy(alpha = 0.3f), Offset(g.plateX - pw / 2, g.plateY + ph * 0.2f), Size(pw, ph * 1.2f))
        drawOval(Plate, Offset(g.plateX - pw / 2, g.plateY - ph / 2), Size(pw, ph))
        drawOval(Color(0xFF9CA3AF), Offset(g.plateX - pw * 0.38f, g.plateY - ph * 0.3f), Size(pw * 0.76f, ph * 0.6f), style = Stroke(ph * 0.1f))
        // Selected column hint.
        drawRoundRect(Color.White.copy(alpha = 0.08f), Offset(g.columnWidth * g.column, g.plateY + ph), Size(g.columnWidth, size.height * 0.012f), CornerRadius(size.height * 0.006f))
        for (s in g.splashes) {
            val t = ((g.elapsedMs - s.atMs) / 600f).coerceIn(0f, 1f)
            val label = when {
                !s.caught -> "dropped"
                s.kind == LadooCatchLogic.Kind.Chilli -> "spicy!"
                else -> "+${s.points}"
            }
            val color = when {
                !s.caught || s.kind == LadooCatchLogic.Kind.Chilli -> Color(0xFFF87171)
                s.kind == LadooCatchLogic.Kind.Golden -> Gold
                else -> Color.White
            }
            centeredText(text, label, Offset(s.x, s.y - g.radius * (1.5f + t * 3f)), color = color, size = 16.sp, alpha = 1f - t)
        }
        if (g.elapsedMs < 3_000) centeredText(text, "Tap a column to slide the plate", Offset(size.width / 2, size.height * 0.94f), alpha = 1f - g.elapsedMs / 3_000f, size = 16.sp)
    }

    fun DrawScope.thumbnail(t: Float) {
        verticalBackground(Color(0xFFB45309), Color(0xFF431407))
        val r = size.minDimension * 0.08f
        ladoo(Offset(size.width * 0.3f, size.height * (0.2f + (t * 0.2f) % 0.5f)), r, false, t)
        ladoo(Offset(size.width * 0.7f, size.height * (0.15f + (t * 0.15f + 0.3f) % 0.5f)), r, true, t)
        chilli(Offset(size.width * 0.5f, size.height * 0.35f), r, t)
        val pw = size.width * 0.4f
        drawOval(Plate, Offset(size.width * 0.3f, size.height * 0.8f), Size(pw, size.height * 0.08f))
        ladoo(Offset(size.width * 0.5f, size.height * 0.79f), r, false, 0f)
    }
}
