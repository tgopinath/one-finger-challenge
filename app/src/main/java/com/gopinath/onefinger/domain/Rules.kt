package com.gopinath.onefinger.domain

import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields

/** FNV-1a 32-bit, identical to functions/src/seeds.ts so seeds match across client and server. */
object Seeds {
    fun fnv1a32(text: String): Long {
        var hash = 0x811C9DC5L
        for (b in text.toByteArray(Charsets.UTF_8)) {
            hash = hash xor (b.toLong() and 0xFF)
            hash = (hash * 0x01000193L) and 0xFFFFFFFFL
        }
        return hash
    }

    fun seedFor(game: GameId, mode: GameMode, key: String): Long = fnv1a32("${game.key}|${mode.key}|$key")
}

/** UTC leaderboard period keys. */
object Periods {
    enum class Period(val key: String, val label: String) { DAILY("daily", "Today"), WEEKLY("weekly", "This week"), MONTHLY("monthly", "This month"), ALL_TIME("alltime", "All-time") }

    fun day(date: LocalDate): String = date.toString()
    fun week(date: LocalDate): String {
        val y = date.get(IsoFields.WEEK_BASED_YEAR)
        val w = date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
        return "%d-W%02d".format(y, w)
    }
    fun month(date: LocalDate): String = "%d-%02d".format(date.year, date.monthValue)

    fun key(period: Period, date: LocalDate): String = when (period) {
        Period.DAILY -> day(date)
        Period.WEEKLY -> week(date)
        Period.MONTHLY -> month(date)
        Period.ALL_TIME -> "all"
    }

    fun utcToday(nowMs: Long = System.currentTimeMillis()): LocalDate = Instant.ofEpochMilli(nowMs).atZone(ZoneOffset.UTC).toLocalDate()

    fun boardId(game: GameId, mode: GameMode, period: Period, date: LocalDate): String =
        "${game.key}__${mode.key}__${period.key}__${key(period, date)}"

    /** Milliseconds until the next UTC midnight (daily reset). */
    fun msUntilNextDay(nowMs: Long = System.currentTimeMillis()): Long {
        val now = Instant.ofEpochMilli(nowMs)
        val next = now.atZone(ZoneOffset.UTC).toLocalDate().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant()
        return next.toEpochMilli() - nowMs
    }

    fun msUntilWeekEnd(nowMs: Long = System.currentTimeMillis()): Long {
        val d = utcToday(nowMs)
        val nextMonday = d.with(java.time.temporal.TemporalAdjusters.next(DayOfWeek.MONDAY))
        return nextMonday.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() - nowMs
    }
}

/**
 * Client copy of the server's plausibility caps (functions/src/scoreRules.ts). The server is
 * the authority; the client uses this to avoid submitting runs that would be rejected.
 */
object ScoreRules {
    data class Rule(val perSecond: Int, val absolute: Int, val minDurationMs: Long, val minRoundMs: Long? = null, val fixedCap: Int? = null)

    val rules: Map<GameId, Rule> = mapOf(
        GameId.TAP_RUSH to Rule(60, 1_000_000, 3_000, fixedCap = 6_000),
        GameId.DONT_TOUCH_RED to Rule(8, 100_000, 1_500),
        GameId.PERFECT_DROP to Rule(12, 100_000, 1_000),
        GameId.PRISM_HOP to Rule(4, 100_000, 1_000),
        GameId.REACTION_MASTER to Rule(0, 1_000_000, 2_500, minRoundMs = 1_400, fixedCap = 5_000),
        GameId.STACK_MASTER to Rule(14, 100_000, 1_000),
        GameId.BALL_ESCAPE to Rule(40, 1_000_000, 1_000),
        GameId.NUMBER_BLITZ to Rule(90, 100_000, 2_000),
        GameId.JUMP_OR_DIE to Rule(30, 1_000_000, 1_000),
        GameId.LAST_SECOND to Rule(0, 1_000_000, 9_000, minRoundMs = 2_000, fixedCap = 3_000),
        // Trending pack
        GameId.CHAI_POUR to Rule(20, 100_000, 1_000),
        GameId.HIT_SIX to Rule(6, 100_000, 1_500),
        GameId.RICKSHAW_RUSH to Rule(40, 1_000_000, 1_000),
        GameId.PHONE_BALANCE to Rule(15, 1_000_000, 500),
        GameId.REEL_RUSH to Rule(80, 100_000, 1_500),
        GameId.LADOO_CATCH to Rule(30, 100_000, 1_000),
        GameId.SIGNAL_GO to Rule(60, 100_000, 1_500),
        GameId.RANGOLI_DOTS to Rule(20, 100_000, 2_000),
    )

    private fun fixedRoundMode(mode: GameMode) = mode == GameMode.CLASSIC || mode == GameMode.DAILY || mode == GameMode.FRIEND || mode == GameMode.TOURNAMENT

    fun maxScore(game: GameId, mode: GameMode, durationMs: Long): Int {
        val r = rules.getValue(game)
        val seconds = durationMs / 1000.0
        var cap = if (r.minRoundMs != null) {
            1000 * maxOf(1, (durationMs / r.minRoundMs).toInt())
        } else {
            (50 + r.perSecond * seconds).toInt()
        }
        cap = minOf(cap, r.absolute)
        if (r.fixedCap != null && fixedRoundMode(mode)) cap = minOf(cap, r.fixedCap)
        return cap
    }

    sealed interface Verdict {
        data object Ok : Verdict
        data class Reject(val reason: String) : Verdict
    }

