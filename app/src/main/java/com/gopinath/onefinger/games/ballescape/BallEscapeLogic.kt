package com.gopinath.onefinger.games.ballescape

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Box
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.Geometry

/**
 * Ball Escape: the ball climbs a winding maze corridor on a diagonal. Each tap flips its
 * horizontal direction. Hit a wall or a block and the run ends. Coins are worth 5.
 *
 * World coordinates: y grows upward; [cameraY] is the world y at the bottom of the screen.
 */
class BallEscapeLogic : BaseGame() {
    override val id = GameId.BALL_ESCAPE

    /** Corridor node: the corridor's left and right wall x at world y. */
    data class Node(val y: Float, val left: Float, val right: Float)

    data class Coin(val x: Float, val y: Float, var taken: Boolean = false)

    val nodes = ArrayList<Node>()
    val blocks = ArrayList<Box>()
    val coins = ArrayList<Coin>()
    var ballX = 0f
        private set
    var ballY = 0f
        private set
    var dir = 1
        private set
    var cameraY = 0f
        private set
    var coinsTaken = 0
        private set
    var crashedAt: Pair<Float, Float>? = null
        private set
    private var startY = 0f

    val ballRadius get() = unit * 0.028f
    private val segment get() = unit * 0.32f
    val metres: Int get() = ((ballY - startY) / (unit * 0.1f)).toInt().coerceAtLeast(0)

    fun speed(): Float = unit * Difficulty.asymptotic(metres / 300f, 0.55f, 1.35f, 1.2f)
    fun corridorWidth(atY: Float): Float {
        val m = ((atY - startY) / (unit * 0.1f)).coerceAtLeast(0f)
        return width * Difficulty.asymptotic(m / 300f, 0.62f, 0.34f, 1.3f)
    }

    override fun onStart() {
        nodes.clear(); blocks.clear(); coins.clear()
        coinsTaken = 0; crashedAt = null
        ballX = width / 2
        ballY = height * 0.25f
        startY = ballY
        cameraY = 0f
        dir = if (rng.chance(0.5f)) 1 else -1
        // A straight, wide start so the first seconds are safe.
        var y = -segment
        while (y < height * 0.6f) {
            nodes += Node(y, width * 0.15f, width * 0.85f)
            y += segment
        }
        extend(height * 3f)
    }

    private fun extend(untilY: Float) {
        while (nodes.last().y < untilY) {
            val last = nodes.last()
            val y = last.y + segment
            val w = corridorWidth(y)
            val center = ((last.left + last.right) / 2 + rng.range(-1f, 1f) * width * 0.22f)
                .coerceIn(w / 2 + width * 0.04f, width - w / 2 - width * 0.04f)
            nodes += Node(y, center - w / 2, center + w / 2)
            // Obstacles and coins in the middle of the new segment.
            val midY = y - segment / 2
            val l = wallAt(midY, left = true)
            val r = wallAt(midY, left = false)
            if (y > height && rng.chance(0.35f) && r - l > ballRadius * 10) {
                val bw = (r - l) * rng.range(0.18f, 0.3f)
                val bx = rng.range(l + ballRadius * 3, r - ballRadius * 3 - bw)
                blocks += Box(bx, midY - unit * 0.02f, bx + bw, midY + unit * 0.02f)
            } else if (rng.chance(0.6f)) {
                coins += Coin(rng.range(l + ballRadius * 3, r - ballRadius * 3), midY)
            }
        }
    }

    /** Wall x at world y, linearly interpolated between nodes. */
    fun wallAt(y: Float, left: Boolean): Float {
        val i = nodes.indexOfLast { it.y <= y }.coerceAtLeast(0)
        val a = nodes[i]
        val b = nodes.getOrElse(i + 1) { a }
        val t = if (b.y == a.y) 0f else ((y - a.y) / (b.y - a.y)).coerceIn(0f, 1f)
        return if (left) a.left + (b.left - a.left) * t else a.right + (b.right - a.right) * t
    }

    override fun step(dtMs: Long) {
        val s = dtMs / 1000f
        val v = speed()
        ballY += v * s
        ballX += dir * v * 0.75f * s
        cameraY = ballY - height * 0.3f
        if (collides()) {
            crashedAt = ballX to ballY
            emit(GameEvent.Fail)
            finish()
            return
        }
        for (c in coins) {
            if (!c.taken && Geometry.circlesOverlap(ballX, ballY, ballRadius, c.x, c.y, unit * 0.025f)) {
                c.taken = true
                coinsTaken++
                emit(GameEvent.Coin)
            }
        }
        score = metres + coinsTaken * COIN_POINTS
        extend(cameraY + height * 2f)
        val floor = cameraY - height * 0.3f
        if (nodes.size > 3 && nodes[1].y < floor) nodes.removeAt(0)
        blocks.removeAll { it.top < floor }
        coins.removeAll { it.y < floor }
    }

    internal fun collides(): Boolean {
        if (ballX - ballRadius < wallAt(ballY, true) || ballX + ballRadius > wallAt(ballY, false)) return true
        return blocks.any { Geometry.circleIntersectsBox(ballX, ballY, ballRadius, it) }
    }

    override fun handleTap(x: Float, y: Float) {
        dir = -dir
        emit(GameEvent.Tap)
    }

    override fun onContinue() {
        crashedAt = null
        ballX = (wallAt(ballY, true) + wallAt(ballY, false)) / 2
        blocks.removeAll { it.bottom > ballY - unit * 0.1f && it.top < ballY + unit * 0.6f }
    }

    /** Test hook. */
    internal fun placeBall(x: Float, y: Float) {
        ballX = x; ballY = y
    }

    override fun stats() = mapOf("metres" to metres.toLong(), "coins" to coinsTaken.toLong())
    override fun highlights() = listOf("$metres m climbed", "$coinsTaken coins")

    companion object {
        const val COIN_POINTS = 5
    }
}
