package com.gopinath.onefinger.data.remote

import com.gopinath.onefinger.data.model.AppNotification
import com.gopinath.onefinger.data.model.BoardPage
import com.gopinath.onefinger.data.model.Friend
import com.gopinath.onefinger.data.model.Profile
import com.gopinath.onefinger.data.model.Tournament

/** Thrown when online features are unavailable (offline, or a local-mode build). */
class BackendUnavailable(message: String = "Online features are unavailable") : Exception(message)

/** A server error with the callable's code (e.g. "resource-exhausted", "already-exists"). */
class BackendError(val code: String, message: String) : Exception(message)

data class SessionTicket(val sessionId: String, val seed: Long, val serverStartMs: Long)

data class SubmitResult(
    val accepted: Boolean,
    val validatedScore: Int,
    val personalBest: Int?,
    val ranks: Map<String, Int>,
    val coinsAwarded: Int,
    val rejectReason: String?,
)

data class ChallengeInfo(val challengeId: String, val gameKey: String, val mode: String, val seed: Long, val targetScore: Int, val creatorName: String)

enum class BoardScope { Global, Friends, Country }

/**
 * Everything the app needs from the server. [FirebaseBackend] implements it when the build has
 * google-services.json; [OfflineBackend] otherwise.
 */
interface Backend {
    val available: Boolean
    fun currentUid(): String?
    fun isAnonymous(): Boolean

    suspend fun ensureSignedIn(): String
    suspend fun signInWithGoogle(idToken: String): Profile
    suspend fun signInWithEmail(email: String, password: String, create: Boolean): Profile
    suspend fun signOut()
    suspend fun deleteAccount()

    suspend fun loadProfile(): Profile?
    suspend fun saveProfile(username: String, avatarId: Int, countryCode: String)
    suspend fun registerPushToken(token: String)

    suspend fun startSession(gameKey: String, mode: String, challengeId: String?, tournamentId: String?): SessionTicket
    suspend fun submitScore(sessionId: String, score: Int, durationMs: Long, stats: Map<String, Long>, continued: Boolean): SubmitResult

    suspend fun loadBoard(boardId: String, scope: BoardScope, countryCode: String, friendUids: List<String>, cursor: Any?): BoardPage

    suspend fun createChallenge(gameKey: String, sessionId: String): Pair<String, String>
    suspend fun acceptChallenge(challengeId: String): ChallengeInfo

    suspend fun claimDailyReward(): Pair<Int, Int>
    suspend fun grantRewardedCoins(adNonce: String): Int
    suspend fun redeemReferral(code: String)
    suspend fun verifyPurchase(productId: String, purchaseToken: String): Pair<String, Long>

    suspend fun loadDailySeed(date: String): Long?
    suspend fun loadTournaments(): List<Tournament>
    suspend fun loadNotifications(): List<AppNotification>
    suspend fun markNotificationRead(id: String)

    suspend fun loadFriends(): List<Friend>
    suspend fun sendFriendRequest(username: String)
    suspend fun respondFriend(friendshipId: String, accept: Boolean)
}

class OfflineBackend : Backend {
    override val available = false
    override fun currentUid(): String? = null
    override fun isAnonymous() = true
    private fun no(): Nothing = throw BackendUnavailable("Online features are off in this build")
    override suspend fun ensureSignedIn(): String = no()
    override suspend fun signInWithGoogle(idToken: String): Profile = no()
    override suspend fun signInWithEmail(email: String, password: String, create: Boolean): Profile = no()
    override suspend fun signOut() = Unit
    override suspend fun deleteAccount() = Unit
    override suspend fun loadProfile(): Profile? = null
    override suspend fun saveProfile(username: String, avatarId: Int, countryCode: String) = Unit
    override suspend fun registerPushToken(token: String) = Unit
    override suspend fun startSession(gameKey: String, mode: String, challengeId: String?, tournamentId: String?): SessionTicket = no()
    override suspend fun submitScore(sessionId: String, score: Int, durationMs: Long, stats: Map<String, Long>, continued: Boolean): SubmitResult = no()
    override suspend fun loadBoard(boardId: String, scope: BoardScope, countryCode: String, friendUids: List<String>, cursor: Any?): BoardPage = no()
    override suspend fun createChallenge(gameKey: String, sessionId: String): Pair<String, String> = no()
    override suspend fun acceptChallenge(challengeId: String): ChallengeInfo = no()
    override suspend fun claimDailyReward(): Pair<Int, Int> = no()
    override suspend fun grantRewardedCoins(adNonce: String): Int = no()
    override suspend fun redeemReferral(code: String) = no()
    override suspend fun verifyPurchase(productId: String, purchaseToken: String): Pair<String, Long> = no()
    override suspend fun loadDailySeed(date: String): Long? = null
    override suspend fun loadTournaments(): List<Tournament> = emptyList()
    override suspend fun loadNotifications(): List<AppNotification> = emptyList()
    override suspend fun markNotificationRead(id: String) = Unit
    override suspend fun loadFriends(): List<Friend> = emptyList()
    override suspend fun sendFriendRequest(username: String) = no()
    override suspend fun respondFriend(friendshipId: String, accept: Boolean) = no()
}
