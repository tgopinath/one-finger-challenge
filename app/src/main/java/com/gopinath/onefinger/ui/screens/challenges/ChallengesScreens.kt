package com.gopinath.onefinger.ui.screens.challenges

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.AppContainer
import com.gopinath.onefinger.BuildConfig
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.data.model.Friend
import com.gopinath.onefinger.data.model.Tournament
import com.gopinath.onefinger.data.repo.ChallengeLinks
import com.gopinath.onefinger.domain.DailyChallengeRules
import com.gopinath.onefinger.domain.Periods
import com.gopinath.onefinger.domain.Streak
import com.gopinath.onefinger.games.GameCatalog
import com.gopinath.onefinger.ui.components.Avatar
import com.gopinath.onefinger.ui.components.Banner
import com.gopinath.onefinger.ui.components.Card
import com.gopinath.onefinger.ui.components.EmptyState
import com.gopinath.onefinger.ui.components.GameArt
import com.gopinath.onefinger.ui.components.GhostButton
import com.gopinath.onefinger.ui.components.GradientButton
import com.gopinath.onefinger.ui.components.Pill
import com.gopinath.onefinger.ui.components.SectionHeader
import com.gopinath.onefinger.ui.components.SelectChip
import com.gopinath.onefinger.ui.components.TopBar
import com.gopinath.onefinger.ui.components.formatCountdown
import com.gopinath.onefinger.ui.components.formatScore
import com.gopinath.onefinger.ui.screens.home.rememberCountdown
import com.gopinath.onefinger.ui.share.ShareCard
import com.gopinath.onefinger.ui.theme.Palette
import com.gopinath.onefinger.ui.theme.ScoreStyle
import kotlinx.coroutines.launch
import java.time.format.DateTimeFormatter

