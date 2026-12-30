package com.gopinath.onefinger.games.phonebalance

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import kotlin.math.abs

/**
 * Don't Drop the Phone: a phone stands on a fingertip and keeps tipping over. Tap the side it is
 * leaning towards to nudge it back. Notifications buzz the phone off balance now and then, and
 * it gets wobblier the longer you last. Tip past 55° and it drops.
 *
 * Score: 10 points per second balanced, +3 for every buzz you ride out.
 */
class PhoneBalanceLogic : BaseGame() {
    override val id = GameId.PHONE_BALANCE

    /** Tilt in degrees; positive leans right. */
    var angle = 0f
        private set
    /** Degrees per second. */
    var spin = 0f
        private set
    var buzzes = 0
        private set
    var buzzesSurvived = 0
        private set
    var lastBuzzAtMs = -10_000L
        private set
    var buzzDir = 1
        private set
    var lastNudgeAtMs = -10_000L
        private set
    var lastNudgeDir = 0
        private set
    private var nextBuzzMs = 0L
    private var buzzPending = false
    private var nudges = 0
    private var maxTilt = 0f

    override fun onStart() {
        angle = if (rng.chance(0.5f)) START_TILT else -START_TILT
        spin = 0f
        buzzes = 0; buzzesSurvived = 0; nudges = 0; maxTilt = 0f
        buzzPending = false
        lastBuzzAtMs = -10_000; lastNudgeAtMs = -10_000
        nextBuzzMs = 2_500
    }

    override fun step(dtMs: Long) {
        val s = dtMs / 1000f
        spin += stiffness(elapsedMs) * angle * s
        spin *= (1f - DAMPING * s)
        angle += spin * s
        maxTilt = maxOf(maxTilt, abs(angle))

        if (elapsedMs >= nextBuzzMs) {
            buzzDir = if (rng.chance(0.5f)) 1 else -1
            spin += buzzDir * buzzStrength(elapsedMs)
            buzzes++
            buzzPending = true
            lastBuzzAtMs = elapsedMs
            nextBuzzMs = elapsedMs + buzzInterval(elapsedMs) + rng.int(-400, 401)
            emit(GameEvent.Tick)
        }
        if (buzzPending && elapsedMs - lastBuzzAtMs >= BUZZ_SURVIVE_MS) {
            buzzPending = false
            buzzesSurvived++
            emit(GameEvent.Coin)
        }
        if (abs(angle) >= DROP_ANGLE) {
            angle = DROP_ANGLE * (if (angle > 0) 1 else -1)
            refreshScore()
            emit(GameEvent.Fail)
            finish()
            return
        }
        val before = score
        refreshScore()
        if (score / 100 > before / 100) emit(GameEvent.LevelUp)
    }

    private fun refreshScore() {
        score = scoreFor(elapsedMs, buzzesSurvived)
    }

    override fun handleTap(x: Float, y: Float) {
        val side = if (x < width / 2f) -1 else 1
        spin += nudgeFor(side)
        nudges++
        lastNudgeAtMs = elapsedMs
        lastNudgeDir = side
        emit(GameEvent.Tap)
    }

    override fun onContinue() {
        angle = START_TILT * (if (angle > 0) 1 else -1)
        spin = 0f
        buzzPending = false
        nextBuzzMs = elapsedMs + 2_000
    }

    override fun hudLabel() = "Tilt ${abs(angle).toInt()}°"

    override fun stats() = mapOf("seconds" to elapsedMs / 1000, "buzzes" to buzzesSurvived.toLong(), "nudges" to nudges.toLong())
    override fun highlights() = listOf("Held it for ${elapsedMs / 1000} s", "$buzzesSurvived buzzes survived", "$nudges nudges")

    companion object {
        const val START_TILT = 3f
        const val DROP_ANGLE = 55f
        const val NUDGE = 38f
        const val DAMPING = 0.4f
        const val BUZZ_SURVIVE_MS = 1_200L
        const val BUZZ_POINTS = 3

        /** How fast a lean grows (1/s²): 1.8 at the start, wobblier towards 5. */
        fun stiffness(elapsedMs: Long): Float = Difficulty.asymptotic(elapsedMs / 30_000f, 1.8f, 5f, 1f)

        /** Average time between buzzes: 3.2 s down towards 1.4 s. */
        fun buzzInterval(elapsedMs: Long): Long = Difficulty.asymptotic(elapsedMs / 30_000f, 3_200f, 1_400f, 1f).toLong()

        /** Spin added by a buzz in °/s: 25 rising towards 60. */
        fun buzzStrength(elapsedMs: Long): Float = Difficulty.asymptotic(elapsedMs / 30_000f, 25f, 60f, 1f)

        /** Tapping the right half pushes the phone back to the left, and vice versa. */
        fun nudgeFor(side: Int): Float = -side * NUDGE

        fun scoreFor(elapsedMs: Long, buzzesSurvived: Int): Int = (elapsedMs / 100).toInt() + BUZZ_POINTS * buzzesSurvived
    }
}
