package com.gopinath.onefinger.games.dontouchred

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.core.engine.Geometry

/**
 * Don't Touch Red: circles drift in and fade. Tap green and blue, never red.
 * A red tap ends the run at once; letting a good circle fade costs one of 3 lives.
 */
class DontTouchRedLogic : BaseGame() {
    override val id = GameId.DONT_TOUCH_RED

    enum class Kind { Green, Blue, Red }

    data class Circle(
        val id: Int,
        var x: Float,
        var y: Float,
        val vx: Float,
        val vy: Float,
        val radius: Float,
        val kind: Kind,
        val bornMs: Long,
        val lifeMs: Long,
    ) {
        fun progress(now: Long) = ((now - bornMs).toFloat() / lifeMs).coerceIn(0f, 1f)
    }

    data class Burst(val x: Float, val y: Float, val kind: Kind, val atMs: Long, val points: Int)

    val circles = ArrayList<Circle>()
    val bursts = ArrayList<Burst>()
    var tapped = 0
        private set
    var redHitAt: Pair<Float, Float>? = null
        private set
    private var nextSpawn = 0L
    private var nextId = 0

    override val maxLives: Int get() = 3

    private fun progress(): Float = elapsedMs / 1000f

    fun spawnIntervalMs(): Long = Difficulty.asymptotic(progress() / 40f, 900f, 280f, 1.4f).toLong()
    fun lifetimeMs(): Long = Difficulty.asymptotic(progress() / 40f, 2200f, 950f, 1.4f).toLong()
    fun redChance(): Float = Difficulty.asymptotic(progress() / 40f, 0.22f, 0.42f, 1.2f)

    override fun onStart() {
        circles.clear(); bursts.clear(); tapped = 0; nextId = 0; redHitAt = null
        nextSpawn = 300
    }

    override fun step(dtMs: Long) {
        val s = dtMs / 1000f
        val it = circles.iterator()
        while (it.hasNext()) {
            val c = it.next()
            c.x += c.vx * s
            c.y += c.vy * s
            if (c.x < c.radius || c.x > width - c.radius) c.x = c.x.coerceIn(c.radius, width - c.radius)
            if (elapsedMs - c.bornMs >= c.lifeMs) {
                it.remove()
                if (c.kind != Kind.Red) {
                    if (loseLife()) return
                }
            }
        }
        bursts.removeAll { elapsedMs - it.atMs > 500 }
        if (elapsedMs >= nextSpawn) {
            spawn()
            // Late game spawns pairs sometimes.
            if (elapsedMs > 20_000 && rng.chance(0.25f)) spawn()
            nextSpawn = elapsedMs + spawnIntervalMs()
        }
    }

    private fun spawn() {
        val small = rng.chance(0.2f)
        val r = unit * (if (small) 0.06f else rng.range(0.08f, 0.11f))
        val kind = when {
            rng.chance(redChance()) -> Kind.Red
            rng.chance(0.5f) -> Kind.Green
            else -> Kind.Blue
        }
        val speed = unit * Difficulty.asymptotic(progress() / 40f, 0.02f, 0.18f, 1.2f)
        repeat(8) {
            val x = rng.range(r, width - r)
            val y = rng.range(height * 0.16f + r, height - r)
            if (circles.none { Geometry.circlesOverlap(x, y, r, it.x, it.y, it.radius) }) {
                circles += Circle(nextId++, x, y, rng.range(-speed, speed), rng.range(-speed, speed), r, kind, elapsedMs, lifetimeMs())
                return
            }
        }
    }

    override fun handleTap(x: Float, y: Float) {
        val c = circles.lastOrNull { Geometry.pointInCircle(x, y, it.x, it.y, it.radius * 1.1f) }
        if (c == null) {
            emit(GameEvent.Tap)
            return
        }
        circles.remove(c)
        if (c.kind == Kind.Red) {
            redHitAt = c.x to c.y
            bursts += Burst(c.x, c.y, c.kind, elapsedMs, 0)
            emit(GameEvent.Fail)
            finish()
            return
        }
        val points = pointsFor(c.radius / unit)
        tapped++
        addScore(points)
        bursts += Burst(c.x, c.y, c.kind, elapsedMs, points)
        emit(if (points > 1) GameEvent.Perfect else GameEvent.Hit)
    }

    override fun onContinue() {
        circles.removeAll { it.kind == Kind.Red }
        redHitAt = null
        nextSpawn = elapsedMs + 800
    }

    override fun stats() = mapOf("tapped" to tapped.toLong(), "survivedMs" to elapsedMs)
    override fun highlights() = listOf("$tapped circles", "Survived ${elapsedMs / 1000}s")

    companion object {
        /** Small circles (radius < 7% of the short side) are worth 2. */
        fun pointsFor(relativeRadius: Float) = if (relativeRadius < 0.07f) 2 else 1
    }
}
