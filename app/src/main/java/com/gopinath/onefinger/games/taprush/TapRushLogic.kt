package com.gopinath.onefinger.games.taprush

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.core.engine.Geometry

/**
 * Tap Rush: targets pop up and shrink away. Tap them before they vanish, never tap a skull.
 * Classic = 30 s, misses cost points. Endless = no clock, 3 lives, misses cost a life.
 */
class TapRushLogic : BaseGame() {
    override val id = GameId.TAP_RUSH

    data class Target(
        val id: Int,
        val x: Float,
        val y: Float,
        val radius: Float,
        val bornMs: Long,
        val lifeMs: Long,
        val danger: Boolean,
    ) {
        fun remaining(now: Long) = (lifeMs - (now - bornMs)).coerceAtLeast(0)
        fun progress(now: Long) = ((now - bornMs).toFloat() / lifeMs).coerceIn(0f, 1f)
    }

    data class Pop(val x: Float, val y: Float, val radius: Float, val atMs: Long, val good: Boolean, val points: Int)

    val targets = ArrayList<Target>()
    val pops = ArrayList<Pop>()
    var combo = 0
        private set
    var hits = 0
        private set
    var misses = 0
        private set
    var skullsHit = 0
        private set
    private var bestCombo = 0
    private var nextSpawnMs = 0L
    private var nextId = 0

    private val endless get() = config.mode == GameMode.ENDLESS
    override val maxLives: Int? get() = if (endless) 3 else null

    override fun defaultTimeLimit(mode: GameMode): Long? = if (mode == GameMode.ENDLESS) null else CLASSIC_MS

    /** Difficulty progress in ms; endless keeps ramping past 30 s. */
    private fun ramp(start: Float, end: Float): Float =
        if (endless) Difficulty.asymptotic(elapsedMs / 30_000f, start, end, 1.1f)
        else Difficulty.linear(elapsedMs, start, end, (timeLimitMs ?: CLASSIC_MS))

    fun spawnIntervalMs(): Long = ramp(750f, 300f).toLong()
    fun lifetimeMs(): Long = ramp(1600f, 750f).toLong()
    fun dangerChance(): Float = ramp(0.15f, 0.3f)

    override fun onStart() {
        targets.clear(); pops.clear()
        combo = 0; hits = 0; misses = 0; skullsHit = 0; bestCombo = 0; nextId = 0
        nextSpawnMs = 400
    }

    override fun step(dtMs: Long) {
        // Expire
        val it = targets.iterator()
        while (it.hasNext()) {
            val t = it.next()
            if (t.remaining(elapsedMs) == 0L) {
                it.remove()
                if (!t.danger) {
                    misses++
                    combo = 0
                    if (endless) {
                        if (loseLife()) return
                    } else {
                        addScore(-EXPIRE_PENALTY)
                        emit(GameEvent.Miss)
                    }
                    pops += Pop(t.x, t.y, t.radius, elapsedMs, false, -EXPIRE_PENALTY)
                }
            }
        }
        pops.removeAll { elapsedMs - it.atMs > 600 }
        // Spawn
        if (elapsedMs >= nextSpawnMs) {
            spawn()
            nextSpawnMs = elapsedMs + spawnIntervalMs()
        }
    }

    private fun spawn() {
        val r = unit * ramp(0.095f, 0.07f)
        val top = height * 0.16f + r
        val bottom = height - r * 1.2f
        repeat(10) {
            val x = rng.range(r * 1.2f, width - r * 1.2f)
            val y = rng.range(top, bottom)
            if (targets.none { Geometry.circlesOverlap(x, y, r, it.x, it.y, it.radius * 1.1f) }) {
                targets += Target(nextId++, x, y, r, elapsedMs, lifetimeMs(), rng.chance(dangerChance()))
                return
            }
        }
    }

    override fun handleTap(x: Float, y: Float) {
        val hit = targets.lastOrNull { Geometry.pointInCircle(x, y, it.x, it.y, it.radius * TOUCH_SLOP) }
        if (hit == null) {
            combo = 0
            emit(GameEvent.Tap)
            return
        }
        targets.remove(hit)
        if (hit.danger) {
            skullsHit++
            combo = 0
            pops += Pop(hit.x, hit.y, hit.radius, elapsedMs, false, -SKULL_PENALTY)
            if (endless) {
                loseLife()
            } else {
                addScore(-SKULL_PENALTY)
                emit(GameEvent.Fail)
            }
            return
        }
        val points = pointsFor(combo)
        combo++
        bestCombo = maxOf(bestCombo, combo)
        hits++
        addScore(points)
        pops += Pop(hit.x, hit.y, hit.radius, elapsedMs, true, points)
        emit(if (combo > 0 && combo % 10 == 0) GameEvent.Perfect else GameEvent.Hit)
    }

    override fun onContinue() {
        targets.removeAll { it.danger }
        nextSpawnMs = elapsedMs + 600
    }

    override fun hudLabel() = if (combo >= 3) "Combo x$combo" else null

    override fun stats() = mapOf("hits" to hits.toLong(), "misses" to misses.toLong(), "skulls" to skullsHit.toLong(), "bestCombo" to bestCombo.toLong())
    override fun highlights() = listOf("$hits hits", "Best combo x$bestCombo", "$misses missed")

    companion object {
        const val CLASSIC_MS = 30_000L
        const val EXPIRE_PENALTY = 5
        const val SKULL_PENALTY = 15
        const val TOUCH_SLOP = 1.15f
        /** 10 points, +2 per combo step, capped at +20. */
        fun pointsFor(comboBefore: Int) = 10 + 2 * comboBefore.coerceAtMost(10)
    }
}
