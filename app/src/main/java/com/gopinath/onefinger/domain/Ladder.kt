package com.gopinath.onefinger.domain

import com.gopinath.onefinger.core.engine.GameConfig
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameLogic
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.core.engine.Rng
import com.gopinath.onefinger.core.engine.RunStatus
import com.gopinath.onefinger.games.dontouchred.DontTouchRedLogic
import com.gopinath.onefinger.games.lastsecond.LastSecondLogic
import com.gopinath.onefinger.games.numberblitz.NumberBlitzLogic
import com.gopinath.onefinger.games.reaction.ReactionMasterLogic
import com.gopinath.onefinger.games.taprush.TapRushLogic

/**
 * Level Ladder: 1000 levels generated from a fixed formula (not hand-designed). Each level is a
 * game, a seed (so the layout is the same every time) and an optional clock. Its score targets
 * come from a reference run by [LadderBot] on that exact seed and screen size: 1 star asks for a
 * share of the bot's score that grows from 45% at level 1 to 90% at level 1000, 3 stars ask for
 * the bot's full score. Every target has therefore been reached by a real run of the game rules,
 * and the unit tests replay all 1000 levels to prove it.
 */
object Ladder {
    const val SIZE = 1000

    /** Games with a clear score goal and a fair, human-paced reference player. */
    val games: List<GameId> = listOf(
        GameId.TAP_RUSH, GameId.DONT_TOUCH_RED, GameId.NUMBER_BLITZ, GameId.REACTION_MASTER, GameId.LAST_SECOND,
    )

    data class Level(val number: Int, val game: GameId, val seed: Long, val timeLimitMs: Long?) {
        val config: GameConfig get() = GameConfig(GameMode.LADDER, seed, timeLimitMs)
    }

    data class Targets(val one: Int, val two: Int, val three: Int) {
        fun stars(score: Int): Int = when {
            score >= three -> 3
            score >= two -> 2
            score >= one -> 1
            else -> 0
        }
    }

    fun level(n: Int): Level {
        require(n in 1..SIZE) { "Level $n is outside 1..$SIZE" }
        val r = Rng(0x0F1A_DDE5L * n + 17)
        val game = sequence[n - 1]
        val t = (n - 1) / (SIZE - 1f)
        val limit = when (game) {
            GameId.DONT_TOUCH_RED -> (20_000 + 40_000 * t).toLong() / 1000 * 1000
            GameId.NUMBER_BLITZ -> (30_000 + 30_000 * t).toLong() / 1000 * 1000
            else -> null // Tap Rush keeps its 30 s; Reaction Master and Last Second play fixed rounds.
        }
        return Level(n, game, r.nextLong(), limit)
    }

    /** The game for every level: seeded, never the same game twice in a row. */
    private val sequence: List<GameId> by lazy {
        val r = Rng(0x5EEDL)
        val out = ArrayList<GameId>(SIZE)
        while (out.size < SIZE) {
            val pick = games[r.int(0, games.size)]
            if (pick != out.lastOrNull()) out += pick
        }
        out
    }

    /** Share of the reference score needed for one star. */
    fun oneStarShare(n: Int): Float = 0.45f + 0.45f * (n - 1) / (SIZE - 1f)

    fun targets(level: Level, width: Float, height: Float): Targets {
        val ref = LadderBot.play(level, width, height)
        val one = (ref * oneStarShare(level.number)).toInt().coerceAtLeast(1)
        val two = maxOf(one, (ref * minOf(1f, oneStarShare(level.number) + 0.1f)).toInt())
        val three = maxOf(two, ref)
        return Targets(one, two, three)
    }

    fun create(game: GameId): GameLogic = when (game) {
        GameId.TAP_RUSH -> TapRushLogic()
        GameId.DONT_TOUCH_RED -> DontTouchRedLogic()
        GameId.NUMBER_BLITZ -> NumberBlitzLogic()
        GameId.REACTION_MASTER -> ReactionMasterLogic()
        GameId.LAST_SECOND -> LastSecondLogic()
        else -> error("$game is not a ladder game")
    }

