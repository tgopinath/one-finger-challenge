package com.gopinath.onefinger.domain

import com.gopinath.onefinger.core.engine.GameId

/**
 * The Trending pack: eight original mini-games themed on everyday Indian internet culture (chai,
 * cricket, autos, reels, sweets, signals, rangoli). The first [OPEN_AT_START] are open; every
 * pack game whose goal score you reach (in any mode) opens the next locked one, in pack order.
 * Progress is derived from personal bests, so it works offline and survives reinstalls that
 * restore bests. Locks only apply when picking a game yourself; daily challenges, tournaments
 * and friend challenges always open the game they name.
 */
object TrendingPack {
    const val TITLE = "Trending"
    const val OPEN_AT_START = 3

    /** Pack order = unlock order. */
    val games: List<GameId> = listOf(
        GameId.CHAI_POUR,
        GameId.HIT_SIX,
        GameId.REEL_RUSH,
        GameId.LADOO_CATCH,
        GameId.SIGNAL_GO,
        GameId.RICKSHAW_RUSH,
        GameId.PHONE_BALANCE,
        GameId.RANGOLI_DOTS,
    )

    /** Score (any mode) that clears a pack game. Tuned to a few minutes of play for a newcomer. */
    val goals: Map<GameId, Int> = mapOf(
        GameId.CHAI_POUR to 50,
        GameId.HIT_SIX to 24,
        GameId.REEL_RUSH to 150,
        GameId.LADOO_CATCH to 40,
        GameId.SIGNAL_GO to 300,
        GameId.RICKSHAW_RUSH to 100,
        GameId.PHONE_BALANCE to 150,
        GameId.RANGOLI_DOTS to 50,
    )

    operator fun contains(id: GameId): Boolean = id in games

    fun goal(id: GameId): Int = goals.getValue(id)

    /** Best score for [id] across every mode, from the "game|mode" bests map. */
    fun best(bests: Map<String, Int>, id: GameId): Int? =
        bests.filterKeys { it.startsWith("${id.key}|") }.values.maxOrNull()

    fun isCleared(bests: Map<String, Int>, id: GameId): Boolean = (best(bests, id) ?: 0) >= goal(id)

    fun clearedCount(bests: Map<String, Int>): Int = games.count { isCleared(bests, it) }

    fun unlockedCount(bests: Map<String, Int>): Int = (OPEN_AT_START + clearedCount(bests)).coerceAtMost(games.size)

    /** Games outside the pack are always unlocked. */
    fun isUnlocked(id: GameId, bests: Map<String, Int>): Boolean {
        val i = games.indexOf(id)
        return i < 0 || i < unlockedCount(bests)
    }

    /** The next game that will open, or null when the whole pack is open. */
    fun nextLocked(bests: Map<String, Int>): GameId? = games.getOrNull(unlockedCount(bests))

    /** Games that open when bests go from [before] to [after] (e.g. after a run). */
    fun newlyUnlocked(before: Map<String, Int>, after: Map<String, Int>): List<GameId> {
        val from = unlockedCount(before)
        val to = unlockedCount(after)
        return if (to <= from) emptyList() else games.subList(from, to).toList()
    }

    /** How many more pack goals must be reached before [id] opens (0 = open). */
    fun goalsToUnlock(id: GameId, bests: Map<String, Int>): Int {
        val i = games.indexOf(id)
        return if (i < 0) 0 else (i - unlockedCount(bests) + 1).coerceAtLeast(0)
    }

    /** One line for a locked game's card, e.g. "Reach 2 more Trending goals to open". */
    fun lockHint(id: GameId, bests: Map<String, Int>): String {
        val left = goalsToUnlock(id, bests)
        return if (left == 0) "Open" else "Reach $left more Trending goal${if (left == 1) "" else "s"} to open"
    }
}
