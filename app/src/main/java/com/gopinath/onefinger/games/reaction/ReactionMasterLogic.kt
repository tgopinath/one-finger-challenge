package com.gopinath.onefinger.games.reaction

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode

/**
 * Reaction Master: wait for the signal, then tap as fast as you can. Tapping early is a false
 * start. Classic = 5 rounds; time attack = as many rounds as the clock allows; endless = until a
 * false start or a reaction slower than 450 ms.
 *
 * Reaction time is measured from the frame the signal was first shown to the frame the tap was
 * handled, so it is accurate to one frame (≈16 ms at 60 Hz).
 */
class ReactionMasterLogic : BaseGame() {
    override val id = GameId.REACTION_MASTER

    enum class Phase { Waiting, Signal, Result, FalseStart, Done }

    var phase = Phase.Waiting
        private set
    var round = 0
        private set
    val times = ArrayList<Long>()
    var falseStarts = 0
        private set
    var lastMs: Long? = null
        private set
    private var phaseStart = 0L
    private var signalAt = 0L
    private var shownAt = -1L

    override val supportsContinue = false

    private val fixedRounds: Int?
        get() = when (config.mode) {
            GameMode.TIME_ATTACK_30, GameMode.TIME_ATTACK_60, GameMode.ENDLESS -> null
            else -> ROUNDS
        }

    override fun onStart() {
        times.clear(); falseStarts = 0; round = 0; lastMs = null
        beginRound()
    }

    private fun beginRound() {
        round++
        phase = Phase.Waiting
        phaseStart = elapsedMs
        signalAt = elapsedMs + rng.int(MIN_WAIT_MS.toInt(), MAX_WAIT_MS.toInt())
        shownAt = -1
    }

    override fun step(dtMs: Long) {
        when (phase) {
            Phase.Waiting -> if (elapsedMs >= signalAt) {
                phase = Phase.Signal
                shownAt = elapsedMs
                emit(GameEvent.Tick)
            }
            Phase.Signal -> if (elapsedMs - shownAt > TIMEOUT_MS) recordRound(TIMEOUT_MS)
            Phase.Result, Phase.FalseStart -> {
                val hold = if (phase == Phase.Result) RESULT_MS else FALSE_START_MS
                if (elapsedMs - phaseStart >= hold) advance()
            }
            Phase.Done -> Unit
        }
    }

    private fun advance() {
        val limit = fixedRounds
        if (limit != null && round >= limit) {
            phase = Phase.Done
            finish()
        } else beginRound()
    }

    override fun handleTap(x: Float, y: Float) {
        when (phase) {
            Phase.Waiting -> {
                falseStarts++
                lastMs = null
                emit(GameEvent.Fail)
                if (config.mode == GameMode.ENDLESS) { phase = Phase.Done; finish(); return }
                phase = Phase.FalseStart
                phaseStart = elapsedMs
            }
            Phase.Signal -> {
                val ms = elapsedMs - shownAt
                if (ms < HUMAN_FLOOR_MS) {
                    // Faster than humanly possible: an anticipation, treated as a false start.
                    falseStarts++
                    lastMs = null
                    emit(GameEvent.Fail)
                    phase = Phase.FalseStart
                    phaseStart = elapsedMs
                    return
                }
                recordRound(ms)
            }
            Phase.Result -> if (elapsedMs - phaseStart > 300) advance()
            else -> Unit
        }
    }

    private fun recordRound(ms: Long) {
        times += ms
        lastMs = ms
        addScore(pointsFor(ms))
        emit(if (ms < 250) GameEvent.Perfect else GameEvent.Hit)
        if (config.mode == GameMode.ENDLESS && ms > ENDLESS_SLOW_MS) {
            phase = Phase.Done
            emit(GameEvent.Fail)
            finish()
            return
        }
        phase = Phase.Result
        phaseStart = elapsedMs
    }

    /** Test hook: how long until the signal appears. */
    internal fun msUntilSignal(): Long = (signalAt - elapsedMs).coerceAtLeast(0)

    val bestMs: Long? get() = times.minOrNull()
    val averageMs: Long? get() = if (times.isEmpty()) null else times.sum() / times.size

    override fun hudLabel() = fixedRounds?.let { "Round ${round.coerceAtMost(it)}/$it" } ?: "Round $round"

    override fun stats() = buildMap {
        put("rounds", times.size.toLong())
        put("falseStarts", falseStarts.toLong())
        bestMs?.let { put("bestMs", it) }
        averageMs?.let { put("avgMs", it) }
    }

    override fun highlights() = listOfNotNull(
        averageMs?.let { "Average $it ms" },
        bestMs?.let { "Best $it ms" },
        "$falseStarts false start${if (falseStarts == 1) "" else "s"}",
    )

    companion object {
        const val ROUNDS = 5
        const val MIN_WAIT_MS = 1200L
        const val MAX_WAIT_MS = 4000L
        const val TIMEOUT_MS = 1000L
        const val RESULT_MS = 1100L
        const val FALSE_START_MS = 1300L
        const val HUMAN_FLOOR_MS = 100L
        const val ENDLESS_SLOW_MS = 450L

        /** 1000 points for an instant tap, falling linearly to 0 at one second. */
        fun pointsFor(ms: Long): Int = (1000 - ms).coerceIn(0, 1000).toInt()
    }
}
