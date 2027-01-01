package com.gopinath.onefinger

import com.baniantree.lang.KeepLayout
import android.Manifest
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.gopinath.onefinger.data.repo.ChallengeLinks
import com.gopinath.onefinger.ui.nav.AppNav
import com.gopinath.onefinger.ui.nav.PendingLink
import com.gopinath.onefinger.ui.theme.OneFingerTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private var pending by mutableStateOf<PendingLink?>(null)
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        super.onCreate(savedInstanceState)
        val c = (application as OneFingerApp).container
        handleIntent(intent)
        setContent {
            OneFingerTheme {
                KeepLayout { AppNav(c, pending) { pending = null } }
            }
        }
        if (Build.VERSION.SDK_INT >= 33 && c.store.current.onboarded) notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        val data = intent?.data?.toString() ?: return
        val c = (application as OneFingerApp).container
        ChallengeLinks.parse(data)?.let { parsed ->
            lifecycleScope.launch {
                val ch = c.games.receiveChallenge(parsed)
                pending = PendingLink.Challenge(ch.game, ch.id)
            }
            return
        }
        ChallengeLinks.parseInvite(data)?.let { code ->
            lifecycleScope.launch { runCatching { c.account.redeemReferral(code) } }
        }
    }
}
