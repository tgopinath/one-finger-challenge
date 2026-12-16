package com.gopinath.onefinger.games.ballescape

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import com.gopinath.onefinger.games.RenderKit.glowCircle

import com.gopinath.onefinger.domain.Characters
import com.gopinath.onefinger.games.CharacterArt
import com.gopinath.onefinger.games.CharacterArt.drawCharacter

object BallEscapeRenderer {
    private val Wall = Color(0xFF064E3B)
    private val WallEdge = Color(0xFF34D399)
    private val Floor = Color(0xFF0A0F0D)
    private val Ball = Color(0xFFA3E635)
    private val Coin = Color(0xFFFBBF24)

    fun DrawScope.render(g: BallEscapeLogic, @Suppress("UNUSED_PARAMETER") text: TextMeasurer) {
        drawRect(Wall)
        fun sy(wy: Float) = size.height - (wy - g.cameraY)
        if (g.nodes.size >= 2) {
            val corridor = Path()
            corridor.moveTo(g.nodes.first().left, sy(g.nodes.first().y))
            g.nodes.forEach { corridor.lineTo(it.left, sy(it.y)) }
            g.nodes.asReversed().forEach { corridor.lineTo(it.right, sy(it.y)) }
            corridor.close()
            drawPath(corridor, Floor)
            // Floor tiles to sell the maze look.
            val tile = size.minDimension * 0.08f
            var y = sy(g.cameraY) - ((g.cameraY % tile) + tile)
            while (y > -tile) {
                drawLine(Color.White.copy(alpha = 0.035f), Offset(0f, y), Offset(size.width, y), 1.5f)
                y -= tile
            }
            val edge = Path()
            edge.moveTo(g.nodes.first().left, sy(g.nodes.first().y))
            g.nodes.forEach { edge.lineTo(it.left, sy(it.y)) }
            drawPath(edge, WallEdge, style = Stroke(size.minDimension * 0.008f))
            val edgeR = Path()
            edgeR.moveTo(g.nodes.first().right, sy(g.nodes.first().y))
            g.nodes.forEach { edgeR.lineTo(it.right, sy(it.y)) }
            drawPath(edgeR, WallEdge, style = Stroke(size.minDimension * 0.008f))
        }
        for (b in g.blocks) {
            val top = sy(b.bottom)
            drawRoundRect(Color(0xFF10B981), Offset(b.left, top), Size(b.width, b.height), CornerRadius(b.height * 0.3f))
            drawRoundRect(Color(0xFF6EE7B7), Offset(b.left, top), Size(b.width, b.height * 0.3f), CornerRadius(b.height * 0.3f))
        }
        val cr = size.minDimension * 0.022f
        for (c in g.coins) {
            if (c.taken) continue
            val p = Offset(c.x, sy(c.y))
            val squash = kotlin.math.abs(kotlin.math.cos(g.elapsedMs / 300f + c.y))
            drawOval(Coin, Offset(p.x - cr * squash, p.y - cr), Size(2 * cr * squash.coerceAtLeast(0.15f), 2 * cr))
        }
        // Trail
        val ball = Offset(g.ballX, sy(g.ballY))
        // An unlocked character replaces the default ball; the hitbox is unchanged.
        val hero = CharacterArt.current.takeIf { it.id != Characters.DEFAULT }
        val trail = hero?.let { CharacterArt.body(it) } ?: Ball
        for (i in 1..6) {
            val back = Offset(-g.dir * i * g.ballRadius * 0.55f, i * g.ballRadius * 0.75f)
            drawCircle(trail.copy(alpha = 0.25f - i * 0.035f), g.ballRadius * (1f - i * 0.1f), ball + back)
        }
        if (hero == null) glowCircle(Ball, ball, g.ballRadius, 1.2f)
        else drawCharacter(hero, ball, g.ballRadius * 2f, g.dir.toFloat())
        g.crashedAt?.let { drawCircle(Color(0xFFEF4444).copy(alpha = 0.5f), g.ballRadius * 3f, Offset(it.first, sy(it.second)), style = Stroke(g.ballRadius * 0.3f)) }
    }

    fun DrawScope.thumbnail(t: Float) {
        drawRect(Wall)
        val path = Path().apply {
            moveTo(size.width * 0.15f, size.height)
            lineTo(size.width * 0.35f, size.height * 0.55f)
            lineTo(size.width * 0.15f, 0f)
            lineTo(size.width * 0.6f, 0f)
            lineTo(size.width * 0.8f, size.height * 0.55f)
            lineTo(size.width * 0.62f, size.height)
            close()
        }
        drawPath(path, Floor)
        drawPath(path, WallEdge, style = Stroke(size.minDimension * 0.015f))
        val y = size.height * (0.8f - (t * 0.15f % 0.5f))
        glowCircle(Ball, Offset(size.width * 0.5f, y), size.minDimension * 0.05f, 1.2f)
        drawCircle(Coin, size.minDimension * 0.035f, Offset(size.width * 0.5f, size.height * 0.22f))
    }
}
