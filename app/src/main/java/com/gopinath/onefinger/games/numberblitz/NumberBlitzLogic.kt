package com.gopinath.onefinger.games.numberblitz

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.core.engine.Geometry

/**
 * Number Blitz: numbers scatter on screen; tap them in ascending order. Each cleared board adds
 * more numbers and a tighter board clock. Classic: a board timing out ends the run. Endless: it
 * costs one of 3 lives. Time attack: one global clock and no board clock.
 */
class NumberBlitzLogic : BaseGame() {
    override val id = GameId.NUMBER_BLITZ

    data class Tile(val value: Int, val x: Float, val y: Float, val appearAtMs: Long, var cleared: Boolean = false)

    val tiles = ArrayList<Tile>()
    var next = 1
        private set
    var board = 0
        private set
    var wrongTaps = 0
        private set
    var lastWrongAtMs = -10_000L
        private set
    var boardDeadline: Long? = null
        private set
    private var boardStart = 0L
    private var cleared = 0

    val tileRadius get() = unit * 0.075f
    private val timedBoards get() = config.mode != GameMode.TIME_ATTACK_30 && config.mode != GameMode.TIME_ATTACK_60
    override val maxLives: Int? get() = if (config.mode == GameMode.ENDLESS) 3 else null

    fun countFor(board: Int) = (4 + board).coerceAtMost(16)
    fun msPerNumber(board: Int): Long = Difficulty.asymptotic(board / 12f, 1300f, 520f, 1.2f).toLong()
    fun staggerMs(board: Int): Long = Difficulty.asymptotic(board / 10f, 140f, 35f, 1.3f).toLong()

    override fun onStart() {
        board = 0; wrongTaps = 0; cleared = 0
        newBoard()
    }

    private fun newBoard() {
        board++
        next = 1
        tiles.clear()
        val n = countFor(board)
        val r = tileRadius
        val top = height * 0.17f + r
        val values = (1..n).toMutableList()
        // Shuffle reveal order so numbers pop in randomly.
        for (i in values.indices.reversed()) {
            val j = rng.int(0, i + 1)
            val t = values[i]; values[i] = values[j]; values[j] = t
        }
        val stagger = staggerMs(board)
        values.forEachIndexed { idx, v ->
            var placed = false
            var attempt = 0
            while (!placed && attempt < 40) {
                val x = rng.range(r * 1.1f, width - r * 1.1f)
                val y = rng.range(top, height - r * 1.1f)
                if (tiles.none { Geometry.circlesOverlap(x, y, r * 1.05f, it.x, it.y, r * 1.05f) }) {
                    tiles += Tile(v, x, y, elapsedMs + idx * stagger)
                    placed = true
                }
                attempt++
            }
            if (!placed) tiles += Tile(v, rng.range(r, width - r), rng.range(top, height - r), elapsedMs + idx * stagger)
        }
        boardStart = elapsedMs
        boardDeadline = if (timedBoards) elapsedMs + n * stagger + n * msPerNumber(board) else null
    }

    override fun step(dtMs: Long) {
        val deadline = boardDeadline ?: return
        if (elapsedMs >= deadline) {
            if (lives != null) {
                if (loseLife()) return
                newBoard()
            } else {
                emit(GameEvent.Fail)
                finish()
            }
        }
    }

    override fun handleTap(x: Float, y: Float) {
        val t = tiles.lastOrNull { !it.cleared && elapsedMs >= it.appearAtMs && Geometry.pointInCircle(x, y, it.x, it.y, tileRadius * 1.1f) }
        if (t == null) { emit(GameEvent.Tap); return }
        if (t.value == next) {
            t.cleared = true
            next++
            cleared++
            addScore(NUMBER_POINTS)
            emit(GameEvent.Hit)
            if (next > tiles.size) {
                addScore(BOARD_BONUS)
                emit(GameEvent.LevelUp)
                newBoard()
            }
        } else {
            wrongTaps++
            lastWrongAtMs = elapsedMs
            addScore(-WRONG_PENALTY)
            boardDeadline = boardDeadline?.let { it - WRONG_TIME_PENALTY_MS }
            emit(GameEvent.Miss)
        }
    }

    val boardTimeLeftMs: Long? get() = boardDeadline?.let { (it - elapsedMs).coerceAtLeast(0) }
    val boardTimeFraction: Float?
        get() = boardDeadline?.let { d -> ((d - elapsedMs).toFloat() / (d - boardStart).coerceAtLeast(1)).coerceIn(0f, 1f) }

    override fun onContinue() = newBoard()

    override fun hudLabel() = "Board $board · next $next"
    override fun stats() = mapOf("boards" to (board - 1).toLong(), "numbers" to cleared.toLong(), "wrong" to wrongTaps.toLong())
    override fun highlights() = listOf("${board - 1} boards cleared", "$cleared numbers", "$wrongTaps wrong taps")

    companion object {
        const val NUMBER_POINTS = 10
        const val BOARD_BONUS = 50
        const val WRONG_PENALTY = 15
        const val WRONG_TIME_PENALTY_MS = 1000L
    }
}
