package com.gopinath.onefinger.data.repo

import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.data.local.LocalStore
import com.gopinath.onefinger.data.model.AppNotification
import com.gopinath.onefinger.data.model.BoardEntry
import com.gopinath.onefinger.data.model.BoardPage
import com.gopinath.onefinger.data.model.Friend
import com.gopinath.onefinger.data.model.Profile
import com.gopinath.onefinger.data.model.Settings
import com.gopinath.onefinger.data.model.Tournament
import com.gopinath.onefinger.data.remote.Backend
import com.gopinath.onefinger.data.remote.BackendUnavailable
import com.gopinath.onefinger.data.remote.BoardScope
import com.gopinath.onefinger.domain.Periods
import com.gopinath.onefinger.domain.Ranking
import com.gopinath.onefinger.domain.Streak
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlin.random.Random

/** Profile, auth, settings, rewards and purchases. */
class AccountRepository(
    private val store: LocalStore,
    private val backend: Backend,
    private val online: StateFlow<Boolean>,
) {
    val state get() = store.state
    val onlineAvailable: Boolean get() = backend.available

    /** Creates the local guest profile on first launch and syncs it with the server when possible. */
    suspend fun bootstrap() {
        if (store.current.profile.uid.isBlank()) {
            store.update {
                it.copy(
                    profile = it.profile.copy(
                        uid = "local-" + java.util.UUID.randomUUID().toString().take(8),
                        username = randomName(),
                        avatarId = Random.nextInt(0, AVATARS),
                        countryCode = Locale.getDefault().country.takeIf { c -> c.length == 2 }?.uppercase().orEmpty(),
                        createdAt = System.currentTimeMillis(),
                    ),
                )
            }
        }
        sync()
    }

    /** Pull server-owned fields (coins, premium) and push the editable profile. */
    suspend fun sync() {
        if (!backend.available || !online.value) return
        runCatching {
            backend.ensureSignedIn()
            val remote = backend.loadProfile()
            val local = store.current.profile
            if (remote == null || remote.username.isBlank()) {
                backend.saveProfile(local.username, local.avatarId, local.countryCode)
            }
            val fresh = backend.loadProfile() ?: return
            store.update {
                it.copy(profile = it.profile.copy(
                    uid = fresh.uid,
                    username = fresh.username.ifBlank { it.profile.username },
                    avatarId = fresh.avatarId,
                    countryCode = fresh.countryCode.ifBlank { it.profile.countryCode },
                    email = fresh.email,
                    isGuest = fresh.isGuest,
                    coins = fresh.coins,
                    premium = fresh.premium,
                    premiumUntil = fresh.premiumUntil,
                    referralCode = fresh.referralCode,
                ))
            }
        }
    }

    suspend fun markOnboarded() = store.update { it.copy(onboarded = true) }
    suspend fun continueAsGuest() {
        store.update { it.copy(authChosen = true) }
        sync()
    }

    suspend fun signInWithGoogle(idToken: String) {
        val p = backend.signInWithGoogle(idToken)
        store.update { it.copy(authChosen = true, profile = it.profile.copy(uid = p.uid, email = p.email, isGuest = false, username = p.username.ifBlank { it.profile.username })) }
        sync()
    }

    suspend fun signInWithEmail(email: String, password: String, create: Boolean) {
        val p = backend.signInWithEmail(email, password, create)
        store.update { it.copy(authChosen = true, profile = it.profile.copy(uid = p.uid, email = p.email, isGuest = false)) }
        sync()
    }

    suspend fun updateProfile(username: String, avatarId: Int, countryCode: String) {
        require(username.matches(USERNAME)) { "3–16 letters, numbers or _" }
        store.update { it.copy(profile = it.profile.copy(username = username, avatarId = avatarId, countryCode = countryCode)) }
        if (backend.available && online.value) runCatching { backend.saveProfile(username, avatarId, countryCode) }
    }

    suspend fun updateSettings(transform: (Settings) -> Settings) = store.update { it.copy(settings = transform(it.settings)) }

    suspend fun signOut() {
        backend.signOut()
        // Keep local progress on the device; the next launch starts a fresh guest session.
        store.update { it.copy(authChosen = false, profile = it.profile.copy(isGuest = true, email = null)) }
    }

    suspend fun deleteAccount() {
        if (backend.available) backend.deleteAccount()
        store.update { com.gopinath.onefinger.data.model.LocalState(onboarded = true) }
    }

    /** Daily reward: server-validated when online; a local cosmetic reward in local-mode builds. */
    suspend fun claimDailyReward(): Pair<Int, Int> {
        val today = Periods.utcToday().toString()
        val s = store.current
        if (s.lastRewardClaimDay == today) throw IllegalStateException("Already claimed today")
        if (s.runs.none { Instant.ofEpochMilli(it.at).atZone(ZoneOffset.UTC).toLocalDate().toString() == today }) {
            throw IllegalStateException("Play one game today to unlock the reward")
        }
        val (coins, streak) = if (backend.available) {
            if (!online.value) throw BackendUnavailable("Connect to the internet to claim")
            backend.claimDailyReward()
        } else Streak.rewardFor(s.streakDays) to s.streakDays
        store.update { it.copy(lastRewardClaimDay = today, profile = it.profile.copy(coins = it.profile.coins + coins)) }
        return coins to streak
    }

    suspend fun grantRewardedCoins(nonce: String): Int {
        val today = Periods.utcToday().toString()
        val ads = store.current.ads
        val used = if (ads.rewardedDay == today) ads.rewardedToday else 0
        if (used >= MAX_REWARDED_PER_DAY) throw IllegalStateException("Daily ad reward limit reached")
        val coins = if (backend.available && online.value) backend.grantRewardedCoins(nonce) else REWARDED_COINS
        store.update { it.copy(ads = it.ads.copy(rewardedDay = today, rewardedToday = used + 1), profile = it.profile.copy(coins = it.profile.coins + coins)) }
        return coins
    }

    /** Cosmetic shop: themes cost coins and never affect gameplay. */
    suspend fun buyTheme(theme: String, price: Int) {
        val s = store.current
        if (theme in s.ownedThemes) return
        if (s.profile.coins < price) throw IllegalStateException("Not enough coins")
        store.update { it.copy(ownedThemes = it.ownedThemes + theme, profile = it.profile.copy(coins = it.profile.coins - price)) }
    }

    suspend fun setPremium(status: String, until: Long) {
        store.update { it.copy(profile = it.profile.copy(premium = status == "active" || status == "grace", premiumUntil = until)) }
    }

    suspend fun verifyPurchase(productId: String, token: String) {
        val (status, until) = backend.verifyPurchase(productId, token)
        setPremium(status, until)
    }

    suspend fun redeemReferral(code: String) {
        backend.redeemReferral(code)
        store.update { it.copy(referredBy = code) }
    }

    suspend fun notifications(): List<AppNotification> = runCatching { backend.loadNotifications() }.getOrDefault(emptyList())
    suspend fun markRead(id: String) = runCatching { backend.markNotificationRead(id) }
    suspend fun tournaments(): List<Tournament> = runCatching { backend.loadTournaments() }.getOrDefault(emptyList())
    suspend fun friends(): List<Friend> = runCatching { backend.loadFriends() }.getOrDefault(emptyList())
    suspend fun addFriend(username: String) = backend.sendFriendRequest(username)
    suspend fun respondFriend(id: String, accept: Boolean) = backend.respondFriend(id, accept)
    suspend fun registerPushToken(token: String) = runCatching { backend.registerPushToken(token) }

    companion object {
        const val AVATARS = 24
        const val MAX_REWARDED_PER_DAY = 10
        const val REWARDED_COINS = 25
        val USERNAME = Regex("[A-Za-z0-9_]{3,16}")
        private val ADJ = listOf("Swift", "Neon", "Lucky", "Rapid", "Quiet", "Brave", "Pixel", "Turbo", "Cosmic", "Clever", "Sharp", "Lunar")
        private val NOUN = listOf("Tap", "Fox", "Comet", "Falcon", "Ninja", "Spark", "Tiger", "Pulse", "Rocket", "Otter", "Volt", "Echo")
        fun randomName() = ADJ.random() + NOUN.random() + Random.nextInt(10, 99)
    }
}

