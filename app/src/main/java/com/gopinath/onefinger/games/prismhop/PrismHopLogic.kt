package com.gopinath.onefinger.games.prismhop

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.Geometry

/**
 * Prism Hop: tap to hop the ball upward through gates made of sliding colour bands. The ball can
 * only pass through the band that matches its colour. Prisms between gates change its colour.
 * Touch any other colour, or fall off the bottom, and the run ends.
 *
 * World coordinates: y grows upward; [cameraY] is the world y at the bottom of the screen.
 */
class PrismHopLogic : BaseGame() {
    override val id = GameId.PRISM_HOP

    data class Gate(
        val y: Float,
        val thickness: Float,
        /** Colour index for each band, left to right, repeated around the wrap. */
        val bands: IntArray,
        val speed: Float,
        var offset: Float,
        var passed: Boolean = false,
    ) {
        /** Colour index under world x (bands slide and wrap around the screen width). */
        fun colorAt(x: Float, width: Float): Int {
            val bandW = width / bands.size * 2f // two bands per screen width → wide, readable bands
            var p = (x - offset) % (bandW * bands.size)
            if (p < 0) p += bandW * bands.size
            return bands[(p / bandW).toInt().coerceIn(0, bands.lastIndex)]
        }
    }

    data class Prism(val x: Float, val y: Float, var taken: Boolean = false)

    val gates = ArrayList<Gate>()
    val prisms = ArrayList<Prism>()
    var ballX = 0f
        private set
    var ballY = 0f
        private set
    var ballColor = 0
        private set
    var cameraY = 0f
        private set
    var started = false
        private set
    private var vy = 0f
    private var nextGateY = 0f
    var gatesPassed = 0
        private set
    var prismsTaken = 0
        private set
    var hitGate: Gate? = null
        private set

    val ballRadius get() = unit * 0.032f
    private val jumpVelocity get() = unit * 1.25f
    private val gravity get() = unit * 3.4f

    override fun onStart() {
        gates.clear(); prisms.clear()
        ballX = width / 2f
        ballY = height * 0.22f
        cameraY = 0f
        vy = 0f
        started = false
        gatesPassed = 0; prismsTaken = 0; hitGate = null
        ballColor = rng.int(0, COLORS)
        nextGateY = height * 0.62f
        while (nextGateY < height * 2.5f) spawnGate()
    }

    fun gateSpacing(): Float = unit * Difficulty.asymptotic(gatesPassed / 30f, 0.95f, 0.7f, 1.0f)
    fun bandSpeed(): Float = unit * Difficulty.asymptotic(gatesPassed / 30f, 0.18f, 0.7f, 1.1f)

    private fun spawnGate() {
        // Every gate contains every colour so a pass is always possible.
        val order = (0 until COLORS).toMutableList()
        for (i in order.indices.reversed()) {
            val j = rng.int(0, i + 1)
            val t = order[i]; order[i] = order[j]; order[j] = t
        }
        val dir = if (rng.chance(0.5f)) 1f else -1f
        gates += Gate(nextGateY, unit * 0.045f, order.toIntArray(), dir * bandSpeed(), rng.range(0f, width))
        prisms += Prism(width / 2f, nextGateY + gateSpacing() / 2f)
        nextGateY += gateSpacing()
    }

    override fun step(dtMs: Long) {
        val s = dtMs / 1000f
        gates.forEach { it.offset += it.speed * s }
        if (!started) return
        vy -= gravity * s
        ballY += vy * s
        // Camera follows upward only.
        val targetCam = ballY - height * 0.45f
        if (targetCam > cameraY) cameraY = targetCam
        if (ballY - ballRadius < cameraY) {
            emit(GameEvent.Fail)
            finish()
            return
        }
        checkCollisions()
        // Keep gates ahead, recycle behind.
        while (nextGateY < cameraY + height * 2f) spawnGate()
        gates.removeAll { it.y < cameraY - height * 0.2f }
        prisms.removeAll { it.y < cameraY - height * 0.2f }
    }

    internal fun checkCollisions() {
        for (g in gates) {
            val top = g.y + g.thickness / 2
            val bottom = g.y - g.thickness / 2
            val overlapsBand = ballY + ballRadius > bottom && ballY - ballRadius < top
            if (overlapsBand) {
                val probe = ballRadius * 0.55f
                val left = g.colorAt(ballX - probe, width)
                val right = g.colorAt(ballX + probe, width)
                if (left != ballColor || right != ballColor) {
                    hitGate = g
                    emit(GameEvent.Fail)
                    finish()
                    return
                }
            }
            if (!g.passed && ballY - ballRadius > top) {
                g.passed = true
                gatesPassed++
                addScore(1)
                emit(GameEvent.Hit)
                if (gatesPassed % 10 == 0) emit(GameEvent.LevelUp)
            }
        }
        for (p in prisms) {
            if (!p.taken && Geometry.circlesOverlap(ballX, ballY, ballRadius, p.x, p.y, unit * 0.035f)) {
                p.taken = true
                prismsTaken++
                ballColor = (ballColor + 1 + rng.int(0, COLORS - 1)) % COLORS
                addScore(1)
                emit(GameEvent.Coin)
            }
        }
    }

    override fun handleTap(x: Float, y: Float) {
        started = true
        vy = jumpVelocity
        emit(GameEvent.Tap)
    }

    override fun onContinue() {
        // Clear the gate that was hit and give the ball a lift.
        hitGate?.let { gates.remove(it) }
        hitGate = null
        ballY = ballY.coerceAtLeast(cameraY + height * 0.3f)
        vy = jumpVelocity
    }

    /** Test hook: place the ball. */
    internal fun placeBall(x: Float, y: Float, color: Int) {
        ballX = x; ballY = y; ballColor = color; started = true
    }

    override fun stats() = mapOf("gates" to gatesPassed.toLong(), "prisms" to prismsTaken.toLong())
    override fun highlights() = listOf("$gatesPassed gates", "$prismsTaken prisms")

    companion object {
        const val COLORS = 4
    }
}
