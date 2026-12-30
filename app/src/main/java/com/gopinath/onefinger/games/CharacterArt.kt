package com.gopinath.onefinger.games

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.gopinath.onefinger.domain.Characters
import com.gopinath.onefinger.domain.Characters.Mark
import com.gopinath.onefinger.domain.Characters.Shape

/** Draws the unlockable characters. All art is generated in code. */
object CharacterArt {
    /** The character the game renderers draw; set by the play screen from the player's choice. */
    @Volatile var current: Characters.Character = Characters.byId(Characters.DEFAULT)

    fun body(c: Characters.Character) = Color(c.body)
    fun accent(c: Characters.Character) = Color(c.accent)

    /** Draws [c] centred on [center] in a box of side [s]. [look] = eye direction (-1..1). */
    fun DrawScope.drawCharacter(c: Characters.Character, center: Offset, s: Float, look: Float = 1f) {
        val body = body(c)
        val acc = accent(c)
        val tl = Offset(center.x - s / 2, center.y - s / 2)
        when (c.mark) {
            Mark.Tail -> for (i in 1..3) drawCircle(body.copy(alpha = 0.28f - i * 0.07f), s * (0.5f - i * 0.06f), center + Offset(-look * s * 0.32f * i, 0f))
            else -> Unit
        }
        when (c.shape) {
            Shape.Square -> drawRoundRect(body, tl, Size(s, s), CornerRadius(s * 0.28f))
            Shape.Blob -> drawRoundRect(body, tl + Offset(-s * 0.04f, s * 0.08f), Size(s * 1.08f, s * 0.92f), CornerRadius(s * 0.46f))
            Shape.Ball -> drawCircle(body, s / 2, center)
        }
        when (c.mark) {
            Mark.Bolt -> drawPath(Path().apply {
                moveTo(center.x - s * 0.05f, center.y - s * 0.05f); lineTo(center.x - s * 0.22f, center.y + s * 0.18f)
                lineTo(center.x - s * 0.1f, center.y + s * 0.18f); lineTo(center.x - s * 0.18f, center.y + s * 0.4f)
                lineTo(center.x + s * 0.05f, center.y + s * 0.1f); lineTo(center.x - s * 0.07f, center.y + s * 0.1f); close()
            }, acc)
            Mark.Leaf -> {
                drawLine(acc, Offset(center.x, tl.y + s * 0.08f), Offset(center.x, tl.y - s * 0.12f), s * 0.06f)
                drawOval(acc, Offset(center.x, tl.y - s * 0.24f), Size(s * 0.3f, s * 0.16f))
            }
            Mark.Flame -> drawPath(Path().apply {
                moveTo(center.x - s * 0.22f, tl.y + s * 0.02f); quadraticTo(center.x - s * 0.1f, tl.y - s * 0.35f, center.x, tl.y - s * 0.12f)
                quadraticTo(center.x + s * 0.12f, tl.y - s * 0.3f, center.x + s * 0.22f, tl.y + s * 0.02f); close()
            }, acc)
            Mark.Crown -> drawPath(Path().apply {
                moveTo(center.x - s * 0.3f, tl.y + s * 0.1f); lineTo(center.x - s * 0.3f, tl.y - s * 0.12f); lineTo(center.x - s * 0.15f, tl.y)
                lineTo(center.x, tl.y - s * 0.2f); lineTo(center.x + s * 0.15f, tl.y); lineTo(center.x + s * 0.3f, tl.y - s * 0.12f)
                lineTo(center.x + s * 0.3f, tl.y + s * 0.1f); close()
            }, acc)
            Mark.Pixels -> for (i in 0..2) for (j in 0..2) if ((i + j) % 2 == 0) drawRect(acc.copy(alpha = 0.55f), Offset(tl.x + s * (0.1f + i * 0.12f), center.y + s * (0.08f + j * 0.12f)), Size(s * 0.1f, s * 0.1f))
            Mark.Star -> drawPath(starPath(center + Offset(0f, s * 0.2f), s * 0.16f), acc)
            Mark.Stripes -> for (i in -1..1) drawLine(acc, Offset(center.x + i * s * 0.22f, center.y + s * 0.05f), Offset(center.x + i * s * 0.22f - s * 0.08f, center.y + s * 0.42f), s * 0.07f)
            Mark.Visor -> drawRoundRect(acc.copy(alpha = 0.85f), Offset(center.x - s * 0.34f, center.y - s * 0.3f), Size(s * 0.68f, s * 0.32f), CornerRadius(s * 0.16f))
            Mark.Antenna -> {
                drawLine(body, Offset(center.x, tl.y), Offset(center.x, tl.y - s * 0.22f), s * 0.05f)
                drawCircle(acc, s * 0.08f, Offset(center.x, tl.y - s * 0.24f))
            }
            else -> Unit
        }
        // Eyes
        val eyeY = center.y - s * 0.14f
        val ex = look * s * 0.06f
        if (c.mark == Mark.Glow) {
            for (dx in listOf(-0.16f, 0.16f)) {
                drawCircle(acc.copy(alpha = 0.3f), s * 0.13f, Offset(center.x + s * dx + ex, eyeY))
                drawCircle(acc, s * 0.07f, Offset(center.x + s * dx + ex, eyeY))
            }
        } else {
            val white = if (c.mark == Mark.Visor) Color.White.copy(alpha = 0.9f) else Color.White
            val pupil = if (c.mark == Mark.Visor) Color(0xFF38BDF8) else Color.Black
            for (dx in listOf(-0.16f, 0.16f)) {
                drawCircle(white, s * 0.1f, Offset(center.x + s * dx + ex, eyeY))
                drawCircle(pupil, s * 0.05f, Offset(center.x + s * dx + ex * 1.6f, eyeY))
            }
        }
        if (c.shape == Shape.Ball && c.mark == Mark.None) drawCircle(acc, s / 2, center, style = Stroke(s * 0.05f))
    }

    private fun starPath(c: Offset, r: Float) = Path().apply {
        for (i in 0 until 10) {
            val rr = if (i % 2 == 0) r else r * 0.45f
            val a = kotlin.math.PI / 5 * i - kotlin.math.PI / 2
            val p = Offset(c.x + (rr * kotlin.math.cos(a)).toFloat(), c.y + (rr * kotlin.math.sin(a)).toFloat())
            if (i == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
        }
        close()
    }
}
