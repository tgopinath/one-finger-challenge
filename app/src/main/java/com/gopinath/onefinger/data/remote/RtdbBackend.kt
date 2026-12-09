package com.gopinath.onefinger.data.remote

import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.data.model.AppNotification
import com.gopinath.onefinger.data.model.BoardEntry
import com.gopinath.onefinger.data.model.BoardPage
import com.gopinath.onefinger.data.model.Friend
import com.gopinath.onefinger.data.model.Profile
import com.gopinath.onefinger.data.model.Tournament
import com.gopinath.onefinger.domain.Periods
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseReference
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ServerValue
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.util.UUID

/**
 * Free-tier backend (no Cloud Functions): Firebase Auth + the shared gopinath-apps Realtime
 * Database, under `oneFinger/`. Security rules (backend-rtdb/build_rules.py) are the guard:
 * players write only their own entries, entries only go up, carry the server time and stay under
 * the per-game score cap. Coins, rewards and purchases can't be verified without a server, so
 * [serverAuthoritative] is false and the app keeps them on the device.
 */
class RtdbBackend : Backend {
    private val auth = FirebaseAuth.getInstance()
    private val root: DatabaseReference = FirebaseDatabase.getInstance(URL).reference.child("oneFinger")
    private val submitted = HashSet<String>()

    override val available = true
    override val serverAuthoritative = false
    override fun currentUid(): String? = auth.currentUser?.uid
    override fun isAnonymous(): Boolean = auth.currentUser?.isAnonymous ?: true

    private fun me(): String = auth.currentUser?.uid ?: throw BackendUnavailable("Not signed in")

