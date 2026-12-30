package com.gopinath.onefinger.games.rickshawrush

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Box
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import kotlin.math.abs
import kotlin.math.min

/**
 * Rickshaw Rush: an auto-rickshaw drives up a three-lane road. Tap the left half to swerve one
 * lane left, the right half to swerve right. Dodge cows, potholes and buses; grab tokens. The
 * road speeds up and rows of traffic come closer together. One bump ends the ride.
 *
 * Distances are measured in screen heights, so a ride scores the same on every phone.
 */
class RickshawRushLogic : BaseGame() {
    override val id = GameId.RICKSHAW_RUSH

    enum class Kind { Cow, Pothole, Bus, Token }

    data class Thing(val id: Int, val lane: Int, var y: Float, val kind: Kind, var taken: Boolean = false)

    val things = ArrayList<Thing>()
    var lane = 1
        private set
    /** Rendered x of the rickshaw; slides towards the lane centre. */
    var playerX = 0f
        private set
    var distance = 0f
        private set
    var tokens = 0
        private set
    var crashedInto: Kind? = null
        private set
    var lastTokenAtMs = -10_000L
        private set
    private var sinceRow = 0f
    /** Obstacles of the last row by lane (used to keep every new row escapable). */
    var lastRow: Map<Int, Kind> = emptyMap()
        private set
    var rowsSpawned = 0
        private set
    private var nextId = 0
    private var swerves = 0

    val roadWidth get() = min(width * 0.94f, height * 0.56f)
    val laneWidth get() = roadWidth / LANES
    val roadLeft get() = (width - roadWidth) / 2f
    fun laneCenter(i: Int) = roadLeft + laneWidth * (i + 0.5f)
    val playerY get() = height * 0.78f
    val playerW get() = laneWidth * 0.52f
    val playerH get() = laneWidth * 0.72f

    fun sizeOf(kind: Kind): Pair<Float, Float> = when (kind) {
        Kind.Cow -> laneWidth * 0.62f to laneWidth * 0.5f
        Kind.Pothole -> laneWidth * 0.56f to laneWidth * 0.3f
        Kind.Bus -> laneWidth * 0.74f to laneWidth * 1.2f
        Kind.Token -> laneWidth * 0.3f to laneWidth * 0.3f
    }

    fun box(t: Thing): Box {
        val (w, h) = sizeOf(t.kind)
        val cx = laneCenter(t.lane)
        return Box(cx - w / 2, t.y - h / 2, cx + w / 2, t.y + h / 2)
    }

    /** Slightly smaller than the drawing so near-misses feel fair. */
    fun playerBox(): Box = Box(playerX - playerW * 0.42f, playerY - playerH * 0.42f, playerX + playerW * 0.42f, playerY + playerH * 0.42f)

    fun speed(): Float = height * speedFactor(elapsedMs)
    fun rowGap(): Float = height * rowGapFactor(elapsedMs)
    val metres: Int get() = metres(distance, height)

    override fun onStart() {
        things.clear()
        lane = 1; playerX = laneCenter(1)
        distance = 0f; tokens = 0; crashedInto = null; swerves = 0
        sinceRow = 0f; lastRow = emptyMap(); rowsSpawned = 0; nextId = 0
        lastTokenAtMs = -10_000
        // A clear first stretch so the player can get a feel for the controls.
        sinceRow = -height * 0.35f
    }

    override fun step(dtMs: Long) {
        val s = dtMs / 1000f
        val v = speed() * s
        distance += v
        sinceRow += v
        for (t in things) t.y += v
        things.removeAll { it.y - sizeOf(it.kind).second > height }
        // Slide towards the lane: a full lane in about 0.11 s.
        val tx = laneCenter(lane)
        val maxMove = laneWidth / 0.11f * s
        playerX = if (abs(tx - playerX) <= maxMove) tx else playerX + maxMove * (if (tx > playerX) 1 else -1)

        if (sinceRow >= rowGap()) {
            sinceRow = 0f
            spawnRow()
        }
        val pb = playerBox()
        for (t in things) {
            if (t.taken || !box(t).intersects(pb)) continue
            if (t.kind == Kind.Token) {
                t.taken = true
                tokens++
                lastTokenAtMs = elapsedMs
                emit(GameEvent.Coin)
            } else {
                crashedInto = t.kind
                refreshScore()
                emit(GameEvent.Fail)
                finish()
                return
            }
        }
        val before = score
        refreshScore()
        if (score / 100 > before / 100) emit(GameEvent.LevelUp)
    }

