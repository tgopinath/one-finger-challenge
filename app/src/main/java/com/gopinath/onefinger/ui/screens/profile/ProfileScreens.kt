package com.gopinath.onefinger.ui.screens.profile

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Anchor
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material.icons.rounded.TrackChanges
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.AppContainer
import com.gopinath.onefinger.BuildConfig
import com.gopinath.onefinger.data.model.AppNotification
import com.gopinath.onefinger.data.model.Settings
import com.gopinath.onefinger.data.repo.AccountRepository
import com.gopinath.onefinger.domain.Achievement
import com.gopinath.onefinger.games.GameCatalog
import com.gopinath.onefinger.notifications.Notifications
import com.gopinath.onefinger.ui.components.Avatar
import com.gopinath.onefinger.ui.components.Banner
import com.gopinath.onefinger.ui.components.Card
import com.gopinath.onefinger.ui.components.CoinPill
import com.gopinath.onefinger.ui.components.EmptyState
import com.gopinath.onefinger.ui.components.GhostButton
import com.gopinath.onefinger.ui.components.GradientButton
import com.gopinath.onefinger.ui.components.Pill
import com.gopinath.onefinger.ui.components.SectionHeader
import com.gopinath.onefinger.ui.components.StatTile
import com.gopinath.onefinger.ui.components.TopBar
import com.gopinath.onefinger.ui.components.flagEmoji
import com.gopinath.onefinger.ui.components.formatDuration
import com.gopinath.onefinger.ui.components.formatScore
import com.gopinath.onefinger.ui.components.isPremiumAvatar
import com.gopinath.onefinger.ui.theme.Palette
import com.gopinath.onefinger.ui.theme.ScoreStyle
import kotlinx.coroutines.launch
import java.util.Locale

fun achievementIcon(a: Achievement): ImageVector = when (a) {
    Achievement.FIRST_GAME -> Icons.Rounded.Flag
    Achievement.TEN_GAMES -> Icons.Rounded.Star
    Achievement.HUNDRED_GAMES -> Icons.Rounded.MilitaryTech
    Achievement.PERFECT_10 -> Icons.Rounded.TrackChanges
    Achievement.SPEED_DEMON -> Icons.Rounded.Bolt
    Achievement.TOP_100 -> Icons.Rounded.EmojiEvents
    Achievement.TOP_10 -> Icons.Rounded.WorkspacePremium
    Achievement.DAILY_CHAMPION -> Icons.Rounded.Anchor
    Achievement.WINNING_STREAK -> Icons.Rounded.LocalFireDepartment
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(c: AppContainer, onAchievements: () -> Unit, onSettings: () -> Unit, onShop: () -> Unit, onSignIn: () -> Unit) {
    val s by c.store.state.collectAsState()
    var editing by remember { mutableStateOf(false) }
    val highest = s.runs.maxByOrNull { it.score }
    val playedGames = s.runs.map { it.game }.toSet()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Profile", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, "Settings") }
        }
        Spacer(Modifier.height(12.dp))
        Card(Modifier.fillMaxWidth(), onClick = { editing = true }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Avatar(s.profile.avatarId, 72.dp, ring = if (s.profile.premium) Palette.Accent else null)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(s.profile.username, style = MaterialTheme.typography.headlineSmall)
                    Text("${flagEmoji(s.profile.countryCode)}  ${countryName(s.profile.countryCode)}", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (s.profile.premium) Pill("Premium", Palette.Accent, filled = true)
                        Pill(if (s.profile.isGuest) "Guest" else "Signed in", if (s.profile.isGuest) Palette.TextMuted else Palette.Success)
                    }
                }
                Text("Edit", color = Palette.Secondary, style = MaterialTheme.typography.labelLarge)
            }
        }
        if (s.profile.isGuest && c.account.onlineAvailable) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Sign in to save progress across devices", onSignIn, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Games played", formatScore(s.totalRuns), Modifier.weight(1f))
            StatTile("Play time", formatDuration(s.totalPlayMs), Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatTile("Highest score", highest?.let { formatScore(it.score) } ?: "—", Modifier.weight(1f), Palette.Accent)
            StatTile("Games tried", "${playedGames.size}/${GameCatalog.all.size}", Modifier.weight(1f))
            StatTile("Best rank", s.bestGlobalRank?.let { "#" + formatScore(it) } ?: "—", Modifier.weight(1f), Palette.Secondary)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            CoinPill(s.profile.coins, onClick = onShop)
            Spacer(Modifier.width(10.dp))
            Text("${s.streakDays}-day streak", style = MaterialTheme.typography.titleSmall, color = Color(0xFFF97316))
        }
        SectionHeader("Achievements", action = "See all", onAction = onAchievements)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Achievement.entries.forEach { a -> Badge(a, s.achievements.containsKey(a.name), small = true) }
        }
        SectionHeader("Personal bests")
        if (s.premium()) {
            GameCatalog.all.forEach { g ->
                val modes = s.bests.filterKeys { it.startsWith(g.id.key + "|") }
                if (modes.isEmpty()) return@forEach
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(g.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Text(modes.entries.joinToString("  ") { (k, v) -> "${k.substringAfter('|').replace('_', ' ')} ${formatScore(v)}" }, style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                }
            }
            AdvancedStats(c)
        } else {
            GameCatalog.all.forEach { g ->
                val best = s.bestAnyMode(g.id.key) ?: return@forEach
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                    Text(g.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                    Text(formatScore(best), style = ScoreStyle.copy(fontSize = 16.sp))
                }
            }
            if (s.bests.isEmpty()) Text("Play a game to set your first record.", color = Palette.TextMuted)
            Spacer(Modifier.height(10.dp))
            Banner("Premium adds advanced statistics: per-mode bests, averages and trends.", color = Palette.Accent)
        }
        Spacer(Modifier.height(24.dp))
    }
    if (editing) EditProfileDialog(c) { editing = false }
}