    private suspend fun <T> net(block: suspend () -> T): T = try {
        withTimeout(TIMEOUT_MS) { block() }
    } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
        throw BackendUnavailable("The server took too long to answer")
    }

    // ---- Auth (same flow as the Functions backend: guests are linked, never lost) ----

    override suspend fun ensureSignedIn(): String {
        auth.currentUser?.let { return it.uid }
        return net { auth.signInAnonymously().await() }.user?.uid ?: throw BackendUnavailable("Could not start a guest session")
    }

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
        val uid = me()
        val boards = net { root.child("userBoards").child(uid).get().await() }.children.mapNotNull { it.key }
        val updates = HashMap<String, Any?>()
        boards.forEach { updates["boards/$it/$uid"] = null }
        updates["profiles/$uid"] = null
        updates["userBoards/$uid"] = null
        updates["friends/$uid"] = null
        net { root.updateChildren(updates).await() }
        auth.currentUser?.delete()?.await()
        auth.signOut()
    }

    // ---- Profile ----

    override suspend fun loadProfile(): Profile? {
        val u = auth.currentUser ?: return null
        val s = net { root.child("profiles").child(u.uid).get().await() }
        if (!s.exists()) return null
        return Profile(
            uid = u.uid,
            username = s.child("username").getValue(String::class.java).orEmpty(),
            avatarId = s.child("avatarId").getValue(Long::class.java)?.toInt() ?: 0,
            countryCode = s.child("countryCode").getValue(String::class.java).orEmpty(),
            email = u.email,
            isGuest = u.isAnonymous,
        )
    }

    override suspend fun saveProfile(username: String, avatarId: Int, countryCode: String) {
        val uid = me()
        net {
            root.child("profiles").child(uid).setValue(
                mapOf("username" to username, "usernameLower" to username.lowercase(), "avatarId" to avatarId, "countryCode" to countryCode.uppercase()),
            ).await()
        }
    }

    override suspend fun registerPushToken(token: String) = Unit

    // ---- Runs ----

    /** Sessions are client-side here; the id encodes game and mode so queued runs can be retried later. */
    override suspend fun startSession(gameKey: String, mode: String, challengeId: String?, tournamentId: String?): SessionTicket {
        me()
        return SessionTicket("rt|$gameKey|$mode|${UUID.randomUUID()}", 0L, System.currentTimeMillis())
    }

    override suspend fun submitScore(sessionId: String, score: Int, durationMs: Long, stats: Map<String, Long>, continued: Boolean): SubmitResult {
        val parts = sessionId.split('|')
        if (parts.size != 4 || parts[0] != "rt") throw BackendError("invalid-argument", "Unknown session")
        val game = GameId.fromKey(parts[1]) ?: throw BackendError("invalid-argument", "Unknown game")
        val mode = GameMode.fromKey(parts[2]) ?: throw BackendError("invalid-argument", "Unknown mode")
        if (!submitted.add(sessionId)) return SubmitResult(false, score, null, emptyMap(), 0, "duplicate")
        if (continued || !mode.ranked) return SubmitResult(false, score, null, emptyMap(), 0, if (continued) "continued_run" else "unranked_mode")

        val uid = me()
        val profile = loadProfile()
        val today = Periods.utcToday()
        val boards = Periods.Period.entries.associateWith { Periods.boardId(game, mode, it, today) }
        val existing = boards.mapValues { (_, id) -> net { root.child("boards").child(id).child(uid).child("score").get().await() }.getValue(Long::class.java)?.toInt() }
        val updates = HashMap<String, Any?>()
        for ((period, id) in boards) {
            val prev = existing[period]
            if (prev == null || score > prev) {
                updates["boards/$id/$uid"] = mapOf(
                    "score" to score,
                    "durationMs" to durationMs,
                    "achievedAt" to ServerValue.TIMESTAMP,
                    "username" to (profile?.username?.takeIf { it.isNotBlank() } ?: "Player"),
                    "avatarId" to (profile?.avatarId ?: 0),
                    "countryCode" to (profile?.countryCode ?: ""),
                )
                updates["userBoards/$uid/$id"] = true
            }
        }
        if (updates.isNotEmpty()) {
            try {
                net { root.updateChildren(updates).await() }
            } catch (e: com.google.firebase.database.DatabaseException) {
                return SubmitResult(false, score, null, emptyMap(), 0, "rejected_by_rules")
            } catch (e: BackendUnavailable) {
                submitted.remove(sessionId)
                throw e
            } catch (e: Exception) {
                // Permission denied = the rules rejected it (over the cap, bad board, etc.).
                if (e.message?.contains("ermission", ignoreCase = true) == true) return SubmitResult(false, score, null, emptyMap(), 0, "rejected_by_rules")
                submitted.remove(sessionId)
                throw e
            }
        }
        val ranks = HashMap<String, Int>()
        for ((period, id) in boards) {
            val best = maxOf(score, existing[period] ?: 0)
            ranks[period.key] = rankOf(id, best)
        }
        return SubmitResult(true, score, maxOf(score, existing[Periods.Period.ALL_TIME] ?: 0), ranks, 0, null)
    }

    /** 1 + number of players with a strictly higher score. Fine at hobby scale; the Functions backend uses aggregation. */
    private suspend fun rankOf(boardId: String, score: Int): Int {
        val higher = net { root.child("boards").child(boardId).orderByChild("score").startAfter(score.toDouble()).get().await() }
        return higher.childrenCount.toInt() + 1
    }

    // ---- Boards ----

    private data class Cursor(val score: Double, val key: String, val offset: Int)

    private fun entry(s: DataSnapshot, rank: Int, me: String?) = BoardEntry(
        rank = rank,
        uid = s.key.orEmpty(),
        username = s.child("username").getValue(String::class.java) ?: "Player",
        avatarId = s.child("avatarId").getValue(Long::class.java)?.toInt() ?: 0,
        countryCode = s.child("countryCode").getValue(String::class.java).orEmpty(),
        score = s.child("score").getValue(Long::class.java)?.toInt() ?: 0,
        isMe = s.key == me,
    )

    private fun DataSnapshot.score() = child("score").getValue(Long::class.java) ?: 0L
    private fun DataSnapshot.at() = child("achievedAt").getValue(Long::class.java) ?: 0L

    override suspend fun loadBoard(boardId: String, scope: BoardScope, countryCode: String, friendUids: List<String>, cursor: Any?): BoardPage {
        val me = auth.currentUser?.uid
        val board = root.child("boards").child(boardId)
        val mine = me?.let { net { board.child(it).get().await() } }?.takeIf { it.exists() }
        val myScore = mine?.score()?.toInt()
        val order = compareByDescending<DataSnapshot> { it.score() }.thenBy { it.at() }

        when (scope) {
            BoardScope.Friends -> {
                val uids = (friendUids + listOfNotNull(me)).distinct()
                val rows = uids.mapNotNull { net { board.child(it).get().await() }.takeIf { s -> s.exists() } }
                    .sortedWith(order).mapIndexed { i, s -> entry(s, i + 1, me) }
                return BoardPage(rows, rows.firstOrNull { it.isMe }?.rank, myScore, null, true)
            }
            BoardScope.Country -> {
                if (countryCode.isBlank()) return BoardPage(emptyList(), null, myScore, null, true)
                val all = net { board.orderByChild("countryCode").equalTo(countryCode).get().await() }.children.sortedWith(order)
                val rows = all.take(PAGE * 4).mapIndexed { i, s -> entry(s, i + 1, me) }
                val rank = all.indexOfFirst { it.key == me }.takeIf { it >= 0 }?.plus(1)
                return BoardPage(rows, rank, myScore, null, true)
            }
            BoardScope.Global -> {
                val c = cursor as? Cursor
                var q = board.orderByChild("score")
                if (c != null) q = q.endBefore(c.score, c.key)
                val snap = net { q.limitToLast(PAGE).get().await() }
                val page = snap.children.toList().sortedWith(order)
                val offset = c?.offset ?: 0
                val rows = page.mapIndexed { i, s -> entry(s, offset + i + 1, me) }
                val last = page.lastOrNull()
                val next = if (page.size == PAGE && last != null) Cursor(last.score().toDouble(), last.key.orEmpty(), offset + PAGE) else null
                val rank = myScore?.let { rankOf(boardId, it) }
                return BoardPage(rows, rank, myScore, next, true)
            }
        }
    }

    // ---- Things that need a server: honestly unavailable in free mode ----

    private fun needsServer(): Nothing = throw BackendUnavailable("This needs the server, which isn't on in the free setup")
    override suspend fun createChallenge(gameKey: String, sessionId: String): Pair<String, String> = needsServer()
    override suspend fun acceptChallenge(challengeId: String): ChallengeInfo = needsServer()
    override suspend fun claimDailyReward(): Pair<Int, Int> = needsServer()
    override suspend fun grantRewardedCoins(adNonce: String): Int = needsServer()
    override suspend fun redeemReferral(code: String) = needsServer()
    override suspend fun verifyPurchase(productId: String, purchaseToken: String): Pair<String, Long> =
        throw BackendUnavailable("Purchases can't be verified in the free setup, so Premium isn't on sale yet")

    override suspend fun loadDailySeed(date: String): Long? = null

    override suspend fun loadTournaments(): List<Tournament> {
        if (auth.currentUser == null) return emptyList()
        val now = System.currentTimeMillis()
        return net { root.child("tournaments").get().await() }.children.mapNotNull { s ->
            val end = s.child("endAt").getValue(Long::class.java) ?: return@mapNotNull null
            if (end < now) return@mapNotNull null
            Tournament(
                id = s.key ?: return@mapNotNull null,
                title = s.child("title").getValue(String::class.java) ?: return@mapNotNull null,
                game = s.child("gameId").getValue(String::class.java) ?: return@mapNotNull null,
                mode = s.child("mode").getValue(String::class.java) ?: "tournament",
                seed = s.child("seed").getValue(Long::class.java) ?: 0,
                startAt = s.child("startAt").getValue(Long::class.java) ?: 0,
                endAt = end,
                entryRule = s.child("entryRule").getValue(String::class.java).orEmpty(),
                rewards = s.child("rewards").children.mapNotNull { it.getValue(String::class.java) },
            )
        }.sortedBy { it.endAt }
    }

    override suspend fun loadNotifications(): List<AppNotification> = emptyList()
    override suspend fun markNotificationRead(id: String) = Unit

    // ---- Friends: friends/{me}/{other} = {status, incoming}; the friendship id is the other uid ----

    override suspend fun loadFriends(): List<Friend> {
        val uid = auth.currentUser?.uid ?: return emptyList()
        return net { root.child("friends").child(uid).get().await() }.children.mapNotNull { f ->
            val other = f.key ?: return@mapNotNull null
            val p = net { root.child("profiles").child(other).get().await() }
            val pending = f.child("status").getValue(String::class.java) != "accepted"
            Friend(
                uid = other,
                username = p.child("username").getValue(String::class.java) ?: "Player",
                avatarId = p.child("avatarId").getValue(Long::class.java)?.toInt() ?: 0,
                countryCode = p.child("countryCode").getValue(String::class.java).orEmpty(),
                friendshipId = other,
                pending = pending,
                incoming = pending && f.child("incoming").getValue(Boolean::class.java) == true,
            )
        }
    }

    override suspend fun sendFriendRequest(username: String) {
        val uid = me()
        val found = net { root.child("profiles").orderByChild("usernameLower").equalTo(username.trim().lowercase()).limitToFirst(1).get().await() }
            .children.firstOrNull()?.key ?: throw BackendError("not-found", "No player called $username")
        if (found == uid) throw BackendError("invalid-argument", "That's you!")
        net {
            root.updateChildren(
                mapOf(
                    "friends/$uid/$found" to mapOf("status" to "pending", "incoming" to false),
                    "friends/$found/$uid" to mapOf("status" to "pending", "incoming" to true),
                ),
            ).await()
        }
    }

    override suspend fun respondFriend(friendshipId: String, accept: Boolean) {
        val uid = me()
        val other = friendshipId
        net {
            if (accept) {
                root.updateChildren(
                    mapOf(
                        "friends/$uid/$other" to mapOf("status" to "accepted", "incoming" to true),
                        "friends/$other/$uid" to mapOf("status" to "accepted", "incoming" to false),
                    ),
                ).await()
            } else {
                root.updateChildren(mapOf("friends/$uid/$other" to null, "friends/$other/$uid" to null)).await()
            }
        }
    }

    companion object {
        const val URL = "https://gopinath-apps-default-rtdb.asia-southeast1.firebasedatabase.app"
        const val PAGE = 50
        const val TIMEOUT_MS = 8_000L
    }
}
