package com.gopinath.onefinger.data.repo

import com.gopinath.onefinger.BuildConfig
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.core.engine.RunResult
import com.gopinath.onefinger.data.local.LocalStore
import com.gopinath.onefinger.data.model.LocalState
import com.gopinath.onefinger.data.model.PendingSubmit
import com.gopinath.onefinger.data.model.ReceivedChallenge
import com.gopinath.onefinger.data.model.RunRecord
import com.gopinath.onefinger.data.model.SentChallenge
import com.gopinath.onefinger.data.remote.Backend
import com.gopinath.onefinger.data.remote.SubmitResult
import com.gopinath.onefinger.domain.Achievement
import com.gopinath.onefinger.domain.AchievementRules
import com.gopinath.onefinger.domain.DailyChallengeRules
import com.gopinath.onefinger.domain.Periods
import com.gopinath.onefinger.domain.PersonalBest
import com.gopinath.onefinger.domain.ScoreRules
import com.gopinath.onefinger.domain.Seeds
import com.gopinath.onefinger.domain.Streak
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import java.util.UUID
import kotlin.random.Random

data class RunTicket(
    val game: GameId,
    val mode: GameMode,
    val seed: Long,
    val sessionId: String?,
    val challenge: ReceivedChallenge? = null,
    val tournamentId: String? = null,
    val startedAt: Long = System.currentTimeMillis(),
)

data class RunSummary(
    val record: RunRecord,
    val best: Int,
    val isNewBest: Boolean,
    val improvement: Int,
    val ranks: Map<String, Int>,
    val coinsAwarded: Int,
    val newAchievements: List<Achievement>,
    val submitted: Boolean,
    val note: String?,
    val challenge: ReceivedChallenge?,
)

/**
 * Run lifecycle. Local-first: every run is stored on the device, then submitted to the server
 * when there is a session. A failed submit is queued and retried while the server still accepts
 * the session (30 minutes).
 */
