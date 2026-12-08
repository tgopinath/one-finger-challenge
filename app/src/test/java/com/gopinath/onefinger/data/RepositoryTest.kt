package com.gopinath.onefinger.data

import androidx.test.core.app.ApplicationProvider
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.core.engine.RunResult
import com.gopinath.onefinger.data.local.LocalStore
import com.gopinath.onefinger.data.model.AppNotification
import com.gopinath.onefinger.data.model.BoardPage
import com.gopinath.onefinger.data.model.Friend
import com.gopinath.onefinger.data.model.Profile
import com.gopinath.onefinger.data.model.Tournament
import com.gopinath.onefinger.data.remote.Backend
import com.gopinath.onefinger.data.remote.BackendUnavailable
import com.gopinath.onefinger.data.remote.BoardScope
import com.gopinath.onefinger.data.remote.ChallengeInfo
import com.gopinath.onefinger.data.remote.OfflineBackend
import com.gopinath.onefinger.data.remote.SessionTicket
import com.gopinath.onefinger.data.remote.SubmitResult
import com.gopinath.onefinger.data.repo.AccountRepository
import com.gopinath.onefinger.data.repo.ChallengeLinks
import com.gopinath.onefinger.data.repo.GameRepository
import com.gopinath.onefinger.domain.DailyChallengeRules
import com.gopinath.onefinger.domain.Periods
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Scriptable backend for repository tests. */
private class FakeBackend : Backend {
    var failSubmit = false
    var signedIn: String? = null
    val submissions = ArrayList<String>()
    override val available = true
    override fun currentUid() = signedIn
    override fun isAnonymous() = true
    override suspend fun ensureSignedIn(): String { signedIn = signedIn ?: "anon-1"; return signedIn!! }
    override suspend fun signInWithGoogle(idToken: String): Profile {
        if (idToken != "good") throw IllegalArgumentException("bad token")
        signedIn = "g-1"; return Profile(uid = "g-1", username = "Gee", isGuest = false)
    }
    override suspend fun signInWithEmail(email: String, password: String, create: Boolean): Profile {
        if (password.length < 6) throw IllegalArgumentException("weak password")
        signedIn = "e-1"; return Profile(uid = "e-1", email = email, isGuest = false)
    }
    override suspend fun signOut() { signedIn = null }
    override suspend fun deleteAccount() { signedIn = null }
    override suspend fun loadProfile(): Profile? = signedIn?.let { Profile(uid = it, username = "Server_Name", coins = 77, premium = false, isGuest = it.startsWith("anon")) }
    override suspend fun saveProfile(username: String, avatarId: Int, countryCode: String) = Unit
    override suspend fun registerPushToken(token: String) = Unit
    override suspend fun startSession(gameKey: String, mode: String, challengeId: String?, tournamentId: String?) = SessionTicket("sess-${submissions.size}", 1234L, 0)
    override suspend fun submitScore(sessionId: String, score: Int, durationMs: Long, stats: Map<String, Long>, continued: Boolean): SubmitResult {
        if (failSubmit) throw BackendUnavailable("offline")
        submissions += sessionId
        return SubmitResult(true, score, score, mapOf("alltime" to 7, "daily" to 1), 10, null)
    }
    override suspend fun loadBoard(boardId: String, scope: BoardScope, countryCode: String, friendUids: List<String>, cursor: Any?) = BoardPage(emptyList(), null, null, null, true)
    override suspend fun createChallenge(gameKey: String, sessionId: String) = "srv-ch" to "link"
    override suspend fun acceptChallenge(challengeId: String) = ChallengeInfo(challengeId, "tap_rush", "friend", 555L, 300, "Server Friend")
    override suspend fun claimDailyReward() = 25 to 2
    override suspend fun grantRewardedCoins(adNonce: String) = 25
    override suspend fun redeemReferral(code: String) = Unit
    override suspend fun verifyPurchase(productId: String, purchaseToken: String) = (if (purchaseToken == "valid") "active" else "none") to 0L
    override suspend fun loadDailySeed(date: String): Long? = null
    override suspend fun loadTournaments(): List<Tournament> = emptyList()
    override suspend fun loadNotifications(): List<AppNotification> = emptyList()
    override suspend fun markNotificationRead(id: String) = Unit
    override suspend fun loadFriends(): List<Friend> = emptyList()
    override suspend fun sendFriendRequest(username: String) = Unit
    override suspend fun respondFriend(friendshipId: String, accept: Boolean) = Unit
}

@RunWith(RobolectricTestRunner::class)
class RepositoryTest {
    private lateinit var store: LocalStore
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val online = MutableStateFlow(true)

    @Before fun setUp() {
        store = LocalStore(ApplicationProvider.getApplicationContext(), scope)
        runBlocking { store.update { com.gopinath.onefinger.data.model.LocalState() } }
    }

    private fun result(score: Int, mode: GameMode = GameMode.CLASSIC, continued: Boolean = false) =
        RunResult(GameId.TAP_RUSH, mode, score, 30_000, continued)

