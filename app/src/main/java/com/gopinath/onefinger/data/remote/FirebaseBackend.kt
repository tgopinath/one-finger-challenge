package com.gopinath.onefinger.data.remote

import com.gopinath.onefinger.BuildConfig
import com.gopinath.onefinger.data.model.AppNotification
import com.gopinath.onefinger.data.model.BoardEntry
import com.gopinath.onefinger.data.model.BoardPage
import com.gopinath.onefinger.data.model.Friend
import com.gopinath.onefinger.data.model.Profile
import com.gopinath.onefinger.data.model.Tournament
import com.google.firebase.Timestamp
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.functions.FirebaseFunctions
import com.google.firebase.functions.FirebaseFunctionsException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout

/** Firebase implementation. Official scores and boards are only ever written by Cloud Functions. */
class FirebaseBackend : Backend {
    private val auth = FirebaseAuth.getInstance()
    private val db = FirebaseFirestore.getInstance()
    private val functions = FirebaseFunctions.getInstance(BuildConfig.FUNCTIONS_REGION)

    override val available = true
    override fun currentUid(): String? = auth.currentUser?.uid
    override fun isAnonymous(): Boolean = auth.currentUser?.isAnonymous ?: true

    private suspend fun call(name: String, data: Map<String, Any?> = emptyMap()): Map<*, *> {
        try {
            val res = withTimeout(TIMEOUT_MS) { functions.getHttpsCallable(name).call(data).await() }
            return res.getData() as? Map<*, *> ?: emptyMap<String, Any>()
        } catch (e: FirebaseFunctionsException) {
            throw BackendError(e.code.name.lowercase().replace('_', '-'), e.message ?: e.code.name)
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw BackendUnavailable("The server took too long to answer")
        }
    }

    override suspend fun ensureSignedIn(): String {
        auth.currentUser?.let { return it.uid }
        return auth.signInAnonymously().await().user?.uid ?: throw BackendUnavailable("Could not start a guest session")
    }

    /** Links the guest account so its progress is kept; falls back to a plain sign-in on collision. */
    override suspend fun signInWithGoogle(idToken: String): Profile {
        val cred = GoogleAuthProvider.getCredential(idToken, null)
        val user = auth.currentUser
        val result = if (user != null && user.isAnonymous) {
            try { user.linkWithCredential(cred).await() } catch (_: FirebaseAuthUserCollisionException) { auth.signInWithCredential(cred).await() }
        } else auth.signInWithCredential(cred).await()
        val u = result.user ?: throw BackendUnavailable("Google sign-in failed")
        return loadProfile() ?: Profile(uid = u.uid, username = u.displayName?.filter { it.isLetterOrDigit() }?.take(16).orEmpty(), email = u.email, isGuest = false)
    }

    override suspend fun signInWithEmail(email: String, password: String, create: Boolean): Profile {
        val user = auth.currentUser
        val result = if (create) {
            if (user != null && user.isAnonymous) user.linkWithCredential(EmailAuthProvider.getCredential(email, password)).await()
            else auth.createUserWithEmailAndPassword(email, password).await()
        } else auth.signInWithEmailAndPassword(email, password).await()
        val u = result.user ?: throw BackendUnavailable("Email sign-in failed")
        return loadProfile() ?: Profile(uid = u.uid, email = u.email, isGuest = false)
    }

    override suspend fun signOut() = auth.signOut()

    override suspend fun deleteAccount() {
        call("deleteAccount")
        auth.signOut()
    }

    override suspend fun loadProfile(): Profile? {
        val u = auth.currentUser ?: return null
        val snap = db.collection("users").document(u.uid).get().await()
        if (!snap.exists()) return null
        return Profile(
            uid = u.uid,
            username = snap.getString("username").orEmpty(),
            avatarId = snap.getLong("avatarId")?.toInt() ?: 0,
            countryCode = snap.getString("countryCode").orEmpty(),
            email = u.email,
            isGuest = u.isAnonymous,
            coins = snap.getLong("totalCoins")?.toInt() ?: 0,
            premium = snap.getString("premiumStatus") == "active" || snap.getString("premiumStatus") == "grace",
            premiumUntil = snap.getTimestamp("premiumUntil")?.toDate()?.time ?: 0,
            createdAt = snap.getTimestamp("createdAt")?.toDate()?.time ?: 0,
            referralCode = snap.getString("referralCode").orEmpty(),
        )
    }

    override suspend fun saveProfile(username: String, avatarId: Int, countryCode: String) {
        val u = auth.currentUser ?: return
        val ref = db.collection("users").document(u.uid)
        val exists = ref.get().await().exists()
        val data = mutableMapOf<String, Any?>(
            "username" to username,
            "usernameLower" to username.lowercase(),
            "avatarId" to avatarId,
            "countryCode" to countryCode,
        )
        if (!exists) {
            data["uid"] = u.uid
            data["createdAt"] = FieldValue.serverTimestamp()
            data["email"] = u.email
        }
        ref.set(data, SetOptions.merge()).await()
    }