    fun check(game: GameId, mode: GameMode, score: Int, durationMs: Long, stats: Map<String, Long>): Verdict {
        val r = rules.getValue(game)
        if (score < 0) return Verdict.Reject("negative")
        if (score > 0 && durationMs < r.minDurationMs) return Verdict.Reject("too_short")
        if (score > maxScore(game, mode, durationMs)) return Verdict.Reject("over_cap")
        if (game == GameId.REACTION_MASTER && (stats["rounds"] ?: 0) > 0 && (stats["bestMs"] ?: Long.MAX_VALUE) < 100) return Verdict.Reject("inhuman_reaction")
        return Verdict.Ok
    }
}

/** Personal best bookkeeping: higher score is always better. */
object PersonalBest {
    data class Outcome(val best: Int, val isNewBest: Boolean, val improvement: Int)

    fun apply(previousBest: Int?, score: Int): Outcome {
        if (previousBest == null) return Outcome(score, score > 0, score)
        return if (score > previousBest) Outcome(score, true, score - previousBest) else Outcome(previousBest, false, 0)
    }
}

/**
 * Daily participation streak. A consecutive UTC day extends the streak, the same day keeps it,
 * a missed day restarts it at 1. Missing a day never removes coins or badges already earned.
 */
object Streak {
    data class State(val days: Int, val lastDay: LocalDate?)

    fun onPlay(state: State, today: LocalDate): State {
        val last = state.lastDay ?: return State(1, today)
        val gap = ChronoUnit.DAYS.between(last, today)
        return when {
            gap <= 0L -> state
            gap == 1L -> State(state.days + 1, today)
            else -> State(1, today)
        }
    }

    /** Coins for claiming the daily reward on streak day [days]: 20, +5 per day, capped at 60. */
    fun rewardFor(days: Int): Int = (20 + (days - 1).coerceAtLeast(0) * 5).coerceAtMost(60)
}

/** The daily challenge is derived deterministically so it works offline and matches the server. */
object DailyChallengeRules {
    private val EPOCH: LocalDate = LocalDate.of(2026, 1, 1)
    /** The original ten games in ARCHITECTURE.md table order; packs added later are not in the rotation. */
    val ORDER: List<GameId> = GameId.entries.take(10)

    data class Daily(val date: LocalDate, val game: GameId, val seed: Long, val rewardCoins: Int, val rules: String)

    fun forDate(date: LocalDate): Daily {
        val days = ChronoUnit.DAYS.between(EPOCH, date)
        val idx = Math.floorMod(days, ORDER.size.toLong()).toInt()
        val game = ORDER[idx]
        return Daily(date, game, Seeds.seedFor(game, GameMode.DAILY, date.toString()), 50, "Classic rules · same seed for everyone · best score counts")
    }
}

enum class Achievement(val title: String, val description: String, val icon: String, val reward: Int) {
    FIRST_GAME("First Game", "Finish your first run", "flag", 10),
    TEN_GAMES("10 Games Played", "Finish 10 runs", "ten", 25),
    HUNDRED_GAMES("100 Games Played", "Finish 100 runs", "hundred", 100),
    PERFECT_10("Perfect 10", "Score 10 perfects in a single run", "target", 50),
    SPEED_DEMON("Speed Demon", "React in under 200 ms", "bolt", 50),
    TOP_100("Top 100", "Reach the global top 100 on any board", "trophy", 100),
    TOP_10("Top 10", "Reach the global top 10 on any board", "crown", 250),
    DAILY_CHAMPION("Daily Champion", "Finish #1 on a daily challenge", "medal", 300),
    WINNING_STREAK("Winning Streak", "Play 7 days in a row", "fire", 100);
}

object AchievementRules {
    data class Context(
        val totalRuns: Int,
        val perfectsInRun: Long,
        val bestReactionMs: Long?,
        val bestGlobalRank: Int?,
        val dailyRankOne: Boolean,
        val streakDays: Int,
    )

    fun earned(ctx: Context): Set<Achievement> = buildSet {
        if (ctx.totalRuns >= 1) add(Achievement.FIRST_GAME)
        if (ctx.totalRuns >= 10) add(Achievement.TEN_GAMES)
        if (ctx.totalRuns >= 100) add(Achievement.HUNDRED_GAMES)
        if (ctx.perfectsInRun >= 10) add(Achievement.PERFECT_10)
        if ((ctx.bestReactionMs ?: Long.MAX_VALUE) < 200) add(Achievement.SPEED_DEMON)
        ctx.bestGlobalRank?.let {
            if (it <= 100) add(Achievement.TOP_100)
            if (it <= 10) add(Achievement.TOP_10)
        }
        if (ctx.dailyRankOne) add(Achievement.DAILY_CHAMPION)
        if (ctx.streakDays >= 7) add(Achievement.WINNING_STREAK)
    }

    /** Newly unlocked = earned now minus already unlocked. */
    fun newlyUnlocked(ctx: Context, already: Set<Achievement>): Set<Achievement> = earned(ctx) - already
}

/** Ranking helpers used by the local leaderboard and tests. */
object Ranking {
    data class Entry(val uid: String, val name: String, val score: Int, val achievedAt: Long, val countryCode: String = "")

    /** Best score per user, sorted by score desc then earliest achievement. */
    fun rank(entries: List<Entry>): List<Pair<Int, Entry>> {
        val best = entries.groupBy { it.uid }.map { (_, list) ->
            list.sortedWith(compareByDescending<Entry> { it.score }.thenBy { it.achievedAt }).first()
        }
        val sorted = best.sortedWith(compareByDescending<Entry> { it.score }.thenBy { it.achievedAt })
        return sorted.mapIndexed { i, e -> (i + 1) to e }
    }

    /** Rank of a score among others' best scores: 1 + number of strictly higher scores. */
    fun rankOf(score: Int, others: List<Int>): Int = 1 + others.count { it > score }
}
