package com.gopinath.onefinger.games.lastsecond

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode
import kotlin.math.abs

/**
 * Last Second: a stopwatch runs; tap to stop it exactly on the target time. The digits hide
 * after a few seconds, so you have to feel the time. Classic = 3 rounds (5.00 s, a random
 * target, then 10.00 s). Time attack and endless use shorter random targets; endless ends when
 * you miss by more than 200 ms.
 */
class LastSecondLogic : BaseGame() {
    override val id = GameId.LAST_SECOND

    enum class Phase { Running, Result, Done }

    var phase = Phase.Running
        private set
    var round = 0
        private set
    var targetMs = 0L
        private set
    var hideAfterMs = 0L
        private set
    val diffs = ArrayList<Long>()
    var lastStopMs: Long? = null
        private set
    private var roundStart = 0L
    private var phaseStart = 0L

    override val supportsContinue = false

    private val fixedRounds: Int?
        get() = when (config.mode) {
            GameMode.TIME_ATTACK_30, GameMode.TIME_ATTACK_60, GameMode.ENDLESS -> null
            else -> ROUNDS
        }

    /** Stopwatch value for the current round. */
    val clockMs: Long get() = if (phase == Phase.Running) elapsedMs - roundStart else (lastStopMs ?: 0)
    val digitsVisible: Boolean get() = phase != Phase.Running || clockMs < hideAfterMs

    override fun onStart() {
        diffs.clear(); round = 0; lastStopMs = null
        beginRound()
    }

    private fun beginRound() {
        round++
        val fixed = fixedRounds != null
        targetMs = when {
            fixed && round == 1 -> 5_000
            fixed && round == 2 -> rng.int(600, 900) * 10L // 6.00–8.99 s
            fixed -> 10_000
            else -> rng.int(200, 450) * 10L // 2.00–4.49 s
        }
        hideAfterMs = when {
            fixed && round == 1 -> 3_000
            fixed && round == 2 -> 2_000
            fixed -> 1_500
            else -> (targetMs / 2).coerceAtMost(1_500)
        }
        roundStart = elapsedMs
        phase = Phase.Running
        lastStopMs = null
    }

    override fun step(dtMs: Long) {
        when (phase) {
            Phase.Running -> if (elapsedMs - roundStart >= targetMs + OVERRUN_MS) stop(elapsedMs - roundStart)
            Phase.Result -> if (elapsedMs - phaseStart >= RESULT_MS) advance()
            Phase.Done -> Unit
        }
    }

    override fun handleTap(x: Float, y: Float) {
        when (phase) {
            Phase.Running -> stop(elapsedMs - roundStart)
            Phase.Result -> if (elapsedMs - phaseStart > 450) advance()
            Phase.Done -> Unit
        }
    }

    private fun stop(clock: Long) {
        lastStopMs = clock
        val diff = abs(clock - targetMs)
        diffs += diff
        addScore(pointsFor(diff))
        emit(
            when {
                diff <= 20 -> GameEvent.Perfect
                diff <= 150 -> GameEvent.Hit
                else -> GameEvent.Miss
            },
        )
        if (config.mode == GameMode.ENDLESS && diff > ENDLESS_MAX_DIFF) {
            phase = Phase.Done
            emit(GameEvent.Fail)
            finish()
            return
        }
        phase = Phase.Result
        phaseStart = elapsedMs
    }

    private fun advance() {
        val limit = fixedRounds
        if (limit != null && round >= limit) {
            phase = Phase.Done
            finish()
        } else beginRound()
    }

    val lastDiffMs: Long? get() = diffs.lastOrNull()
    val bestDiffMs: Long? get() = diffs.minOrNull()
    val averageDiffMs: Long? get() = if (diffs.isEmpty()) null else diffs.sum() / diffs.size

    override fun hudLabel() = fixedRounds?.let { "Round ${round.coerceAtMost(it)}/$it" } ?: "Round $round"

    override fun stats() = buildMap {
        put("rounds", diffs.size.toLong())
        bestDiffMs?.let { put("bestDiffMs", it) }
        averageDiffMs?.let { put("avgDiffMs", it) }
    }

    override fun highlights() = listOfNotNull(
        bestDiffMs?.let { "Closest ±$it ms" },
        averageDiffMs?.let { "Average ±$it ms" },
    )

    companion object {
        const val ROUNDS = 3
        const val OVERRUN_MS = 1_000L
        const val RESULT_MS = 1_800L
        const val ENDLESS_MAX_DIFF = 200L

        /** 1000 for a dead-on stop, minus one point per millisecond off. */
        fun pointsFor(diffMs: Long): Int = (1000 - diffMs).coerceIn(0, 1000).toInt()

        fun format(ms: Long): String {
            val s = ms / 1000
            val cs = (ms % 1000) / 10
            return "$s.${cs.toString().padStart(2, '0')}"
        }
    }
}
