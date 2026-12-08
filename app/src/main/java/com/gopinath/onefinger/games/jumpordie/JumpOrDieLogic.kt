package com.gopinath.onefinger.games.jumpordie

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Box
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId

/**
 * Jump or Die: the runner sprints on its own. One tap = one fixed jump (a tap just before
 * landing is buffered). Jump spikes and crates, clear pits, and stay grounded under low bars.
 * Obstacles are always spaced so every pattern is clearable at the current speed.
 *
 * World x grows to the right; [distance] is how far the runner has travelled.
 */
class JumpOrDieLogic : BaseGame() {
    override val id = GameId.JUMP_OR_DIE

    enum class Kind { Spike, DoubleSpike, Crate, Pit, LowBar }

    /** Obstacle in world x; [box] is in screen y. */
    data class Obstacle(val kind: Kind, val box: Box)

    val obstacles = ArrayList<Obstacle>()
    var distance = 0f
        private set
    /** Runner height above the ground (0 = grounded). */
    var runnerLift = 0f
        private set
    var jumps = 0
        private set
    var crashed: Obstacle? = null
        private set
    var fellInPit = false
        private set
    private var vy = 0f
    private var bufferedUntil = -1L
    private var nextObstacleX = 0f
    private var milestone = 0

    val groundY get() = height * 0.74f
    val runnerX get() = width * 0.22f
    val runnerSize get() = unit * 0.07f
    private val jumpVelocity get() = unit * 1.55f
    private val gravity get() = unit * 5.2f
    val metres: Int get() = (distance / (unit * 0.1f)).toInt()

    fun speed(): Float = unit * Difficulty.asymptotic(metres / 400f, 0.6f, 1.45f, 1.25f)
    /** Horizontal distance covered during one full jump at the current speed. */
    fun jumpLength(): Float = speed() * (2 * jumpVelocity / gravity)
    val grounded get() = runnerLift <= 0f && vy <= 0f

    override fun onStart() {
        obstacles.clear()
        distance = 0f; runnerLift = 0f; vy = 0f; jumps = 0; crashed = null; fellInPit = false
        nextObstacleX = width * 1.1f
        bufferedUntil = -1
        milestone = 0
        spawnAhead()
    }

    private fun spawnAhead() {
        while (nextObstacleX < distance + width * 2f) {
            val jl = jumpLength()
            val kinds = buildList {
                add(Kind.Spike); add(Kind.Spike); add(Kind.Crate)
                if (metres > 40) add(Kind.Pit)
                if (metres > 80) add(Kind.DoubleSpike)
                if (metres > 120) add(Kind.LowBar)
            }
            val kind = rng.pick(kinds)
            val s = runnerSize
            val x = nextObstacleX
            val box = when (kind) {
                Kind.Spike -> Box(x, groundY - s * 0.8f, x + s * 0.8f, groundY)
                Kind.DoubleSpike -> Box(x, groundY - s * 0.8f, x + (jl * 0.45f).coerceAtMost(s * 1.6f), groundY)
                Kind.Crate -> Box(x, groundY - s * 1.05f, x + s, groundY)
                Kind.Pit -> Box(x, groundY, x + (jl * 0.42f).coerceAtLeast(s * 1.2f), height)
                Kind.LowBar -> Box(x, groundY - s * 2.6f, x + s * 1.6f, groundY - s * 1.25f)
            }
            obstacles += Obstacle(kind, box)
            // Minimum gap = a full jump plus landing room, so patterns stay fair.
            val gap = jl * rng.range(1.15f, 2.1f) + box.width
            nextObstacleX = x + gap
        }
    }

    override fun step(dtMs: Long) {
        val s = dtMs / 1000f
        distance += speed() * s
        // Vertical physics
        if (!grounded || vy > 0) {
            vy -= gravity * s
            runnerLift += vy * s
            if (runnerLift <= 0f) {
                runnerLift = 0f
                vy = 0f
                if (elapsedMs <= bufferedUntil) jump()
            }
        }
        score = metres
        if (checkCrash()) {
            emit(GameEvent.Fail)
            finish()
            return
        }
        obstacles.removeAll { it.box.right < distance - width * 0.3f }
        spawnAhead()
        if (metres / 100 > milestone) {
            milestone = metres / 100
            emit(GameEvent.LevelUp)
        }
    }

    /** Runner hitbox in world coordinates, slightly forgiving. */
    fun runnerBox(): Box {
        val sz = runnerSize * 0.8f
        val left = distance + runnerX - sz / 2
        val bottom = groundY - runnerLift
        return Box(left, bottom - sz, left + sz, bottom)
    }

    internal fun checkCrash(): Boolean {
        val rb = runnerBox()
        for (o in obstacles) {
            when (o.kind) {
                Kind.Pit -> {
                    // Falling in: grounded with the runner's centre over the pit.
                    val cx = (rb.left + rb.right) / 2
                    if (runnerLift <= 0f && cx > o.box.left + runnerSize * 0.15f && cx < o.box.right - runnerSize * 0.15f) {
                        crashed = o; fellInPit = true; return true
                    }
                }
                else -> if (rb.intersects(o.box)) { crashed = o; return true }
            }
        }
        return false
    }

    override fun handleTap(x: Float, y: Float) {
        if (grounded) jump() else bufferedUntil = elapsedMs + BUFFER_MS
    }

    private fun jump() {
        vy = jumpVelocity
        runnerLift = 0.01f
        jumps++
        bufferedUntil = -1
        emit(GameEvent.Tap)
    }

    override fun onContinue() {
        crashed = null; fellInPit = false
        runnerLift = 0f; vy = 0f
        obstacles.removeAll { it.box.left < distance + width * 0.9f && it.box.right > distance }
        nextObstacleX = maxOf(nextObstacleX, distance + width * 1.1f)
    }

    /** Test hooks. */
    internal fun addObstacle(o: Obstacle) { obstacles += o }
    internal fun clearObstacles() { obstacles.clear(); nextObstacleX = Float.MAX_VALUE }

    override fun stats() = mapOf("metres" to metres.toLong(), "jumps" to jumps.toLong())
    override fun highlights() = listOf("$metres m", "$jumps jumps")

    companion object {
        const val BUFFER_MS = 130L
    }
}