    @Test fun offlineBuildSavesPersonalBestsLocally() = runBlocking {
        val repo = GameRepository(store, OfflineBackend(), online)
        val t1 = repo.begin(GameId.TAP_RUSH, GameMode.CLASSIC)
        assertNull(t1.sessionId)
        val s1 = repo.finish(t1, result(500))
        assertFalse(s1.isNewBest) // first run sets the record but isn't an "improvement"
        val s2 = repo.finish(repo.begin(GameId.TAP_RUSH, GameMode.CLASSIC), result(800))
        assertTrue(s2.isNewBest)
        assertEquals(300, s2.improvement)
        val s3 = repo.finish(repo.begin(GameId.TAP_RUSH, GameMode.CLASSIC), result(100))
        assertFalse(s3.isNewBest)
        assertEquals(800, store.current.best("tap_rush", "classic"))
        assertEquals(3, store.current.totalRuns)
        assertEquals(1, store.current.streakDays)
        assertTrue(store.current.achievements.containsKey("FIRST_GAME"))
    }

    @Test fun onlineRunIsSubmittedAndRanked() = runBlocking {
        val backend = FakeBackend()
        val repo = GameRepository(store, backend, online)
        val t = repo.begin(GameId.TAP_RUSH, GameMode.DAILY)
        assertEquals(1234L, t.seed) // server seed wins
        val s = repo.finish(t, result(600, GameMode.DAILY))
        assertTrue(s.submitted)
        assertEquals(7, s.ranks["alltime"])
        assertEquals(10, s.coinsAwarded)
        assertEquals(1, store.current.dailyRanks[Periods.utcToday().toString()])
        assertEquals(7, store.current.bestGlobalRank)
        assertTrue(store.current.achievements.containsKey("DAILY_CHAMPION"))
        assertTrue(store.current.achievements.containsKey("TOP_10"))
    }

    @Test fun failedSubmitIsQueuedAndRetried() = runBlocking {
        val backend = FakeBackend().apply { failSubmit = true }
        val repo = GameRepository(store, backend, online)
        val s = repo.finish(repo.begin(GameId.TAP_RUSH, GameMode.CLASSIC), result(400))
        assertFalse(s.submitted)
        assertEquals(1, store.current.pending.size)
        backend.failSubmit = false
        repo.flushPending()
        assertEquals(0, store.current.pending.size)
        assertEquals(1, backend.submissions.size)
    }

    @Test fun overCapScoreIsNotSubmitted() = runBlocking {
        val backend = FakeBackend()
        val repo = GameRepository(store, backend, online)
        val s = repo.finish(repo.begin(GameId.TAP_RUSH, GameMode.CLASSIC), result(99_999))
        assertFalse(s.submitted)
        assertTrue(backend.submissions.isEmpty())
        assertNotNull(s.note)
    }

    @Test fun offlineDeviceFallsBackToDailySeed() = runBlocking {
        online.value = false
        val repo = GameRepository(store, FakeBackend(), online)
        val t = repo.begin(GameId.TAP_RUSH, GameMode.DAILY)
        assertNull(t.sessionId)
        assertEquals(DailyChallengeRules.forDate(Periods.utcToday()).seed, t.seed)
        online.value = true
    }

    @Test fun friendChallengeUsesChallengerSeed() = runBlocking {
        val repo = GameRepository(store, OfflineBackend(), online)
        val first = repo.finish(repo.begin(GameId.TAP_RUSH, GameMode.CLASSIC), result(321))
        val link = repo.createChallenge(first)
        val parsed = ChallengeLinks.parse(link)!!
        assertEquals(first.record.seed, parsed.seed)
        assertEquals(321, parsed.target)
        val received = repo.receiveChallenge(parsed)
        val t = repo.begin(GameId.TAP_RUSH, GameMode.FRIEND, received)
        assertEquals(first.record.seed, t.seed)
        val s = repo.finish(t, result(400, GameMode.FRIEND))
        assertEquals(400, s.challenge?.myScore)
    }

    @Test fun authLinksGuestAndKeepsLocalProgress() = runBlocking {
        val backend = FakeBackend()
        val account = AccountRepository(store, backend, online)
        account.bootstrap()
        assertEquals(77, store.current.profile.coins) // server-owned coins are pulled
        account.signInWithGoogle("good")
        assertFalse(store.current.profile.isGuest)
        assertTrue(store.current.authChosen)
        assertTrue(runCatching { account.signInWithGoogle("bad") }.isFailure)
        assertTrue(runCatching { account.signInWithEmail("a@b.c", "123", create = true) }.isFailure)
        account.signOut()
        assertTrue(store.current.profile.isGuest)
    }

    @Test fun purchaseValidationIsServerDecided() = runBlocking {
        val account = AccountRepository(store, FakeBackend(), online)
        account.verifyPurchase("ofc_premium", "forged")
        assertFalse(store.current.profile.premium)
        account.verifyPurchase("ofc_premium", "valid")
        assertTrue(store.current.profile.premium)
    }

    @Test fun dailyRewardNeedsAGameTodayAndOnlyOnce() = runBlocking {
        val account = AccountRepository(store, OfflineBackend(), online)
        assertTrue(runCatching { account.claimDailyReward() }.isFailure)
        GameRepository(store, OfflineBackend(), online).let { it.finish(it.begin(GameId.TAP_RUSH, GameMode.CLASSIC), result(10)) }
        val before = store.current.profile.coins
        val (coins, _) = account.claimDailyReward()
        assertEquals(20, coins)
        assertEquals(before + 20, store.current.profile.coins)
        assertTrue(runCatching { account.claimDailyReward() }.isFailure)
    }

    @Test fun rewardedCoinsAreCappedPerDay() = runBlocking {
        val account = AccountRepository(store, OfflineBackend(), online)
        repeat(AccountRepository.MAX_REWARDED_PER_DAY) { account.grantRewardedCoins("n$it") }
        assertTrue(runCatching { account.grantRewardedCoins("extra") }.isFailure)
    }
}
