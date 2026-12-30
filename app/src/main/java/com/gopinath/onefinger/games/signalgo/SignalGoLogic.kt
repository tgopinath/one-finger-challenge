package com.gopinath.onefinger.games.signalgo

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId

/**
 * Signal Go: you are first in line at a traffic signal. Tap the moment it turns green. Tap on
 * red (or on a teasing amber flicker) and you jumped the signal; wait too long and everyone
 * honks. Sometimes the walk sign lights instead of green: keep your finger off until it ends.
 * The green window shrinks every round. Faster starts score more (10–100 per round).
 */
class SignalGoLogic : BaseGame() {
    override val id = GameId.SIGNAL_GO

    enum class Phase { Red, Green, Walk, Result }
    enum class Outcome(val label: String) { Go("GO!"), Jumped("Jumped the signal!"), Honked("Honk honk! Too slow"), Waited("Nice wait"), Blocked("Pedestrians crossing!") }

    var phase = Phase.Red
        private set
    var round = 0
        private set
    var signalAtMs = 0L
        private set
    /** Amber tease during red: shown between these times (empty when none). */
    var amberFromMs = -1L
        private set
    var amberToMs = -1L
        private set
    var walkRound = false
        private set
    var lastOutcome: Outcome? = null
        private set
    var lastReactionMs = 0L
        private set
    var lastPoints = 0
        private set
    var resultAtMs = 0L
        private set
    var bestMs = 0L
        private set
    private var totalMs = 0L
    private var goes = 0
    private var jumps = 0

    private val timed get() = timeLimitMs != null
    override val maxLives: Int? get() = if (timed) null else 3

    fun windowMs(): Long = windowMs(round)
    val amberOn: Boolean get() = phase == Phase.Red && elapsedMs in amberFromMs until amberToMs

    override fun onStart() {
        round = 0; bestMs = 0; totalMs = 0; goes = 0; jumps = 0
        lastOutcome = null
        newRound()
    }

    private fun newRound() {
        phase = Phase.Red
        val redMs = rng.range(1_200f, 3_200f).toLong()
        signalAtMs = elapsedMs + redMs
        if (round >= 2 && rng.chance(0.35f)) {
            amberFromMs = elapsedMs + (redMs * rng.range(0.3f, 0.6f)).toLong()
            amberToMs = amberFromMs + AMBER_MS
        } else {
            amberFromMs = -1; amberToMs = -1
        }
        walkRound = round >= 3 && rng.chance(WALK_CHANCE)
    }

    override fun step(dtMs: Long) {
        when (phase) {
            Phase.Red -> if (elapsedMs >= signalAtMs) phase = if (walkRound) Phase.Walk else Phase.Green
            Phase.Green -> if (elapsedMs - signalAtMs > windowMs()) penalty(Outcome.Honked)
            Phase.Walk -> if (elapsedMs - signalAtMs >= WALK_MS) {
                addScore(WALK_BONUS)
                finishRound(Outcome.Waited, WALK_BONUS)
                emit(GameEvent.Coin)
            }
            Phase.Result -> if (elapsedMs - resultAtMs >= RESULT_MS) {
                round++
                newRound()
            }
        }
    }

    override fun handleTap(x: Float, y: Float) {
        when (phase) {
            Phase.Red -> penalty(Outcome.Jumped)
            Phase.Walk -> penalty(Outcome.Blocked)
            Phase.Green -> {
                val rt = elapsedMs - signalAtMs
                if (rt < MIN_HUMAN_MS) { penalty(Outcome.Jumped); return }
                val pts = pointsFor(rt, windowMs())
                lastReactionMs = rt
                bestMs = if (bestMs == 0L) rt else minOf(bestMs, rt)
                totalMs += rt; goes++
                addScore(pts)
                emit(if (rt <= 250) GameEvent.Perfect else GameEvent.Hit)
                finishRound(Outcome.Go, pts)
            }
            Phase.Result -> Unit
        }
    }

    private fun finishRound(o: Outcome, points: Int) {
        lastOutcome = o
        lastPoints = points
        phase = Phase.Result
        resultAtMs = elapsedMs
    }

    private fun penalty(o: Outcome) {
        if (o == Outcome.Jumped || o == Outcome.Blocked) jumps++
        finishRound(o, if (timed) -PENALTY else 0)
        if (timed) { addScore(-PENALTY); emit(GameEvent.Miss) } else loseLife()
    }

    override fun onContinue() {
        round++
        newRound()
    }

    override fun hudLabel() = "Signal ${round + 1}"

    override fun stats() = mapOf("rounds" to goes.toLong(), "bestMs" to bestMs, "avgMs" to (if (goes > 0) totalMs / goes else 0L), "jumps" to jumps.toLong())
    override fun highlights() = listOfNotNull(
        "$goes clean starts",
        if (goes > 0) "Best ${bestMs} ms · average ${totalMs / goes} ms" else null,
        "$jumps signals jumped",
    )

    companion object {
        const val AMBER_MS = 350L
        const val WALK_MS = 1_100L
        const val WALK_CHANCE = 0.22f
        const val WALK_BONUS = 5
        const val RESULT_MS = 700L
        const val PENALTY = 20
        /** Taps this soon after green are guesses, not reactions. */
        const val MIN_HUMAN_MS = 100L

        /** Time allowed to react: 900 ms shrinking towards 420 ms. */
        fun windowMs(round: Int): Long = Difficulty.asymptotic(round / 12f, 900f, 420f, 1f).toLong()

        /** 10 for just making it, up to 100 for an instant start. */
        fun pointsFor(reactionMs: Long, windowMs: Long): Int =
            10 + (90 * (1f - reactionMs.toFloat() / windowMs)).toInt().coerceIn(0, 90)
    }
}