    override suspend fun registerPushToken(token: String) {
        val u = auth.currentUser ?: return
        runCatching { db.collection("users").document(u.uid).update("fcmToken", token).await() }
    }

    override suspend fun startSession(gameKey: String, mode: String, challengeId: String?, tournamentId: String?): SessionTicket {
        val r = call("startSession", mapOf("gameId" to gameKey, "mode" to mode, "challengeId" to challengeId, "tournamentId" to tournamentId))
        return SessionTicket(r["sessionId"] as String, (r["seed"] as Number).toLong(), (r["serverStartMs"] as? Number)?.toLong() ?: 0)
    }

    override suspend fun submitScore(sessionId: String, score: Int, durationMs: Long, stats: Map<String, Long>, continued: Boolean): SubmitResult {
        val r = call("submitScore", mapOf("sessionId" to sessionId, "score" to score, "durationMs" to durationMs, "stats" to stats, "continued" to continued))
        @Suppress("UNCHECKED_CAST")
        val ranks = (r["ranks"] as? Map<String, Any?>).orEmpty().mapNotNull { (k, v) -> (v as? Number)?.let { k to it.toInt() } }.toMap()
        return SubmitResult(
            accepted = r["accepted"] as? Boolean ?: false,
            validatedScore = (r["validatedScore"] as? Number)?.toInt() ?: 0,
            personalBest = (r["personalBest"] as? Number)?.toInt(),
            ranks = ranks,
            coinsAwarded = (r["coinsAwarded"] as? Number)?.toInt() ?: 0,
            rejectReason = r["rejectReason"] as? String,
        )
    }

    private data class Cursor(val last: DocumentSnapshot, val offset: Int)

    override suspend fun loadBoard(boardId: String, scope: BoardScope, countryCode: String, friendUids: List<String>, cursor: Any?): BoardPage {
        val me = auth.currentUser?.uid
        val entries = db.collection("leaderboards").document(boardId).collection("entries")
        fun row(d: DocumentSnapshot, rank: Int) = BoardEntry(
            rank = rank,
            uid = d.getString("uid") ?: d.id,
            username = d.getString("username") ?: "Player",
            avatarId = d.getLong("avatarId")?.toInt() ?: 0,
            countryCode = d.getString("countryCode").orEmpty(),
            score = d.getLong("score")?.toInt() ?: 0,
            isMe = d.id == me,
        )
        val myDoc = me?.let { entries.document(it).get().await() }
        val myScore = myDoc?.takeIf { it.exists() }?.getLong("score")?.toInt()

        if (scope == BoardScope.Friends) {
            val uids = (friendUids + listOfNotNull(me)).distinct()
            val docs = uids.chunked(30).flatMap { chunk -> entries.whereIn("uid", chunk).get().await().documents }
            val sorted = docs.sortedWith(compareByDescending<DocumentSnapshot> { it.getLong("score") ?: 0 }.thenBy { it.getTimestamp("achievedAt")?.seconds ?: 0 })
            val rows = sorted.mapIndexed { i, d -> row(d, i + 1) }
            return BoardPage(rows, rows.firstOrNull { it.isMe }?.rank, myScore, null, true)
        }

        var q: Query = entries
        if (scope == BoardScope.Country) q = q.whereEqualTo("countryCode", countryCode)
        q = q.orderBy("score", Query.Direction.DESCENDING).orderBy("achievedAt", Query.Direction.ASCENDING).limit(PAGE.toLong())
        val c = cursor as? Cursor
        if (c != null) q = q.startAfter(c.last)
        val snap = q.get().await()
        val offset = c?.offset ?: 0
        val rows = snap.documents.mapIndexed { i, d -> row(d, offset + i + 1) }
        val myRank = if (myScore != null) {
            var rq: Query = entries.whereGreaterThan("score", myScore)
            if (scope == BoardScope.Country) rq = entries.whereEqualTo("countryCode", countryCode).whereGreaterThan("score", myScore)
            (rq.count().get(AggregateSource.SERVER).await().count + 1).toInt()
        } else null
        val next = if (snap.size() == PAGE) Cursor(snap.documents.last(), offset + PAGE) else null
        return BoardPage(rows, myRank, myScore, next, true)
    }

    override suspend fun createChallenge(gameKey: String, sessionId: String): Pair<String, String> {
        val r = call("createChallenge", mapOf("gameId" to gameKey, "sessionId" to sessionId))
        return (r["challengeId"] as String) to (r["link"] as? String ?: "https://${BuildConfig.LINK_HOST}/c/${r["challengeId"]}")
    }

    override suspend fun acceptChallenge(challengeId: String): ChallengeInfo {
        val r = call("acceptChallenge", mapOf("challengeId" to challengeId))
        return ChallengeInfo(challengeId, r["gameId"] as String, r["mode"] as? String ?: "friend", (r["seed"] as Number).toLong(), (r["targetScore"] as Number).toInt(), r["creatorName"] as? String ?: "A friend")
    }

