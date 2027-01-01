package com.gopinath.onefinger

import com.gopinath.onefinger.games.RenderKit
import com.baniantree.lang.Lang
import android.app.Application
import android.os.Bundle
import com.gopinath.onefinger.core.Connectivity
import com.gopinath.onefinger.core.audio.SoundEngine
import com.gopinath.onefinger.core.haptics.Haptics
import com.gopinath.onefinger.data.local.LocalStore
import com.gopinath.onefinger.data.remote.Backend
import com.gopinath.onefinger.data.remote.FirebaseBackend
import com.gopinath.onefinger.data.remote.OfflineBackend
import com.gopinath.onefinger.data.repo.AccountRepository
import com.gopinath.onefinger.data.repo.GameRepository
import com.gopinath.onefinger.data.repo.LeaderboardRepository
import com.gopinath.onefinger.monetization.BillingManager
import com.gopinath.onefinger.notifications.Notifications
import com.google.firebase.analytics.FirebaseAnalytics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/** Manual dependency container: one instance of each service for the app's lifetime. */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val store = LocalStore(app, scope)
    val connectivity = Connectivity(app)
    val backend: Backend = if (BuildConfig.FIREBASE_CONFIGURED) FirebaseBackend() else OfflineBackend()
    val games = GameRepository(store, backend, connectivity.online)
    val account = AccountRepository(store, backend, connectivity.online)
    val leaderboards = LeaderboardRepository(store, backend, connectivity.online)
    val sound = SoundEngine(app, scope)
    val haptics = Haptics(app)
    val billing = BillingManager(app) { productId, token -> account.verifyPurchase(productId, token) }
    val analytics = Analytics(app)
}

/** Thin analytics wrapper; a no-op in local-mode builds. */
class Analytics(app: Application) {
    private val fa = if (BuildConfig.FIREBASE_CONFIGURED) runCatching { FirebaseAnalytics.getInstance(app) }.getOrNull() else null
    fun log(event: String, vararg params: Pair<String, Any>) {
        val b = Bundle()
        params.forEach { (k, v) -> when (v) { is Int -> b.putInt(k, v); is Long -> b.putLong(k, v); else -> b.putString(k, v.toString()) } }
        fa?.logEvent(event, b)
    }
}

class OneFingerApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        Lang.init(this)
        RenderKit.translate = Lang::tr
        if (BuildConfig.FIREBASE_CONFIGURED) runCatching { AppCheckSetup.install() }
        container = AppContainer(this)
        Notifications.createChannels(this)
        val c = container
        c.scope.launch {
            c.store.state.collect { s ->
                c.sound.soundOn = s.settings.sound
                c.sound.musicOn = s.settings.music
                c.haptics.enabled = s.settings.vibration
            }
        }
        c.scope.launch {
            c.account.bootstrap()
            c.games.flushPending()
            if (BuildConfig.FIREBASE_CONFIGURED) {
                val st = c.store.current.settings
                Notifications.applyTopics(st.notifyDaily, st.notifyWeekly)
                c.billing.restore()
            }
        }
        // Retry queued scores and refresh the profile whenever the network comes back.
        c.scope.launch {
            c.connectivity.online.filter { it }.collect {
                c.games.flushPending()
                c.account.sync()
            }
        }
    }
}
