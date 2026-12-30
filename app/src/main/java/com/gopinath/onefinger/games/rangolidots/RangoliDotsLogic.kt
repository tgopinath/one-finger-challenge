package com.gopinath.onefinger.games.rangolidots

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.Geometry
import com.gopinath.onefinger.core.engine.Vec
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Rangoli Dots: dots on a diamond grid light up one by one. Tap them back in the same order and
 * each tap draws the next stroke of the rangoli. A finished pattern scores a bonus and the next
 * one is a dot longer, shown a little faster, on a bigger grid as it grows. A wrong dot (or
 * waiting too long) costs a life and deals a fresh pattern of the same length.
 */
class RangoliDotsLogic : BaseGame() {
    override val id = GameId.RANGOLI_DOTS

    enum class Phase { Show, Input, Result }

    var phase = Phase.Show
        private set
    var gridSize = 3
        private set
    val dots = ArrayList<Vec>()
    val pattern = ArrayList<Int>()
    /** How many dots of the pattern the player has tapped correctly. */
    var entered = 0
        private set
    var cleared = 0
        private set
    var phaseStartMs = 0L
        private set
    var lastSuccess = false
        private set
    var wrongDot = -1
        private set
    private var lastActionMs = 0L
    private var correct = 0
    private var longest = 0

    private val timed get() = timeLimitMs != null
    override val maxLives: Int? get() = if (timed) null else 3

    val length get() = lengthFor(cleared)
    fun showMs(): Long = showMs(cleared)
    val spacing get() = gridSpacing(width, height, gridSize)
    val hitRadius get() = spacing * 0.42f

    /** Index of the dot lit during the show phase, or -1 in the gap between dots. */
    val litIndex: Int
        get() {
            if (phase != Phase.Show) return -1
            val t = elapsedMs - phaseStartMs - LEAD_MS
            if (t < 0) return -1
            val slot = showMs() + GAP_MS
            val i = (t / slot).toInt()
            return if (i < pattern.size && t % slot < showMs()) i else -1
        }

    val inputDeadlineMs: Long get() = lastActionMs + INPUT_TIMEOUT_MS

    override fun onStart() {
        cleared = 0; correct = 0; longest = 0
        newPattern()
    }

    private fun newPattern() {
        gridSize = gridFor(length)
        layoutDots()
        pattern.clear()
        pattern.addAll(makePattern(gridSize * gridSize, length))
        entered = 0
        wrongDot = -1
        phase = Phase.Show
        phaseStartMs = elapsedMs
    }

    private fun layoutDots() {
        dots.clear()
        val s = spacing
        val cx = width / 2f
        val cy = height * 0.56f
        val k = s / sqrt(2f)
        val mid = (gridSize - 1) / 2f
        for (i in 0 until gridSize) for (j in 0 until gridSize) {
            val u = i - mid
            val v = j - mid
            dots += Vec(cx + (u - v) * k, cy + (u + v) * k)
        }
    }

    /** A walk that prefers dots it has not used yet and never repeats the previous dot. */
    private fun makePattern(dotCount: Int, len: Int): List<Int> {
        val out = ArrayList<Int>(len)
        while (out.size < len) {
            val unused = (0 until dotCount).filter { it !in out }
            val pool = (if (unused.isNotEmpty()) unused else (0 until dotCount).toList()).filter { it != out.lastOrNull() }
            out += rng.pick(pool)
        }
        return out
    }

    override fun step(dtMs: Long) {
        when (phase) {
            Phase.Show -> if (elapsedMs - phaseStartMs >= LEAD_MS + pattern.size * (showMs() + GAP_MS)) {
                phase = Phase.Input
                phaseStartMs = elapsedMs
                lastActionMs = elapsedMs
            }
            Phase.Input -> if (elapsedMs >= inputDeadlineMs) mistake(-1)
            Phase.Result -> if (elapsedMs - phaseStartMs >= (if (lastSuccess) SUCCESS_MS else FAIL_MS)) newPattern()
        }
    }

    override fun handleTap(x: Float, y: Float) {
        if (phase != Phase.Input) return
        val hit = dots.indices.minByOrNull { Geometry.dist2(x, y, dots[it].x, dots[it].y) }
            ?.takeIf { Geometry.pointInCircle(x, y, dots[it].x, dots[it].y, hitRadius) } ?: return
        lastActionMs = elapsedMs
        if (hit != pattern[entered]) { mistake(hit); return }
        entered++
        correct++
        addScore(DOT_POINTS)
        if (entered < pattern.size) { emit(GameEvent.Hit); return }
        addScore(bonusFor(pattern.size))
        longest = maxOf(longest, pattern.size)
        cleared++
        lastSuccess = true
        phase = Phase.Result
        phaseStartMs = elapsedMs
        emit(GameEvent.Perfect)
        if (gridFor(length) != gridSize) emit(GameEvent.LevelUp)
    }

    private fun mistake(dot: Int) {
        wrongDot = dot
        lastSuccess = false
        phase = Phase.Result
        phaseStartMs = elapsedMs
        if (timed) emit(GameEvent.Miss) else loseLife()
    }

    override fun onContinue() = newPattern()

    override fun hudLabel() = "Pattern ${cleared + 1} · ${length} dots"

    override fun stats() = mapOf("patterns" to cleared.toLong(), "longest" to longest.toLong(), "dots" to correct.toLong())
    override fun highlights() = listOf("$cleared rangolis finished", "Longest pattern: $longest dots")

    companion object {
        const val DOT_POINTS = 2
        const val LEAD_MS = 500L
        const val GAP_MS = 140L
        const val SUCCESS_MS = 800L
        const val FAIL_MS = 1_000L
        const val INPUT_TIMEOUT_MS = 3_500L
        const val MAX_LENGTH = 14

        /** Patterns start at 3 dots and grow by one per finished pattern. */
        fun lengthFor(cleared: Int): Int = (3 + cleared).coerceAtMost(MAX_LENGTH)

        /** 3×3 grid up to 4 dots, 4×4 up to 7, then 5×5. */
        fun gridFor(length: Int): Int = when {
            length <= 4 -> 3
            length <= 7 -> 4
            else -> 5
        }

        /** Each dot lights for 620 ms at first, quickening towards 300 ms. */
        fun showMs(cleared: Int): Long = Difficulty.asymptotic(cleared / 8f, 620f, 300f, 1f).toLong()

        /** Finishing a pattern pays 5 per dot on top of the 2 per correct tap. */
        fun bonusFor(length: Int): Int = 5 * length

        /** Distance between neighbouring dots; the diamond fits the width and the middle of the screen. */
        fun gridSpacing(width: Float, height: Float, gridSize: Int): Float {
            val span = min(width * 0.82f, height * 0.5f)
            return span / ((gridSize - 1) * sqrt(2f))
        }
    }
}