/** Leaderboards: server boards when online, the player's own runs otherwise. */
class LeaderboardRepository(
    private val store: LocalStore,
    private val backend: Backend,
    private val online: StateFlow<Boolean>,
) {
    private val friendUids = MutableStateFlow<List<String>>(emptyList())

    suspend fun refreshFriends() {
        friendUids.value = runCatching { backend.loadFriends().filter { !it.pending }.map { it.uid } }.getOrDefault(emptyList())
    }

    suspend fun load(game: GameId, mode: GameMode, period: Periods.Period, scope: BoardScope, cursor: Any?): BoardPage {
        val boardId = Periods.boardId(game, mode, period, Periods.utcToday())
        if (backend.available && online.value) {
            val page = runCatching {
                backend.ensureSignedIn()
                if (scope == BoardScope.Friends && friendUids.value.isEmpty()) refreshFriends()
                backend.loadBoard(boardId, scope, store.current.profile.countryCode, friendUids.value, cursor)
            }.getOrNull()
            if (page != null) return page
        }
        return localPage(game, mode, period)
    }

    /** The player's own best for this board period, so the screen is useful offline too. */
    fun localPage(game: GameId, mode: GameMode, period: Periods.Period): BoardPage {
        val s = store.current
        val today = Periods.utcToday()
        val key = Periods.key(period, today)
        val runs = s.runs.filter { it.game == game.key && it.mode == mode.key && !it.continued }
            .filter { Periods.key(period, Instant.ofEpochMilli(it.at).atZone(ZoneOffset.UTC).toLocalDate()) == key }
        val ranked = Ranking.rank(runs.map { Ranking.Entry(s.profile.uid, s.profile.username, it.score, it.at, s.profile.countryCode) })
        val rows = ranked.map { (rank, e) -> BoardEntry(rank, e.uid, e.name, s.profile.avatarId, e.countryCode, e.score, true) }
        return BoardPage(rows, rows.firstOrNull()?.rank, rows.firstOrNull()?.score, null, online = false)
    }

    fun dailyKey(date: LocalDate = Periods.utcToday()) = date.toString()
}
