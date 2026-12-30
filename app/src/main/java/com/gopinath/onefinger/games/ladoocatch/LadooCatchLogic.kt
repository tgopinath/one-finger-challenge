package com.gopinath.onefinger.games.ladoocatch

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import kotlin.math.abs

/**
 * Ladoo Catch: sweets fall in five columns. Tap a column and the plate slides there. Catch
 * every ladoo (golden ones are worth 10), dodge the green chillies. A dropped ladoo or a caught
 * chilli costs a life. Sweets fall faster and more often the longer you go.
 */
class LadooCatchLogic : BaseGame() {
    override val id = GameId.LADOO_CATCH

    enum class Kind { Ladoo, Golden, Chilli }

    data class Drop(val id: Int, val column: Int, var y: Float, val kind: Kind)

    /** A short pop where something was caught or dropped (visual only). */
    data class Splash(val x: Float, val y: Float, val atMs: Long, val kind: Kind, val caught: Boolean, val points: Int)

    val drops = ArrayList<Drop>()
    val splashes = ArrayList<Splash>()
    var column = COLUMNS / 2
        private set
    var plateX = 0f
        private set
    var combo = 0
        private set
    var caught = 0
        private set
    var golden = 0
        private set
    var dropped = 0
        private set
    private var bestCombo = 0
    private var nextSpawnMs = 0L
    private var nextId = 0

    private val timed get() = timeLimitMs != null
    override val maxLives: Int? get() = if (timed) null else 3

    val columnWidth get() = width / COLUMNS
    fun columnCenter(c: Int) = columnWidth * (c + 0.5f)
    val plateY get() = height * 0.84f
    val plateWidth get() = columnWidth * 0.92f
    val plateHeight get() = minOf(columnWidth * 0.22f, height * 0.03f)
    val radius get() = minOf(columnWidth * 0.3f, height * 0.032f)

    fun fallSpeed(): Float = height * fallFactor(elapsedMs)

    override fun onStart() {
        drops.clear(); splashes.clear()
        column = COLUMNS / 2
        plateX = columnCenter(column)
        combo = 0; caught = 0; golden = 0; dropped = 0; bestCombo = 0; nextId = 0
        nextSpawnMs = 500
    }

    override fun step(dtMs: Long) {
        val s = dtMs / 1000f
        val tx = columnCenter(column)
        val maxMove = width * PLATE_SPEED * s
        plateX = if (abs(tx - plateX) <= maxMove) tx else plateX + maxMove * (if (tx > plateX) 1 else -1)
        splashes.removeAll { elapsedMs - it.atMs > 600 }

        val v = fallSpeed() * s
        val plateTop = plateY - plateHeight / 2
        val it = drops.iterator()
        while (it.hasNext()) {
            val d = it.next()
            val before = d.y
            d.y += v
            val x = columnCenter(d.column)
            // Crossing the plate's top edge this frame: caught if the plate is underneath.
            if (before + radius < plateTop && d.y + radius >= plateTop && abs(x - plateX) <= plateWidth / 2 + radius * 0.3f) {
                it.remove()
                if (catch(d, x)) return
                continue
            }
            if (d.y - radius > height) {
                it.remove()
                if (d.kind != Kind.Chilli) {
                    dropped++
                    combo = 0
                    splashes += Splash(x, height - radius, elapsedMs, d.kind, false, 0)
                    if (timed) emit(GameEvent.Miss) else if (loseLife()) return
                }
            }
        }
        if (elapsedMs >= nextSpawnMs) {
            spawn()
            nextSpawnMs = elapsedMs + spawnIntervalMs(elapsedMs)
        }
    }

    /** Returns true if the run ended. */
    private fun catch(d: Drop, x: Float): Boolean {
        if (d.kind == Kind.Chilli) {
            combo = 0
            splashes += Splash(x, plateY, elapsedMs, d.kind, true, if (timed) -CHILLI_PENALTY else 0)
            if (timed) { addScore(-CHILLI_PENALTY); emit(GameEvent.Miss); return false }
            return loseLife()
        }
        val pts = pointsFor(d.kind, combo)
        combo++
        bestCombo = maxOf(bestCombo, combo)
        caught++
        if (d.kind == Kind.Golden) golden++
        addScore(pts)
        splashes += Splash(x, plateY, elapsedMs, d.kind, true, pts)
        emit(if (d.kind == Kind.Golden) GameEvent.Coin else GameEvent.Hit)
        if (combo % 10 == 0) emit(GameEvent.Perfect)
        return false
    }

    private fun spawn() {
        val kind = when {
            rng.chance(chilliChance(elapsedMs)) -> Kind.Chilli
            rng.chance(GOLDEN_CHANCE) -> Kind.Golden
            else -> Kind.Ladoo
        }
        drops += Drop(nextId++, rng.int(0, COLUMNS), -radius, kind)
    }

    override fun handleTap(x: Float, y: Float) {
        column = columnFor(x, width)
        emit(GameEvent.Tap)
    }

    override fun onContinue() {
        drops.clear()
        nextSpawnMs = elapsedMs + 700
    }

    override fun hudLabel() = if (combo >= 5) "Combo x$combo" else null

    override fun stats() = mapOf("caught" to caught.toLong(), "golden" to golden.toLong(), "dropped" to dropped.toLong(), "bestCombo" to bestCombo.toLong())
    override fun highlights() = listOf("$caught ladoos caught", "$golden golden ones", "Best combo x$bestCombo")

    companion object {
        const val COLUMNS = 5
        /** Plate speed in screen widths per second. */
        const val PLATE_SPEED = 3.5f
        const val GOLDEN_CHANCE = 0.06f
        const val GOLDEN_POINTS = 10
        const val CHILLI_PENALTY = 10

        /** Fall speed in screen heights per second: 0.32 rising towards 0.85. */
        fun fallFactor(elapsedMs: Long): Float = Difficulty.asymptotic(elapsedMs / 40_000f, 0.32f, 0.85f, 1.1f)

        /** A new sweet every 950 ms at first, down towards 380 ms. */
        fun spawnIntervalMs(elapsedMs: Long): Long = Difficulty.asymptotic(elapsedMs / 40_000f, 950f, 380f, 1.1f).toLong()

        /** Share of chillies: 12% rising towards 30%. */
        fun chilliChance(elapsedMs: Long): Float = Difficulty.asymptotic(elapsedMs / 40_000f, 0.12f, 0.3f, 1f)

        fun columnFor(x: Float, width: Float): Int = (x / (width / COLUMNS)).toInt().coerceIn(0, COLUMNS - 1)

        /** Ladoo = 2, +1 for every 5 in the combo (max +3). Golden = 10. Chilli = 0. */
        fun pointsFor(kind: Kind, comboBefore: Int): Int = when (kind) {
            Kind.Ladoo -> 2 + (comboBefore / 5).coerceIn(0, 3)
            Kind.Golden -> GOLDEN_POINTS
            Kind.Chilli -> 0
        }
    }
}