    private fun refreshScore() {
        score = scoreFor(distance, height, tokens)
    }

    private fun spawnRow() {
        val y = -laneWidth * 1.2f
        val blockTwo = rng.chance(Difficulty.asymptotic(elapsedMs / 40_000f, 0.15f, 0.55f, 1.2f))
        var row: Map<Int, Kind> = emptyMap()
        for (attempt in 0 until 12) {
            val lanes = (0 until LANES).toMutableList()
            val count = if (blockTwo && attempt < 8) 2 else 1
            val pickLanes = List(count) { lanes.removeAt(rng.int(0, lanes.size)) }
            val candidate = pickLanes.associateWith { randomKind() }
            if (isFair(lastRow, candidate)) { row = candidate; break }
        }
        // An empty row is always fair.
        for ((l, kind) in row) things += Thing(nextId++, l, y, kind)
        val free = (0 until LANES).filter { it !in row }
        if (free.isNotEmpty() && rng.chance(0.45f)) things += Thing(nextId++, rng.pick(free), y, Kind.Token)
        lastRow = row
        rowsSpawned++
    }

    private fun randomKind(): Kind = when (rng.int(0, 10)) {
        in 0..3 -> Kind.Cow
        in 4..6 -> Kind.Pothole
        else -> Kind.Bus
    }

    override fun handleTap(x: Float, y: Float) {
        val next = laneAfterTap(lane, x, width)
        if (next != lane) swerves++
        lane = next
        emit(GameEvent.Tap)
    }

    override fun onContinue() {
        crashedInto = null
        // Clear the road around the rickshaw.
        things.removeAll { it.kind != Kind.Token && it.y > -laneWidth * 2 }
        sinceRow = -height * 0.2f
        lastRow = emptyMap()
    }

    override fun hudLabel() = "${metres} m · $tokens tokens"

    override fun stats() = mapOf("metres" to metres.toLong(), "tokens" to tokens.toLong(), "swerves" to swerves.toLong())
    override fun highlights() = listOfNotNull(
        "$metres m driven", "$tokens tokens grabbed",
        crashedInto?.let { "Bumped into a ${it.name.lowercase()}" },
    )

    companion object {
        const val LANES = 3
        /** One "metre" = a tenth of the screen height. */
        const val METRES_PER_SCREEN = 10f
        const val TOKEN_POINTS = 5

        /** Road speed in screen heights per second: 0.45 rising towards 1.1. */
        fun speedFactor(elapsedMs: Long): Float = Difficulty.asymptotic(elapsedMs / 45_000f, 0.45f, 1.1f, 1.1f)

        /** Gap between traffic rows in screen heights: 0.5 shrinking towards 0.38. */
        fun rowGapFactor(elapsedMs: Long): Float = Difficulty.asymptotic(elapsedMs / 45_000f, 0.5f, 0.38f, 1f)

        fun laneAfterTap(current: Int, x: Float, width: Float): Int =
            (if (x < width / 2f) current - 1 else current + 1).coerceIn(0, LANES - 1)

        /**
         * A new row is fair when, from every lane that was open in the previous row, the rickshaw
         * can stay put or swerve a single lane into an open lane of the new row, and that swerve
         * never cuts across a bus from the previous row (buses are too long to squeeze past).
         */
        fun isFair(previous: Map<Int, Kind>, next: Map<Int, Kind>): Boolean {
            if (next.size >= LANES) return false
            return (0 until LANES).filter { it !in previous }.all { p ->
                (p - 1..p + 1).any { q -> q in 0 until LANES && q !in next && (q == p || previous[q] != Kind.Bus) }
            }
        }

        fun metres(distance: Float, height: Float): Int = (distance / height * METRES_PER_SCREEN).toInt()

        fun scoreFor(distance: Float, height: Float, tokens: Int): Int = metres(distance, height) + TOKEN_POINTS * tokens
    }
}
