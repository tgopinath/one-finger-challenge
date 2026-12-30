package com.gopinath.onefinger.games.hitsix

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import kotlin.math.abs

/**
 * Sixer Time: the ball comes down the pitch; tap to swing as it reaches the bat. Spot-on timing
 * is a six, close is a four, a little off is a single, and a bad swing (or no swing) loses a
 * wicket. Three wickets end the innings. Deliveries get quicker and slower balls sneak in.
 */
class HitSixLogic : BaseGame() {
    override val id = GameId.HIT_SIX

    enum class Phase { Runup, Delivery, Result }
    enum class Shot(val runs: Int, val label: String) { Six(6, "SIX!"), Four(4, "FOUR!"), Single(1, "1 run"), Out(0, "BOWLED!") }

    var phase = Phase.Runup
        private set
    var balls = 0
        private set
    var sixes = 0
        private set
    var fours = 0
        private set
    var outs = 0
        private set
    var sixStreak = 0
        private set
    /** Length of the current delivery from release to the stumps' line at progress 1. */
    var deliveryMs = 1500L
        private set
    var slowerBall = false
        private set
    var phaseStartMs = 0L
        private set
    var lastShot: Shot? = null
        private set
    /** Timing error of the last swing in ms (negative = early). */
    var lastErrorMs = 0L
        private set
    var swung = false
        private set
    /** Sideways drift of this delivery, -1..1 (visual only). */
    var line = 0f
        private set

    private val timed get() = timeLimitMs != null
    override val maxLives: Int? get() = if (timed) null else 3

    /** 0 at release, [SWEET] at the bat, 1 at the stumps. */
    val progress: Float get() = if (phase == Phase.Delivery) (elapsedMs - phaseStartMs).toFloat() / deliveryMs else 0f

    override fun onStart() {
        balls = 0; sixes = 0; fours = 0; outs = 0; sixStreak = 0
        lastShot = null; swung = false
        phase = Phase.Runup
        phaseStartMs = 0
    }

    private fun bowl() {
        slowerBall = balls >= 5 && rng.chance(SLOWER_CHANCE)
        deliveryMs = deliveryMs(balls, slowerBall)
        line = rng.range(-1f, 1f)
        swung = false
        phase = Phase.Delivery
        phaseStartMs = elapsedMs
    }

    override fun step(dtMs: Long) {
        when (phase) {
            Phase.Runup -> if (elapsedMs - phaseStartMs >= RUNUP_MS) bowl()
            Phase.Delivery -> if (progress >= PASSED) {
                lastErrorMs = elapsedMs - phaseStartMs - (SWEET * deliveryMs).toLong()
                outcome(Shot.Out)
            }
            Phase.Result -> if (elapsedMs - phaseStartMs >= RESULT_MS) {
                phase = Phase.Runup
                phaseStartMs = elapsedMs
            }
        }
    }

    override fun handleTap(x: Float, y: Float) {
        if (phase != Phase.Delivery) return
        swung = true
        val err = elapsedMs - phaseStartMs - (SWEET * deliveryMs).toLong()
        lastErrorMs = err
        emit(GameEvent.Tap)
        outcome(shotFor(err))
    }

    private fun outcome(shot: Shot) {
        balls++
        lastShot = shot
        phase = Phase.Result
        phaseStartMs = elapsedMs
        when (shot) {
            Shot.Out -> {
                outs++
                sixStreak = 0
                if (timed) emit(GameEvent.Miss) else loseLife()
            }
            else -> {
                if (shot == Shot.Six) { sixes++; sixStreak++ } else sixStreak = 0
                if (shot == Shot.Four) fours++
                addScore(shot.runs)
                emit(if (shot == Shot.Six) GameEvent.Perfect else GameEvent.Hit)
                if (balls % 6 == 0) emit(GameEvent.LevelUp)
            }
        }
    }

    override fun onContinue() {
        phase = Phase.Runup
        phaseStartMs = elapsedMs
    }

    override fun hudLabel(): String {
        val over = "Over ${balls / 6}.${balls % 6}"
        return if (sixStreak >= 2) "$over · $sixStreak sixes in a row" else over
    }

    override fun stats() = mapOf("balls" to balls.toLong(), "sixes" to sixes.toLong(), "fours" to fours.toLong(), "outs" to outs.toLong())
    override fun highlights() = listOf("$sixes sixes · $fours fours", "${balls / 6}.${balls % 6} overs faced")

    companion object {
        const val RUNUP_MS = 750L
        const val RESULT_MS = 650L
        /** The ball reaches the bat at 90% of its trip. */
        const val SWEET = 0.9f
        /** Past this point the ball has hit the stumps. */
        const val PASSED = 1.06f
        const val SLOWER_CHANCE = 0.22f
        const val SIX_MS = 35L
        const val FOUR_MS = 80L
        const val SINGLE_MS = 140L

        /** 1.5 s deliveries at first, getting quicker towards 0.7 s; a slower ball takes 35% longer. */
        fun deliveryMs(balls: Int, slower: Boolean): Long {
            val base = Difficulty.asymptotic(balls / 15f, 1500f, 700f, 1f)
            return (if (slower) base * 1.35f else base).toLong()
        }

        fun shotFor(errorMs: Long): Shot = when (abs(errorMs)) {
            in 0..SIX_MS -> Shot.Six
            in 0..FOUR_MS -> Shot.Four
            in 0..SINGLE_MS -> Shot.Single
            else -> Shot.Out
        }
    }
}