    /** Keeps the best star count per level. */
    fun record(stars: Map<String, Int>, level: Int, earned: Int): Map<String, Int> {
        val key = level.toString()
        return if (earned > (stars[key] ?: 0)) stars + (key to earned) else stars
    }

    /** A level is open when every level before it has at least one star. */
    fun isOpen(stars: Map<String, Int>, level: Int): Boolean = level <= cleared(stars) + 1

    /** Levels cleared in a row from level 1; this is what unlocks characters (see [Characters]). */
    fun cleared(stars: Map<String, Int>): Int {
        var n = 0
        while (n < SIZE && (stars[(n + 1).toString()] ?: 0) > 0) n++
        return n
    }
}

/**
 * The reference player used to set ladder targets. It is deliberately human-paced: it acts at
 * most once every [DECISION_MS], only reacts to things that have been on screen for at least
 * [SEE_MS], waits 300–380 ms on Reaction Master and stops Last Second up to ±150 ms off.
 */
object LadderBot {
    const val DECISION_MS = 330L
    const val SEE_MS = 250L
    private const val STEP_MS = 16L

    fun play(level: Ladder.Level, width: Float, height: Float): Int {
        val g = Ladder.create(level.game)
        g.start(width, height, level.config)
        val r = Rng(level.seed xor 0x7A11L)
        var nextDecision = 0L
        var reactAt = -1L
        var stopError = r.int(-150, 151).toLong()
        var lastRound = -1
        var guard = 0
        while (g.status == RunStatus.Running && guard++ < 200_000) {
            g.update(STEP_MS)
            val now = g.elapsedMs
            when (g) {
                is TapRushLogic -> if (now >= nextDecision) {
                    val t = g.targets.filter { !it.danger && now - it.bornMs >= SEE_MS && it.remaining(now) > 60 }.minByOrNull { it.remaining(now) }
                    if (t != null) { g.onTap(t.x, t.y); nextDecision = now + DECISION_MS }
                }
                is DontTouchRedLogic -> if (now >= nextDecision) {
                    val c = g.circles.filter { it.kind != DontTouchRedLogic.Kind.Red && now - it.bornMs >= SEE_MS }
                        .filter { c -> g.circles.none { o -> o.kind == DontTouchRedLogic.Kind.Red && o.id > c.id && overlaps(o, c) } }
                        .minByOrNull { it.bornMs + it.lifeMs }
                    if (c != null) { g.onTap(c.x, c.y); nextDecision = now + DECISION_MS }
                }
                is NumberBlitzLogic -> if (now >= nextDecision) {
                    val t = g.tiles.firstOrNull { !it.cleared && it.value == g.next && now - it.appearAtMs >= SEE_MS }
                    if (t != null) { g.onTap(t.x, t.y); nextDecision = now + DECISION_MS + 60 }
                }
                is ReactionMasterLogic -> {
                    if (g.phase == ReactionMasterLogic.Phase.Signal) {
                        if (reactAt < 0) reactAt = now + r.int(300, 381)
                        if (now >= reactAt) { g.onTap(0f, 0f); reactAt = -1 }
                    } else reactAt = -1
                }
                is LastSecondLogic -> {
                    if (g.round != lastRound) { lastRound = g.round; stopError = r.int(-150, 151).toLong() }
                    if (g.phase == LastSecondLogic.Phase.Running && g.clockMs >= g.targetMs + stopError) g.onTap(0f, 0f)
                }
            }
        }
        return g.result().score
    }

    private fun overlaps(a: DontTouchRedLogic.Circle, b: DontTouchRedLogic.Circle): Boolean {
        val dx = a.x - b.x; val dy = a.y - b.y
        val r = a.radius * 1.1f + b.radius * 1.1f
        return dx * dx + dy * dy < r * r
    }
}