@Composable
fun ChallengesScreen(
    c: AppContainer,
    onDaily: () -> Unit,
    onPlayChallenge: (gameKey: String, challengeId: String) -> Unit,
    onPlayTournament: (Tournament) -> Unit,
) {
    val s by c.store.state.collectAsState()
    var tab by remember { mutableStateOf(0) }
    var tournaments by remember { mutableStateOf<List<Tournament>>(emptyList()) }
    var friends by remember { mutableStateOf<List<Friend>>(emptyList()) }
    var friendName by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var linkInput by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val online = c.account.onlineAvailable
    LaunchedEffect(Unit) {
        tournaments = c.account.tournaments()
        friends = c.account.friends()
    }
    val today = Periods.utcToday()
    val daily = DailyChallengeRules.forDate(today)
    val countdown = rememberCountdown { Periods.msUntilNextDay() }
    val weekLeft = rememberCountdown { Periods.msUntilWeekEnd() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp, 12.dp, 20.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Challenges", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Daily", "Friends", "Tournaments").forEachIndexed { i, t -> SelectChip(t, tab == i, { tab = i }) }
            }
        }
        when (tab) {
            0 -> {
                item {
                    val info = GameCatalog[daily.game]
                    Box(Modifier.fillMaxWidth().height(180.dp).clip(RoundedCornerShape(26.dp)).clickable(onClick = onDaily)) {
                        GameArt(info, Modifier.fillMaxSize())
                        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f)))))
                        Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
                            Pill("Today · ends in ${formatCountdown(countdown)}", Palette.Accent, filled = true)
                            Spacer(Modifier.height(6.dp))
                            Text(info.title, style = MaterialTheme.typography.headlineMedium, color = Color.White)
                        }
                    }
                }
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column {
                            Text("Weekly champion", style = MaterialTheme.typography.titleMedium)
                            Text("The top daily-challenge players of the week are featured on Monday and win 200 coins. Week ends in ${formatCountdown(weekLeft)}.", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                        }
                    }
                }
                item { SectionHeader("Previous days") }
                val past = (1..7).map { today.minusDays(it.toLong()) }
                items(past) { d ->
                    val dc = DailyChallengeRules.forDate(d)
                    val best = s.dailyBests[d.toString()]
                    val rank = s.dailyRanks[d.toString()]
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.Surface).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(d.format(DateTimeFormatter.ofPattern("EEE, d MMM")), style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted)
                            Text(GameCatalog[dc.game].title, style = MaterialTheme.typography.titleSmall)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(best?.let(::formatScore) ?: "Missed", style = ScoreStyle.copy(fontSize = 16.sp), color = if (best != null) Palette.Text else Palette.TextFaint)
                            rank?.let { Text("#${formatScore(it)}", style = MaterialTheme.typography.labelMedium, color = Palette.Secondary) }
                        }
                    }
                }
            }
            1 -> {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column {
                            Text("Challenge a friend", style = MaterialTheme.typography.titleMedium)
                            Text("Finish any run, tap Challenge on the results screen and send the link. Your friend plays the exact same layout.", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(linkInput, { linkInput = it }, Modifier.fillMaxWidth(), placeholder = { Text("Paste a challenge link") }, singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Primary, unfocusedBorderColor = Palette.Outline))
                            Spacer(Modifier.height(8.dp))
                            GhostButton("Open challenge", {
                                val parsed = ChallengeLinks.parse(linkInput)
                                if (parsed == null) msg = "That doesn't look like a challenge link" else scope.launch {
                                    val ch = c.games.receiveChallenge(parsed)
                                    linkInput = ""
                                    onPlayChallenge(ch.game, ch.id)
                                }
                            }, Modifier.fillMaxWidth())
                        }
                    }
                }
                msg?.let { item { Banner(it) } }
                item { SectionHeader("Received") }
                if (s.received.isEmpty()) item { Text("No challenges yet. Ask a friend to send you one!", color = Palette.TextMuted, style = MaterialTheme.typography.bodyMedium) }
                items(s.received, key = { "r" + it.id }) { ch ->
                    val info = GameCatalog.byKey(ch.game) ?: return@items
                    val mine = ch.myScore
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.Surface).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("${ch.fromName} · ${info.title}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (mine == null) "Beat ${formatScore(ch.targetScore)}" else if (mine > ch.targetScore) "You won ${formatScore(mine)} – ${formatScore(ch.targetScore)}" else "${formatScore(mine)} vs ${formatScore(ch.targetScore)} — try again",
                                style = MaterialTheme.typography.bodySmall, color = if (mine != null && mine > ch.targetScore) Palette.Success else Palette.TextMuted,
                            )
                        }
                        IconButton(onClick = { onPlayChallenge(ch.game, ch.id) }) { Icon(Icons.Rounded.PlayArrow, "Play", tint = Palette.Primary) }
                    }
                }
                item { SectionHeader("Sent") }
                if (s.sent.isEmpty()) item { Text("Challenges you send appear here.", color = Palette.TextMuted, style = MaterialTheme.typography.bodyMedium) }
                items(s.sent, key = { "s" + it.id }) { ch ->
                    val info = GameCatalog.byKey(ch.game) ?: return@items
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.Surface).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(info.title, style = MaterialTheme.typography.titleSmall)
                            Text("Your score ${formatScore(ch.myScore)}" + (ch.opponentScore?.let { " · ${ch.opponentName ?: "Friend"} ${formatScore(it)}" } ?: ""), style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                        }
                        IconButton(onClick = { ShareCard.shareText(context, "Beat my ${formatScore(ch.myScore)} in ${info.title}: ${ch.link}") }) { Icon(Icons.Rounded.Share, "Share again") }
                    }
                }
                item { SectionHeader("Friends") }
                if (!online) item { Banner("Friends need online features, which are off in this build. Challenge links still work.") }
                else {
                    item {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(friendName, { friendName = it }, Modifier.weight(1f), placeholder = { Text("Add by username") }, singleLine = true,
                                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Primary, unfocusedBorderColor = Palette.Outline))
                            IconButton(onClick = {
                                scope.launch {
                                    msg = runCatching { c.account.addFriend(friendName) }.fold({ "Friend request sent to $friendName" }, { it.message })
                                    friendName = ""
                                    friends = c.account.friends()
                                }
                            }) { Icon(Icons.Rounded.GroupAdd, "Add friend", tint = Palette.Primary) }
                        }
                    }
                    if (friends.isEmpty()) item { Text("No friends yet.", color = Palette.TextMuted, style = MaterialTheme.typography.bodyMedium) }
                    items(friends, key = { "f" + it.friendshipId }) { f ->
                        Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Palette.Surface).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Avatar(f.avatarId, 36.dp)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(f.username, style = MaterialTheme.typography.titleSmall)
                                if (f.pending) Text(if (f.incoming) "Wants to be friends" else "Request sent", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                            }
                            if (f.pending && f.incoming) {
                                IconButton(onClick = { scope.launch { c.account.respondFriend(f.friendshipId, true); friends = c.account.friends() } }) { Icon(Icons.Rounded.Check, "Accept", tint = Palette.Success) }
                                IconButton(onClick = { scope.launch { c.account.respondFriend(f.friendshipId, false); friends = c.account.friends() } }) { Icon(Icons.Rounded.Close, "Decline", tint = Palette.Danger) }
                            }
                        }
                    }
                }
                item { SectionHeader("Invite friends") }
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column {
                            Text("Invite friends, earn coins", style = MaterialTheme.typography.titleMedium)
                            Text("When a friend joins with your code and plays 3 games, you both get 100 coins (up to 20 friends a month).", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                            Spacer(Modifier.height(10.dp))
                            val code = s.profile.referralCode
                            GhostButton(if (code.isBlank()) "Invite code available online" else "Share invite · $code", {
                                if (code.isNotBlank()) ShareCard.shareText(context, "Play One Finger Challenge with me! ${ChallengeLinks.inviteLink(BuildConfig.LINK_HOST, code)}")
                            }, Modifier.fillMaxWidth(), enabled = code.isNotBlank(), icon = Icons.Rounded.Share)
                        }
                    }
                }
            }
            else -> {
                if (tournaments.isEmpty()) item {
                    EmptyState("No tournaments right now", if (online) "Tournaments are time-limited events with fixed rules. Check back soon." else "Tournaments need online features, which are off in this build.")
                }
                items(tournaments, key = { it.id }) { t ->
                    val info = GameCatalog.byKey(t.game) ?: return@items
                    val now = System.currentTimeMillis()
                    val live = now in t.startAt..t.endAt
                    Card(Modifier.fillMaxWidth()) {
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.EmojiEvents, null, tint = Palette.Accent)
                                Spacer(Modifier.width(8.dp))
                                Text(t.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Pill(if (live) "Live" else "Soon", if (live) Palette.Success else Palette.TextMuted)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text("${info.title} · ${GameMode.fromKey(t.mode)?.label ?: t.mode}", style = MaterialTheme.typography.bodyMedium)
                            Text(if (live) "Ends in ${formatCountdown(t.endAt - now)}" else "Starts in ${formatCountdown(t.startAt - now)}", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                            if (t.entryRule.isNotBlank()) Text("Entry: ${t.entryRule}", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                            if (t.rewards.isNotEmpty()) Text("Rewards: ${t.rewards.joinToString()}", style = MaterialTheme.typography.bodySmall, color = Palette.Accent)
                            Text("Cosmetic coin rewards only. No entry fees, no betting.", style = MaterialTheme.typography.labelSmall, color = Palette.TextFaint)
                            Spacer(Modifier.height(10.dp))
                            GradientButton("Enter", { onPlayTournament(t) }, Modifier.fillMaxWidth(), enabled = live, height = 48.dp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DailyScreen(c: AppContainer, onBack: () -> Unit, onPlay: (GameId) -> Unit, onLeaderboard: (GameId) -> Unit) {
    val s by c.store.state.collectAsState()
    val today = Periods.utcToday()
    val daily = DailyChallengeRules.forDate(today)
    val info = GameCatalog[daily.game]
    val countdown = rememberCountdown { Periods.msUntilNextDay() }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(300.dp)) {
            GameArt(info, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.3f), Palette.Background))))
            Box(Modifier.padding(top = 24.dp)) { TopBar("Daily Challenge", onBack) }
            Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                Pill("Resets in ${formatCountdown(countdown)}", Palette.Accent, filled = true)
                Text(info.title, style = MaterialTheme.typography.displaySmall, color = Color.White)
            }
        }
        Column(Modifier.padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(Modifier.weight(1f)) { Column { Text("Today's best", style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted); Text(s.dailyBests[today.toString()]?.let(::formatScore) ?: "—", style = ScoreStyle.copy(fontSize = 26.sp)) } }
                Card(Modifier.weight(1f)) { Column { Text("Current rank", style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted); Text(s.dailyRanks[today.toString()]?.let { "#" + formatScore(it) } ?: "—", style = ScoreStyle.copy(fontSize = 26.sp), color = Palette.Secondary) } }
            }
            SectionHeader("Rules")
            listOf(
                daily.rules,
                "Play as many times as you like. Your best run counts.",
                "Rewarded-ad continues are off for the daily challenge.",
            ).forEach { Text("•  $it", style = MaterialTheme.typography.bodyMedium) }
            SectionHeader("Rewards")
            Text("• ${daily.rewardCoins} coins for your first ranked run today", style = MaterialTheme.typography.bodyMedium)
            Text("• Streak bonus: ${Streak.rewardFor(s.streakDays + 1)} coins when you claim tomorrow's reward on a ${s.streakDays + 1}-day streak", style = MaterialTheme.typography.bodyMedium)
            Text("• #1 of the day unlocks the Daily Champion badge", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            GradientButton("Start challenge", { onPlay(daily.game) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow, height = 60.dp)
            GhostButton("Today's leaderboard", { onLeaderboard(daily.game) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.EmojiEvents)
            Spacer(Modifier.height(24.dp))
        }
    }
}
