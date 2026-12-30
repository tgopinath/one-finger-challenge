package com.gopinath.onefinger.games.chaipour

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Chai Pour: tap once to start pouring tea into the glass, tap again to stop on the line.
 * Close is good, on the line is perfect, too far off (or overflowing) spills a life. Every
 * glass pours faster and the "good" band gets thinner. Clocked modes have no lives: a bad
 * pour just scores nothing.
 */
class ChaiPourLogic : BaseGame() {
    override val id = GameId.CHAI_POUR

    enum class Phase { Ready, Pouring, Result }
    enum class Verdict(val label: String) { Perfect("PERFECT!"), Good("Nice pour"), Under("Too little"), Over("Too much"), Spill("Spilled!") }

    var phase = Phase.Ready
        private set
    /** Glasses attempted so far (drives the difficulty). */
    var attempt = 0
        private set
    var served = 0
        private set
    var perfects = 0
        private set
    var streak = 0
        private set
    var fill = 0f
        private set
    var target = 0.7f
        private set
    /** Glass width as a share of the default (glasses vary a little). */
    var glassScale = 1f
        private set
    var lastVerdict: Verdict? = null
        private set
    var lastPoints = 0
        private set
    var resultAtMs = 0L
        private set
    private var bestStreak = 0

    private val timed get() = timeLimitMs != null
    override val maxLives: Int? get() = if (timed) null else 3

    fun pourRate(): Float = pourRate(attempt)
    fun tolerance(): Float = tolerance(attempt)

    override fun onStart() {
        attempt = 0; served = 0; perfects = 0; streak = 0; bestStreak = 0
        lastVerdict = null; lastPoints = 0
        newGlass()
    }

    private fun newGlass() {
        phase = Phase.Ready
        fill = 0f
        target = rng.range(0.45f, 0.88f)
        glassScale = rng.range(0.85f, 1.1f)
    }

    override fun step(dtMs: Long) {
        when (phase) {
            Phase.Ready -> Unit
            Phase.Pouring -> {
                fill += pourRate() * dtMs / 1000f
                if (fill >= 1f) {
                    fill = 1f
                    resolve()
                }
            }
            Phase.Result -> if (elapsedMs - resultAtMs >= RESULT_MS) {
                attempt++
                newGlass()
            }
        }
    }

    override fun handleTap(x: Float, y: Float) {
        when (phase) {
            Phase.Ready -> { phase = Phase.Pouring; emit(GameEvent.Tap) }
            Phase.Pouring -> resolve()
            Phase.Result -> Unit
        }
    }

    private fun resolve() {
        val tol = tolerance()
        val verdict = judge(fill, target, tol)
        val pts = pointsFor(verdict, fill - target, tol, streak)
        lastVerdict = verdict
        lastPoints = pts
        phase = Phase.Result
        resultAtMs = elapsedMs
        when (verdict) {
            Verdict.Perfect, Verdict.Good -> {
                served++
                if (verdict == Verdict.Perfect) { streak++; perfects++; bestStreak = maxOf(bestStreak, streak) } else streak = 0
                addScore(pts)
                emit(if (verdict == Verdict.Perfect) GameEvent.Perfect else GameEvent.Hit)
                if (served % 10 == 0) emit(GameEvent.LevelUp)
            }
            else -> {
                streak = 0
                if (timed) emit(GameEvent.Miss) else loseLife()
            }
        }
    }

    override fun onContinue() {
        attempt++
        newGlass()
    }

    override fun hudLabel() = if (streak >= 2) "Perfect streak x$streak" else "Glass ${attempt + 1}"

    override fun stats() = mapOf("served" to served.toLong(), "perfects" to perfects.toLong(), "bestStreak" to bestStreak.toLong())
    override fun highlights() = listOf("$served glasses served", "$perfects perfect pours", "Best streak x$bestStreak")

    companion object {
        const val RESULT_MS = 650L
        /** Within this share of the glass of the line = perfect. */
        const val PERFECT = 0.015f

        /** Fill speed in glass-heights per second: 0.32 at the start, approaching 0.9. */
        fun pourRate(attempt: Int): Float = Difficulty.asymptotic(attempt / 10f, 0.32f, 0.9f, 0.9f)

        /** Half-width of the "good" band: 9% of the glass, narrowing towards 3.5%. */
        fun tolerance(attempt: Int): Float = Difficulty.asymptotic(attempt / 12f, 0.09f, 0.035f, 0.9f)

        fun judge(fill: Float, target: Float, tolerance: Float): Verdict {
            if (fill >= 1f) return Verdict.Spill
            val d = fill - target
            return when {
                abs(d) <= PERFECT -> Verdict.Perfect
                abs(d) <= tolerance -> Verdict.Good
                d < 0 -> Verdict.Under
                else -> Verdict.Over
            }
        }

        /** Perfect = 10 + 2 per perfect already in a row (max +10). Good = 3–9 by closeness. Else 0. */
        fun pointsFor(verdict: Verdict, diff: Float, tolerance: Float, streakBefore: Int): Int = when (verdict) {
            Verdict.Perfect -> 10 + 2 * streakBefore.coerceIn(0, 5)
            Verdict.Good -> (3 + 6 * (1f - abs(diff) / tolerance)).roundToInt().coerceIn(3, 9)
            else -> 0
        }
    }
}
