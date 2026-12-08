package com.gopinath.onefinger.games.perfectdrop

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.Geometry
import kotlin.math.abs

/**
 * Perfect Drop: a block rides a crane rail at the top. Tap to release it; it falls with
 * gravity onto the stack. Overhang is sliced off, so blocks get smaller. Perfect drops build a
 * combo multiplier. The run ends when a block misses the stack or becomes too thin to play.
 */
class PerfectDropLogic : BaseGame() {
    override val id = GameId.PERFECT_DROP

    data class Block(val left: Float, val right: Float, val level: Int) {
        val width get() = right - left
        val center get() = (left + right) / 2f
    }

    /** A sliced-off piece tumbling away (visual only). */
    data class Debris(val left: Float, val right: Float, val level: Int, val atMs: Long, val dir: Int)

    enum class Phase { Swinging, Falling, Landed }

    val stack = ArrayList<Block>()
    val debris = ArrayList<Debris>()
    var phase = Phase.Swinging
        private set
    var moverLeft = 0f
        private set
    var moverWidth = 0f
        private set
    /** Height above the stack top while falling, in px (0 = touching). */
    var fallHeight = 0f
        private set
    var perfectStreak = 0
        private set
    var perfects = 0
        private set
    var lastPerfectAtMs = -10_000L
        private set
    private var dir = 1
    private var fallVelocity = 0f
    private var landedAt = 0L

    val levelHeight get() = unit * 0.075f
    val railHeight get() = levelHeight * 4.2f
    val perfectTolerance get() = unit * 0.012f
    val minWidth get() = unit * 0.025f
    val placed get() = stack.size - 1

    fun moverSpeed(): Float = unit * Difficulty.asymptotic(placed / 25f, 0.45f, 1.25f, 1.3f)

    /** Blocks lose a little width every level even when dropped perfectly. */
    fun shrinkFactor(): Float = 0.988f

    override fun onStart() {
        stack.clear(); debris.clear()
        val baseW = width * 0.55f
        stack += Block((width - baseW) / 2f, (width + baseW) / 2f, 0)
        perfectStreak = 0; perfects = 0; lastPerfectAtMs = -10_000
        nextMover()
    }

    private fun nextMover() {
        val top = stack.last()
        moverWidth = top.width * shrinkFactor()
        dir = if (rng.chance(0.5f)) 1 else -1
        moverLeft = if (dir > 0) 0f else width - moverWidth
        phase = Phase.Swinging
        fallHeight = railHeight
        fallVelocity = 0f
    }

    override fun step(dtMs: Long) {
        val s = dtMs / 1000f
        debris.removeAll { elapsedMs - it.atMs > 900 }
        when (phase) {
            Phase.Swinging -> {
                moverLeft += dir * moverSpeed() * s
                if (moverLeft < 0f) { moverLeft = -moverLeft; dir = 1 }
                if (moverLeft + moverWidth > width) { moverLeft = 2 * (width - moverWidth) - moverLeft; dir = -1 }
            }
            Phase.Falling -> {
                fallVelocity += GRAVITY * unit * s
                fallHeight -= fallVelocity * s
                if (fallHeight <= 0f) {
                    fallHeight = 0f
                    land()
                }
            }
            Phase.Landed -> if (elapsedMs - landedAt >= 120) nextMover()
        }
    }

    override fun handleTap(x: Float, y: Float) {
        if (phase != Phase.Swinging) return
        phase = Phase.Falling
        fallVelocity = unit * 0.4f
        emit(GameEvent.Tap)
    }

    /** Resolves a landing: returns points scored, or -1 when the block missed. */
    internal fun resolveLanding(moverL: Float, moverW: Float): Int {
        val top = stack.last()
        val offset = moverL - top.left
        val level = top.level + 1
        if (abs(offset) <= perfectTolerance && moverW <= top.width + 0.5f) {
            // Snap to the block below: a perfect drop keeps the full width.
            val w = moverW.coerceAtMost(top.width)
            val left = top.center - w / 2f
            stack += Block(left, left + w, level)
            perfectStreak++
            perfects++
            lastPerfectAtMs = elapsedMs
            return pointsFor(perfect = true, streak = perfectStreak)
        }
        val ov = Geometry.overlap(moverL, moverL + moverW, top.left, top.right) ?: return -1
        val (l, r) = ov
        if (r - l < minWidth) return -1
        stack += Block(l, r, level)
        if (moverL < l) debris += Debris(moverL, l, level, elapsedMs, -1)
        if (moverL + moverW > r) debris += Debris(r, moverL + moverW, level, elapsedMs, 1)
        perfectStreak = 0
        return pointsFor(perfect = false, streak = 0)
    }

    private fun land() {
        val pts = resolveLanding(moverLeft, moverWidth)
        if (pts < 0) {
            debris += Debris(moverLeft, moverLeft + moverWidth, stack.last().level + 1, elapsedMs, if (moverLeft < stack.last().left) -1 else 1)
            emit(GameEvent.Fail)
            finish()
            return
        }
        addScore(pts)
        emit(if (perfectStreak > 0) GameEvent.Perfect else GameEvent.Hit)
        if (placed % 10 == 0) emit(GameEvent.LevelUp)
        phase = Phase.Landed
        landedAt = elapsedMs
    }

    override fun onContinue() {
        // Give a fresh, generous block on top of the current stack.
        nextMover()
        moverWidth = (stack.last().width).coerceAtLeast(unit * 0.25f)
    }

    override fun hudLabel() = if (perfectStreak >= 2) "Perfect x${multiplier(perfectStreak)}" else null

    override fun stats() = mapOf("placed" to placed.toLong(), "perfects" to perfects.toLong())
    override fun highlights() = listOf("$placed blocks", "$perfects perfect drops")

    companion object {
        const val GRAVITY = 6.5f // in screen-units per s²

        fun multiplier(streak: Int) = streak.coerceIn(1, 5)

        /** 1 per placement; a perfect drop adds 2 × the combo multiplier (max ×5). */
        fun pointsFor(perfect: Boolean, streak: Int): Int = if (perfect) 1 + 2 * multiplier(streak) else 1
    }
}
