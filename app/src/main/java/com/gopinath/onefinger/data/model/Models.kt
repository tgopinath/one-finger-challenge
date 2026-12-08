package com.gopinath.onefinger.data.model

import kotlinx.serialization.Serializable

@Serializable
data class Profile(
    val uid: String = "",
    val username: String = "",
    val avatarId: Int = 0,
    val countryCode: String = "",
    val email: String? = null,
    val isGuest: Boolean = true,
    val coins: Int = 0,
    val premium: Boolean = false,
    val premiumUntil: Long = 0,
    val createdAt: Long = 0,
    val referralCode: String = "",
)

@Serializable
data class Settings(
    val sound: Boolean = true,
    val music: Boolean = true,
    val vibration: Boolean = true,
    val language: String = "en",
    val notifyDaily: Boolean = true,
    val notifyFriends: Boolean = true,
    val notifyWeekly: Boolean = true,
    val notifyAchievements: Boolean = true,
    val theme: String = "default",
)

@Serializable
data class RunRecord(
    val id: String,
    val game: String,
    val mode: String,
    val score: Int,
    val durationMs: Long,
    val at: Long,
    val seed: Long = 0,
    val continued: Boolean = false,
    val stats: Map<String, Long> = emptyMap(),
    val sessionId: String? = null,
    val submitted: Boolean = false,
    val rank: Int? = null,
    val challengeId: String? = null,
)

/** A pending submission retried when the network comes back (server accepts it for 30 min). */
@Serializable
data class PendingSubmit(
    val runId: String,
    val sessionId: String,
    val score: Int,
    val durationMs: Long,
    val stats: Map<String, Long>,
    val continued: Boolean,
    val createdAt: Long,
)

@Serializable
data class ReceivedChallenge(
    val id: String,
    val game: String,
    val seed: Long,
    val targetScore: Int,
    val fromName: String,
    val receivedAt: Long,
    val myScore: Int? = null,
    val remote: Boolean = false,
)

@Serializable
data class SentChallenge(
    val id: String,
    val game: String,
    val seed: Long,
    val myScore: Int,
    val createdAt: Long,
    val link: String,
    val opponentName: String? = null,
    val opponentScore: Int? = null,
)

@Serializable
data class AdCounters(
    val runsSinceInterstitial: Int = 0,
    val lastInterstitialAt: Long = 0,
    val quickRetries: Int = 0,
    val rewardedToday: Int = 0,
    val rewardedDay: String = "",
)

@Serializable
data class LocalState(
    val onboarded: Boolean = false,
    val authChosen: Boolean = false,
    val profile: Profile = Profile(),
    val settings: Settings = Settings(),
    /** Personal best per "game|mode". */
    val bests: Map<String, Int> = emptyMap(),
    val runs: List<RunRecord> = emptyList(),
    val totalRuns: Int = 0,
    val totalPlayMs: Long = 0,
    val achievements: Map<String, Long> = emptyMap(),
    val streakDays: Int = 0,
    val streakLastDay: String? = null,
    val lastRewardClaimDay: String? = null,
    /** Daily challenge best score per date. */
    val dailyBests: Map<String, Int> = emptyMap(),
    val dailyRanks: Map<String, Int> = emptyMap(),
    val bestGlobalRank: Int? = null,
    val pending: List<PendingSubmit> = emptyList(),
    val received: List<ReceivedChallenge> = emptyList(),
    val sent: List<SentChallenge> = emptyList(),
    val ownedThemes: Set<String> = setOf("default"),
    val ads: AdCounters = AdCounters(),
    val referredBy: String? = null,
) {
    fun best(game: String, mode: String): Int? = bests["$game|$mode"]
    fun bestAnyMode(game: String): Int? = bests.filterKeys { it.startsWith("$game|") }.values.maxOrNull()
}

/** Leaderboard row shown in the UI. */
data class BoardEntry(
    val rank: Int,
    val uid: String,
    val username: String,
    val avatarId: Int,
    val countryCode: String,
    val score: Int,
    val isMe: Boolean,
)

data class BoardPage(
    val entries: List<BoardEntry>,
    val myRank: Int?,
    val myScore: Int?,
    val nextCursor: Any?,
    val online: Boolean,
)

data class Tournament(
    val id: String,
    val title: String,
    val game: String,
    val mode: String,
    val seed: Long,
    val startAt: Long,
    val endAt: Long,
    val entryRule: String,
    val rewards: List<String>,
)

data class AppNotification(val id: String, val title: String, val message: String, val type: String, val read: Boolean, val createdAt: Long)

data class Friend(val uid: String, val username: String, val avatarId: Int, val countryCode: String, val friendshipId: String, val pending: Boolean, val incoming: Boolean)