private fun com.gopinath.onefinger.data.model.LocalState.premium() = profile.premium

@Composable
private fun AdvancedStats(c: AppContainer) {
    val s by c.store.state.collectAsState()
    SectionHeader("Advanced statistics")
    GameCatalog.all.forEach { g ->
        val runs = s.runs.filter { it.game == g.id.key }
        if (runs.isEmpty()) return@forEach
        val avg = runs.sumOf { it.score } / runs.size
        val last5 = runs.take(5).map { it.score }
        val prev5 = runs.drop(5).take(5).map { it.score }
        val trend = if (prev5.isNotEmpty()) last5.average() - prev5.average() else 0.0
        Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
            Text(g.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text("avg ${formatScore(avg)} · ${runs.size} runs · ${if (trend >= 0) "▲" else "▼"}${formatScore(kotlin.math.abs(trend).toInt())}", style = MaterialTheme.typography.bodySmall, color = if (trend >= 0) Palette.Success else Palette.Danger)
        }
    }
}

fun countryName(code: String): String = if (code.length == 2) Locale("", code).displayCountry else "Set your country"

@Composable
fun Badge(a: Achievement, unlocked: Boolean, small: Boolean = false) {
    val size = if (small) 56.dp else 72.dp
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(if (small) 64.dp else 96.dp)) {
        Box(
            Modifier.size(size).clip(CircleShape).background(if (unlocked) Palette.Primary.copy(alpha = 0.25f) else Palette.Surface),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (unlocked) achievementIcon(a) else Icons.Rounded.Lock, a.title, tint = if (unlocked) Palette.Accent else Palette.TextFaint, modifier = Modifier.size(size * 0.45f))
        }
        if (!small) {
            Spacer(Modifier.height(6.dp))
            Text(a.title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, color = if (unlocked) Palette.Text else Palette.TextMuted)
        }
    }
}