    override suspend fun claimDailyReward(): Pair<Int, Int> {
        val r = call("claimDailyReward")
        return ((r["coins"] as Number).toInt()) to ((r["streakDays"] as Number).toInt())
    }

    override suspend fun grantRewardedCoins(adNonce: String): Int = (call("grantRewardedCoins", mapOf("adNonce" to adNonce))["coins"] as Number).toInt()

    override suspend fun redeemReferral(code: String) { call("redeemReferral", mapOf("code" to code)) }

    override suspend fun verifyPurchase(productId: String, purchaseToken: String): Pair<String, Long> {
        val r = call("verifyPurchase", mapOf("productId" to productId, "purchaseToken" to purchaseToken))
        return (r["premiumStatus"] as? String ?: "none") to ((r["premiumUntil"] as? Number)?.toLong() ?: 0)
    }

    override suspend fun loadDailySeed(date: String): Long? =
        runCatching { db.collection("daily_challenges").document(date).get().await().getLong("seed") }.getOrNull()

    override suspend fun loadTournaments(): List<Tournament> {
        val snap = db.collection("tournaments").whereGreaterThan("endAt", Timestamp.now()).orderBy("endAt").limit(10).get().await()
        return snap.documents.mapNotNull { d ->
            Tournament(
                id = d.id,
                title = d.getString("title") ?: return@mapNotNull null,
                game = d.getString("gameId") ?: return@mapNotNull null,
                mode = d.getString("mode") ?: "tournament",
                seed = d.getLong("seed") ?: 0,
                startAt = d.getTimestamp("startAt")?.toDate()?.time ?: 0,
                endAt = d.getTimestamp("endAt")?.toDate()?.time ?: 0,
                entryRule = d.getString("entryRule").orEmpty(),
                rewards = (d.get("rewards") as? List<*>).orEmpty().mapNotNull { r ->
                    val m = r as? Map<*, *> ?: return@mapNotNull r?.toString()
                    val from = (m["rankFrom"] as? Number)?.toInt() ?: return@mapNotNull null
                    val to = (m["rankTo"] as? Number)?.toInt() ?: from
                    val coins = (m["coins"] as? Number)?.toInt() ?: 0
                    (if (from == to) "#$from" else "#$from–$to") + ": $coins coins"
                },
            )
        }
    }

    override suspend fun loadNotifications(): List<AppNotification> {
        val me = auth.currentUser?.uid ?: return emptyList()
        val snap = db.collection("notifications").whereEqualTo("uid", me).orderBy("createdAt", Query.Direction.DESCENDING).limit(50).get().await()
        return snap.documents.map { d ->
            AppNotification(d.id, d.getString("title").orEmpty(), d.getString("message").orEmpty(), d.getString("type").orEmpty(), d.getBoolean("read") ?: false, d.getTimestamp("createdAt")?.toDate()?.time ?: 0)
        }
    }

    override suspend fun markNotificationRead(id: String) {
        db.collection("notifications").document(id).update("read", true).await()
    }

    override suspend fun loadFriends(): List<Friend> {
        val me = auth.currentUser?.uid ?: return emptyList()
        val snap = db.collection("friendships").whereArrayContains("participants", me).get().await()
        return snap.documents.mapNotNull { d ->
            val status = d.getString("status") ?: return@mapNotNull null
            if (status == "declined") return@mapNotNull null
            val sender = d.getString("senderUid") ?: return@mapNotNull null
            val other = if (sender == me) d.getString("receiverUid") ?: return@mapNotNull null else sender
            val u = db.collection("profiles").document(other).get().await()
            Friend(other, u.getString("username") ?: "Player", u.getLong("avatarId")?.toInt() ?: 0, u.getString("countryCode").orEmpty(), d.id, status == "pending", status == "pending" && sender != me)
        }
    }

    override suspend fun sendFriendRequest(username: String) {
        val me = auth.currentUser?.uid ?: throw BackendUnavailable()
        val found = db.collection("profiles").whereEqualTo("usernameLower", username.trim().lowercase()).limit(1).get().await().documents.firstOrNull()
            ?: throw BackendError("not-found", "No player called $username")
        if (found.id == me) throw BackendError("invalid-argument", "That's you!")
        db.collection("friendships").add(
            mapOf("senderUid" to me, "receiverUid" to found.id, "status" to "pending", "participants" to listOf(me, found.id), "createdAt" to FieldValue.serverTimestamp()),
        ).await()
    }

    override suspend fun respondFriend(friendshipId: String, accept: Boolean) {
        db.collection("friendships").document(friendshipId).update("status", if (accept) "accepted" else "declined").await()
    }

    companion object {
        const val PAGE = 50
        const val TIMEOUT_MS = 8_000L
    }
}