class GameRepository(
    private val store: LocalStore,
    private val backend: Backend,
    private val online: StateFlow<Boolean>,
) {
    val state get() = store.state

    suspend fun begin(game: GameId, mode: GameMode, challenge: ReceivedChallenge? = null, tournamentId: String? = null, tournamentSeed: Long? = null): RunTicket {
        val today = Periods.utcToday()
        val localSeed = when (mode) {
            GameMode.DAILY -> DailyChallengeRules.forDate(today).seed
            GameMode.FRIEND -> challenge?.seed ?: Random.nextLong()
            GameMode.TOURNAMENT -> tournamentSeed ?: Seeds.seedFor(game, mode, tournamentId ?: "local")
            else -> Random.nextLong()
        }
        if (!backend.available || !online.value) return RunTicket(game, mode, localSeed, null, challenge, tournamentId)
        // Never block the player for long: fall back to an unranked local run after 2.5 s.
        val ticket = withTimeoutOrNull(2_500) {
            runCatching {
                backend.ensureSignedIn()
                backend.startSession(game.key, mode.key, challenge?.id?.takeIf { challenge.remote }, tournamentId)
            }.getOrNull()
        }
        return RunTicket(game, mode, ticket?.seed ?: localSeed, ticket?.sessionId, challenge, tournamentId)
    }

    suspend fun finish(ticket: RunTicket, result: RunResult): RunSummary {
        val now = System.currentTimeMillis()
        val today = Periods.utcToday(now)
        val record = RunRecord(
            id = UUID.randomUUID().toString(),
            game = ticket.game.key,
            mode = ticket.mode.key,
            score = result.score,
            durationMs = result.durationMs,
            at = now,
            seed = ticket.seed,
            continued = result.continued,
            stats = result.stats,
            sessionId = ticket.sessionId,
            challengeId = ticket.challenge?.id,
        )
        val previousBest = store.current.best(ticket.game.key, ticket.mode.key)
        val pb = PersonalBest.apply(previousBest, result.score)
        val verdict = ScoreRules.check(ticket.game, ticket.mode, result.score, result.durationMs, result.stats)

        var state = store.update { s ->
            val streak = Streak.onPlay(Streak.State(s.streakDays, s.streakLastDay?.let(LocalDate::parse)), today)
            s.copy(
                runs = (listOf(record) + s.runs).take(LocalStore.MAX_RUNS),
                totalRuns = s.totalRuns + 1,
                totalPlayMs = s.totalPlayMs + result.durationMs,
                bests = s.bests + ("${ticket.game.key}|${ticket.mode.key}" to pb.best),
                dailyBests = if (ticket.mode == GameMode.DAILY) s.dailyBests + (today.toString() to maxOf(result.score, s.dailyBests[today.toString()] ?: 0)) else s.dailyBests,
                streakDays = streak.days,
                streakLastDay = streak.lastDay?.toString(),
                received = s.received.map { if (it.id == ticket.challenge?.id) it.copy(myScore = maxOf(result.score, it.myScore ?: 0)) else it },
            )
        }

        // Server submission
        var submit: SubmitResult? = null
        var note: String? = null
        if (ticket.sessionId == null) {
            note = if (backend.available) "Offline run — saved as a personal best only" else null
        } else if (verdict is ScoreRules.Verdict.Reject) {
            note = "This run can't be ranked (${verdict.reason})"
        } else {
            submit = runCatching { backend.submitScore(ticket.sessionId, result.score, result.durationMs, result.stats, result.continued) }
                .onFailure {
                    store.update { s -> s.copy(pending = s.pending + PendingSubmit(record.id, ticket.sessionId, result.score, result.durationMs, result.stats, result.continued, now)) }
                    note = "Saved — it will be ranked when you're back online"
                }.getOrNull()
            if (submit != null && !submit.accepted) note = "Not ranked: ${submit.rejectReason ?: "rejected"}"
            if (result.continued) note = "Continued runs count as personal bests only"
        }

        val ranks = submit?.ranks.orEmpty()
        val coins = submit?.coinsAwarded ?: 0
        state = store.update { s ->
            val bestRank = listOfNotNull(s.bestGlobalRank, ranks["alltime"]).minOrNull()
            s.copy(
                runs = s.runs.map { if (it.id == record.id) it.copy(submitted = submit?.accepted == true, rank = ranks["alltime"]) else it },
                bestGlobalRank = bestRank,
                dailyRanks = if (ticket.mode == GameMode.DAILY && ranks["daily"] != null) s.dailyRanks + (today.toString() to minOf(ranks.getValue("daily"), s.dailyRanks[today.toString()] ?: Int.MAX_VALUE)) else s.dailyRanks,
                profile = s.profile.copy(coins = s.profile.coins + coins),
            )
        }
        val unlocked = unlockAchievements(state, result)
        return RunSummary(
            record = record,
            best = pb.best,
            isNewBest = pb.isNewBest && previousBest != null,
            improvement = pb.improvement,
            ranks = ranks,
            coinsAwarded = coins,
            newAchievements = unlocked,
            submitted = submit?.accepted == true,
            note = note,
            challenge = store.current.received.firstOrNull { it.id == ticket.challenge?.id },
        )
    }

    private suspend fun unlockAchievements(s: LocalState, result: RunResult): List<Achievement> {
        val ctx = AchievementRules.Context(
            totalRuns = s.totalRuns,
            perfectsInRun = result.stats["perfects"] ?: 0,
            bestReactionMs = s.runs.filter { it.game == GameId.REACTION_MASTER.key }.mapNotNull { it.stats["bestMs"] }.minOrNull(),
            bestGlobalRank = s.bestGlobalRank,
            dailyRankOne = s.dailyRanks.values.any { it == 1 },
            streakDays = s.streakDays,
        )
        val already = s.achievements.keys.mapNotNull { k -> Achievement.entries.firstOrNull { it.name == k } }.toSet()
        val fresh = AchievementRules.newlyUnlocked(ctx, already)
        if (fresh.isEmpty()) return emptyList()
        val now = System.currentTimeMillis()
        store.update { st ->
            // Achievement coins are local cosmetic coins in local mode; online they are granted by the server.
            val bonus = if (backend.available) 0 else fresh.sumOf { it.reward }
            st.copy(achievements = st.achievements + fresh.associate { it.name to now }, profile = st.profile.copy(coins = st.profile.coins + bonus))
        }
        return fresh.sortedBy { it.ordinal }
    }

    /** Retries queued submissions that the server can still accept. */
    suspend fun flushPending() {
        if (!backend.available || !online.value) return
        val cutoff = System.currentTimeMillis() - 29 * 60_000
        val pending = store.current.pending
        if (pending.isEmpty()) return
        val keep = ArrayList<PendingSubmit>()
        for (p in pending) {
            if (p.createdAt < cutoff) continue
            val r = runCatching { backend.submitScore(p.sessionId, p.score, p.durationMs, p.stats, p.continued) }.getOrNull()
            if (r == null) keep += p
        }
        store.update { it.copy(pending = keep) }
    }

    /** Creates a challenge link for a finished run; works offline with an encoded local id. */
    suspend fun createChallenge(summary: RunSummary): String {
        val s = store.current
        val name = s.profile.username.ifBlank { "A friend" }
        val gameKey = summary.record.game
        val sid = summary.record.sessionId
        // The friend plays exactly the layout the challenger played: same seed.
        val seed = summary.record.seed
        var id = "l" + UUID.randomUUID().toString().replace("-", "").take(10)
        if (sid != null && summary.submitted) {
            runCatching { backend.createChallenge(gameKey, sid) }.getOrNull()?.let { (cid, _) -> id = cid }
        }
        val link = ChallengeLinks.build(BuildConfig.LINK_HOST, id, gameKey, seed, summary.record.score, name)
        store.update { it.copy(sent = (listOf(SentChallenge(id, gameKey, seed, summary.record.score, System.currentTimeMillis(), link)) + it.sent).take(50)) }
        return link
    }

    /** Stores a challenge opened from a link; asks the server for the canonical version if it is remote. */
    suspend fun receiveChallenge(parsed: ChallengeLinks.Parsed): ReceivedChallenge {
        var c = ReceivedChallenge(parsed.id, parsed.game, parsed.seed, parsed.target, parsed.name, System.currentTimeMillis())
        if (!parsed.id.startsWith("l") && backend.available) {
            runCatching { backend.ensureSignedIn(); backend.acceptChallenge(parsed.id) }.getOrNull()?.let { info ->
                c = c.copy(game = info.gameKey, seed = info.seed, targetScore = info.targetScore, fromName = info.creatorName, remote = true)
            }
        }
        store.update { s -> s.copy(received = (listOf(c) + s.received.filterNot { it.id == c.id }).take(50)) }
        return c
    }
}