@Composable
fun AchievementsScreen(c: AppContainer, onBack: () -> Unit) {
    val s by c.store.state.collectAsState()
    Column(Modifier.fillMaxSize()) {
        TopBar("Achievements", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("${s.achievements.size} of ${Achievement.entries.size} unlocked", style = MaterialTheme.typography.bodyMedium, color = Palette.TextMuted)
            Spacer(Modifier.height(12.dp))
            Achievement.entries.forEach { a ->
                val at = s.achievements[a.name]
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(RoundedCornerShape(18.dp)).background(Palette.Surface).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Badge(a, at != null, small = true)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.title, style = MaterialTheme.typography.titleMedium, color = if (at != null) Palette.Text else Palette.TextMuted)
                        Text(a.description, style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                        if (at != null) Text("Unlocked ${java.text.DateFormat.getDateInstance().format(java.util.Date(at))}", style = MaterialTheme.typography.labelSmall, color = Palette.Success)
                    }
                    Text("+${a.reward}", style = MaterialTheme.typography.labelLarge, color = Palette.Accent)
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun EditProfileDialog(c: AppContainer, onDismiss: () -> Unit) {
    val s by c.store.state.collectAsState()
    var name by remember { mutableStateOf(s.profile.username) }
    var avatar by remember { mutableStateOf(s.profile.avatarId) }
    var country by remember { mutableStateOf(s.profile.countryCode) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Palette.Surface,
        title = { Text("Edit profile") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).imePadding()) {
                OutlinedTextField(name, { name = it.take(16) }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Primary, unfocusedBorderColor = Palette.Outline))
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(country, { country = it.uppercase().filter { ch -> ch.isLetter() }.take(2) }, label = { Text("Country code (e.g. IN)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Primary, unfocusedBorderColor = Palette.Outline))
                Spacer(Modifier.height(12.dp))
                Text("Avatar", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                (0 until AccountRepository.AVATARS).chunked(6).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 3.dp)) {
                        row.forEach { id ->
                            val locked = isPremiumAvatar(id) && !s.profile.premium
                            Box(contentAlignment = Alignment.Center) {
                                Avatar(id, 40.dp, Modifier.clickable(enabled = !locked) { avatar = id }, ring = if (avatar == id) Palette.Secondary else null)
                                if (locked) Icon(Icons.Rounded.Lock, "Premium", tint = Color.White, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
                error?.let { Text(it, color = Palette.Danger, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    runCatching { c.account.updateProfile(name, avatar, country) }.onSuccess { onDismiss() }.onFailure { error = it.message }
                }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
fun SettingsScreen(c: AppContainer, onBack: () -> Unit, onSignedOut: () -> Unit) {
    val s by c.store.state.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var confirmDelete by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun set(t: (Settings) -> Settings) = scope.launch {
        val next = c.account.updateSettings(t)
        if (BuildConfig.FIREBASE_CONFIGURED) Notifications.applyTopics(next.settings.notifyDaily, next.settings.notifyWeekly)
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("Settings", onBack)
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SectionHeader("Sound & feel")
            Toggle("Sound effects", s.settings.sound) { v -> set { it.copy(sound = v) } }
            Toggle("Music", s.settings.music) { v -> set { it.copy(music = v) } }
            Toggle("Vibration", s.settings.vibration) { v -> set { it.copy(vibration = v) } }
            SectionHeader("Notifications")
            Toggle("Daily challenge available", s.settings.notifyDaily) { v -> set { it.copy(notifyDaily = v) } }
            Toggle("Friends & challenges", s.settings.notifyFriends) { v -> set { it.copy(notifyFriends = v) } }
            Toggle("Weekly competition", s.settings.notifyWeekly) { v -> set { it.copy(notifyWeekly = v) } }
            Toggle("Achievements", s.settings.notifyAchievements) { v -> set { it.copy(notifyAchievements = v) } }
            Text("At most 3 notifications a day.", style = MaterialTheme.typography.bodySmall, color = Palette.TextFaint)
            SectionHeader("General")
            Link("Language", Locale.getDefault().displayLanguage) {
                context.startActivity(Intent(android.provider.Settings.ACTION_APP_LOCALE_SETTINGS, Uri.parse("package:" + context.packageName)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            val activity = context as? Activity
            if (activity != null && c.ads.privacyOptionsRequired(activity)) Link("Ad privacy choices", null) { c.ads.showPrivacyOptions(activity) }
            Link("Privacy policy", null) { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_URL))) }
            Link("Terms and conditions", null) { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.TERMS_URL))) }
            SectionHeader("Account")
            if (!s.profile.isGuest) Link("Log out", s.profile.email) { scope.launch { c.account.signOut(); onSignedOut() } }
            Link("Delete account", "Removes your profile, scores and coins", danger = true) { confirmDelete = true }
            error?.let { Text(it, color = Palette.Danger, style = MaterialTheme.typography.bodySmall) }
            Spacer(Modifier.height(16.dp))
            Text("One Finger Challenge ${BuildConfig.VERSION_NAME}" + if (!BuildConfig.FIREBASE_CONFIGURED) " · local mode" else "", style = MaterialTheme.typography.labelSmall, color = Palette.TextFaint)
            Spacer(Modifier.height(24.dp))
        }
    }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        containerColor = Palette.Surface,
        title = { Text("Delete account?") },
        text = { Text("This permanently deletes your profile, scores, coins and achievements. It can't be undone.") },
        confirmButton = {
            TextButton(onClick = {
                scope.launch {
                    runCatching { c.account.deleteAccount() }.onSuccess { confirmDelete = false; onSignedOut() }.onFailure { error = it.message; confirmDelete = false }
                }
            }) { Text("Delete", color = Palette.Danger) }
        },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } },
    )
}

@Composable
private fun Toggle(label: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChange(!value) }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(value, onChange, colors = SwitchDefaults.colors(checkedTrackColor = Palette.Primary))
    }
}

@Composable
private fun Link(label: String, detail: String?, danger: Boolean = false, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = if (danger) Palette.Danger else Palette.Text)
            detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted) }
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Palette.TextFaint)
    }
}

/** Premium subscription, cosmetic themes and rewarded coins. */
@Composable
fun ShopScreen(c: AppContainer, onBack: () -> Unit) {
    val s by c.store.state.collectAsState()
    val product by c.billing.product.collectAsState()
    val status by c.billing.status.collectAsState()
    val rewardedReady by c.ads.rewardedReady.collectAsState()
    val context = LocalContext.current
    val activity = context as? Activity
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { if (BuildConfig.FIREBASE_CONFIGURED) c.billing.loadProduct() }
    val themes = listOf("neon" to 300, "sunset" to 300, "mono" to 200, "aurora" to 500)
    Column(Modifier.fillMaxSize()) {
        TopBar("Shop", onBack) { CoinPill(s.profile.coins, Modifier.padding(end = 12.dp)) }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(Palette.HeroGradient).padding(20.dp)) {
                Column {
                    Pill("Premium", Palette.Accent, filled = true)
                    Spacer(Modifier.height(8.dp))
                    Text(if (s.profile.premium) "You're Premium" else "Go Premium", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    listOf("No ads, ever", "Exclusive themes and avatars", "Advanced personal statistics", "Exclusive cosmetic rewards").forEach {
                        Text("✓  $it", style = MaterialTheme.typography.bodyMedium, color = Color.White)
                    }
                    Text("Premium never changes scores or rankings.", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f), modifier = Modifier.padding(top = 6.dp))
                    if (!s.profile.premium) {
                        Spacer(Modifier.height(14.dp))
                        val offers = product?.subscriptionOfferDetails.orEmpty()
                        if (offers.isEmpty()) {
                            Text(status ?: if (BuildConfig.FIREBASE_CONFIGURED) "Loading plans…" else "Subscriptions need online features, which are off in this build.", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
                        }
                        offers.forEach { offer ->
                            val price = offer.pricingPhases.pricingPhaseList.lastOrNull()?.formattedPrice ?: ""
                            val plan = if (offer.basePlanId.contains("year")) "Yearly" else "Monthly"
                            GradientButton("$plan · $price", {
                                if (activity != null) c.billing.launch(activity, offer.offerToken, s.profile.uid) { purchases -> scope.launch { c.billing.process(purchases) } }
                            }, Modifier.fillMaxWidth().padding(top = 8.dp), brush = Palette.AccentGradient)
                        }
                        TextButton(onClick = { scope.launch { c.billing.restore() } }) { Text("Restore purchases", color = Color.White) }
                    }
                }
            }
            status?.let { Banner(it) }
            Card(Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SmartDisplay, null, tint = Palette.Accent)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Free coins", style = MaterialTheme.typography.titleMedium)
                        Text("Watch a short ad for ${AccountRepository.REWARDED_COINS} coins (up to ${AccountRepository.MAX_REWARDED_PER_DAY} a day).", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                    }
                    GhostButton("Watch", {
                        if (activity != null) scope.launch {
                            val nonce = c.ads.showRewarded(activity)
                            msg = if (nonce == null) "Ad not completed" else runCatching { c.account.grantRewardedCoins(nonce) }.fold({ "+$it coins" }, { it.message })
                        }
                    }, enabled = rewardedReady)
                }
            }
            msg?.let { Banner(it, color = Palette.Accent) }
            SectionHeader("Themes")
            themes.forEach { (theme, price) ->
                val owned = theme in s.ownedThemes
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.Surface).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(themeColor(theme)))
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(theme.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.titleSmall)
                        Text(if (theme == "aurora") "Premium exclusive" else "Cosmetic UI accent", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                    }
                    when {
                        s.settings.theme == theme -> Pill("In use", Palette.Success)
                        owned || (theme == "aurora" && s.profile.premium) -> GhostButton("Use", { scope.launch { c.account.updateSettings { it.copy(theme = theme) } } })
                        theme == "aurora" -> Pill("Premium", Palette.Accent)
                        else -> GhostButton("$price", { scope.launch { msg = runCatching { c.account.buyTheme(theme, price) }.fold({ "Theme unlocked" }, { it.message }) } })
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

fun themeColor(theme: String): Color = when (theme) {
    "neon" -> Color(0xFF22D3EE)
    "sunset" -> Color(0xFFF97316)
    "mono" -> Color(0xFFE4E4E7)
    "aurora" -> Color(0xFF34D399)
    else -> Palette.Primary
}

@Composable
fun NotificationsScreen(c: AppContainer, onBack: () -> Unit) {
    var items by remember { mutableStateOf<List<AppNotification>?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { items = c.account.notifications() }
    Column(Modifier.fillMaxSize()) {
        TopBar("Notifications", onBack)
        val list = items
        when {
            list == null -> Unit
            list.isEmpty() -> EmptyState("All caught up", if (c.account.onlineAvailable) "Challenges, results and rewards will show up here." else "Notifications need online features, which are off in this build.")
            else -> Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                list.forEach { n ->
                    Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(RoundedCornerShape(16.dp)).background(if (n.read) Palette.Surface else Palette.Primary.copy(alpha = 0.15f))
                            .clickable { scope.launch { c.account.markRead(n.id); items = items?.map { if (it.id == n.id) it.copy(read = true) else it } } }.padding(14.dp),
                    ) {
                        Column {
                            Text(n.title, style = MaterialTheme.typography.titleSmall)
                            Text(n.message, style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                            Text(java.text.DateFormat.getDateTimeInstance().format(java.util.Date(n.createdAt)), style = MaterialTheme.typography.labelSmall, color = Palette.TextFaint)
                        }
                    }
                }
            }
        }
    }
}
