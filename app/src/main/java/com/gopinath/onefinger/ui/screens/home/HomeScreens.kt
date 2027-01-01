package com.gopinath.onefinger.ui.screens.home

import com.baniantree.lang.asTyped
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Timer
import com.baniantree.lang.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import com.baniantree.lang.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.AppContainer
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.data.model.BoardEntry
import com.gopinath.onefinger.data.remote.BoardScope
import com.gopinath.onefinger.domain.DailyChallengeRules
import com.gopinath.onefinger.domain.Periods
import com.gopinath.onefinger.games.Category
import com.gopinath.onefinger.games.GameCatalog
import com.gopinath.onefinger.games.GameInfo
import com.gopinath.onefinger.ui.components.Avatar
import com.gopinath.onefinger.ui.components.Banner
import com.gopinath.onefinger.ui.components.Card
import com.gopinath.onefinger.ui.components.CoinPill
import com.gopinath.onefinger.ui.components.GameArt
import com.gopinath.onefinger.ui.components.GhostButton
import com.gopinath.onefinger.ui.components.GradientButton
import com.gopinath.onefinger.ui.components.Pill
import com.gopinath.onefinger.ui.components.RankBadge
import com.gopinath.onefinger.ui.components.SectionHeader
import com.gopinath.onefinger.ui.components.SelectChip
import com.gopinath.onefinger.ui.components.TopBar
import com.gopinath.onefinger.ui.components.flagEmoji
import com.gopinath.onefinger.ui.components.formatCountdown
import com.gopinath.onefinger.ui.components.formatScore
import com.gopinath.onefinger.ui.theme.Palette
import com.gopinath.onefinger.ui.components.CharacterIcon
import com.gopinath.onefinger.domain.Characters
import com.gopinath.onefinger.domain.Ladder
import com.gopinath.onefinger.domain.TrendingPack
import androidx.compose.material.icons.rounded.Lock
import com.gopinath.onefinger.ui.theme.ScoreStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun rememberCountdown(target: () -> Long): Long {
    var ms by remember { mutableLongStateOf(target()) }
    LaunchedEffect(Unit) { while (true) { ms = target(); delay(1000) } }
    return ms
}

@Composable
fun HomeScreen(
    c: AppContainer,
    onGame: (GameId) -> Unit,
    onPlay: (GameId, GameMode) -> Unit,
    onDaily: () -> Unit,
    onNotifications: () -> Unit,
    onProfile: () -> Unit,
    onShop: () -> Unit,
    onLadder: () -> Unit = {},
) {
    val s by c.store.state.collectAsState()
    val online by c.connectivity.online.collectAsState()
    val today = Periods.utcToday()
    val daily = remember(today) { DailyChallengeRules.forDate(today) }
    val dailyInfo = GameCatalog[daily.game]
    val countdown = rememberCountdown { Periods.msUntilNextDay() }
    val recent = s.runs.map { it.game }.distinct().mapNotNull { GameCatalog.byKey(it) }.take(6)
    val open = GameCatalog.all.filter { TrendingPack.isUnlocked(it.id, s.bests) }
    val featured = open[(today.dayOfYear + 3) % open.size]
    val scope = rememberCoroutineScope()
    var rewardMsg by remember { mutableStateOf<String?>(null) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Avatar(s.profile.avatarId, 44.dp, Modifier.clickable(onClick = onProfile), ring = if (s.profile.premium) Palette.Accent else null)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("Welcome back", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                    Text(asTyped(s.profile.username), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                CoinPill(s.profile.coins, onClick = onShop)
                IconButton(onClick = onNotifications) { Icon(Icons.Rounded.Notifications, "Notifications") }
            }
        }
        if (!online && c.account.onlineAvailable) item { Banner("You're offline. Runs are saved and ranked when you reconnect.", Modifier.padding(horizontal = 20.dp, vertical = 4.dp)) }
        item {
            // Daily challenge hero
            Box(
                Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().height(220.dp).clip(RoundedCornerShape(28.dp)).clickable(onClick = onDaily),
            ) {
                GameArt(dailyInfo, Modifier.fillMaxSize())
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.8f)))))
                Column(Modifier.fillMaxSize().padding(20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Pill("Daily Challenge", Palette.Accent, filled = true)
                        Spacer(Modifier.weight(1f))
                        Icon(Icons.Rounded.Timer, null, tint = Color.White, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(formatCountdown(countdown), style = ScoreStyle.copy(fontSize = 14.sp), color = Color.White)
                    }
                    Spacer(Modifier.weight(1f))
                    Text(dailyInfo.title, style = MaterialTheme.typography.headlineLarge, color = Color.White)
                    Text("Same seed for everyone · +${daily.rewardCoins} coins", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val best = s.dailyBests[today.toString()]
                        val rank = s.dailyRanks[today.toString()]
                        Column(Modifier.weight(1f)) {
                            Text(if (best != null) "Your best ${formatScore(best)}" else "Not played yet", style = MaterialTheme.typography.titleSmall, color = Color.White)
                            Text(rank?.let { "Rank #${formatScore(it)}" } ?: "Play to get ranked", style = MaterialTheme.typography.bodySmall, color = Palette.Secondary)
                        }
                        GradientButton("Play", { onPlay(daily.game, GameMode.DAILY) }, Modifier.width(120.dp), icon = Icons.Rounded.PlayArrow, height = 48.dp)
                    }
                }
            }
        }
        item {
            // Streak + daily reward
            val claimed = s.lastRewardClaimDay == today.toString()
            Card(Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(Color(0xFFF97316).copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.LocalFireDepartment, null, tint = Color(0xFFF97316))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${s.streakDays}-day streak", style = MaterialTheme.typography.titleMedium)
                        Text(rewardMsg ?: if (claimed) "Reward claimed. See you tomorrow!" else "Play today, then claim your reward", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                    }
                    if (!claimed) GhostButton("Claim", {
                        scope.launch {
                            rewardMsg = runCatching { c.account.claimDailyReward() }.fold({ "+${it.first} coins · ${it.second}-day streak" }, { it.message })
                        }
                    })
                }
            }
        }
        item {
            // Level Ladder
            val cleared = Ladder.cleared(s.ladderStars)
            Card(Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth(), onClick = onLadder) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CharacterIcon(Characters.effective(s.character, cleared), 48.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Level Ladder", style = MaterialTheme.typography.titleMedium)
                        Text("$cleared of ${Ladder.SIZE} levels cleared · unlock characters", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                    }
                    GhostButton("Level ${(cleared + 1).coerceAtMost(Ladder.SIZE)}", onLadder)
                }
            }
        }
        item {
            // Trending pack
            val pack = TrendingPack.games.map { GameCatalog[it] }
            val opened = TrendingPack.unlockedCount(s.bests)
            SectionHeader("${TrendingPack.TITLE} pack · $opened of ${pack.size} open", Modifier.padding(horizontal = 20.dp).padding(top = 4.dp))
            Text(
                TrendingPack.nextLocked(s.bests)?.let { "Reach a game's goal to open ${GameCatalog[it].title}" } ?: "Every Trending game is open. Chase the leaderboards!",
                style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted, modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 8.dp),
            )
            GameRow(pack, s.bests, onGame, locked = { !TrendingPack.isUnlocked(it.id, s.bests) }, goal = { TrendingPack.goals[it.id] })
        }
        item {
            SectionHeader("Featured", Modifier.padding(horizontal = 20.dp).padding(top = 12.dp))
            FeaturedCard(featured, s.bestAnyMode(featured.id.key), Modifier.padding(horizontal = 20.dp)) { onGame(featured.id) }
        }
        item {
            SectionHeader("Popular", Modifier.padding(horizontal = 20.dp).padding(top = 12.dp))
            GameRow(GameCatalog.all.filter { it.popular }, s.bests, onGame)
        }
        if (recent.isNotEmpty()) item {
            SectionHeader("Recently played", Modifier.padding(horizontal = 20.dp).padding(top = 12.dp))
            GameRow(recent, s.bests, onGame)
        }
        item {
            SectionHeader("New games", Modifier.padding(horizontal = 20.dp).padding(top = 12.dp))
            GameRow(GameCatalog.all.filter { it.isNew }, s.bests, onGame)
        }
    }
}

@Composable
private fun FeaturedCard(info: GameInfo, best: Int?, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(26.dp)).clickable(onClick = onClick)) {
        GameArt(info, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color.Black.copy(alpha = 0.85f), Color.Transparent))))
        Column(Modifier.fillMaxSize().padding(20.dp), verticalArrangement = Arrangement.Center) {
            Pill(info.category.label, info.accent)
            Spacer(Modifier.height(8.dp))
            Text(info.title, style = MaterialTheme.typography.headlineMedium, color = Color.White)
            Text(info.tagline, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f), modifier = Modifier.width(200.dp))
            Spacer(Modifier.height(6.dp))
            Text(best?.let { "Best ${formatScore(it)}" } ?: "Play your first run", style = MaterialTheme.typography.labelMedium, color = info.accent)
        }
    }
}

@Composable
private fun GameRow(
    games: List<GameInfo>,
    bests: Map<String, Int>,
    onGame: (GameId) -> Unit,
    locked: (GameInfo) -> Boolean = { false },
    goal: (GameInfo) -> Int? = { null },
) {
    LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(games, key = { it.id.key }) { g ->
            val best = bests.filterKeys { it.startsWith(g.id.key + "|") }.values.maxOrNull()
            val isLocked = locked(g)
            Column(Modifier.width(140.dp).clickable { onGame(g.id) }) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(22.dp))) {
                    GameArt(g, Modifier.fillMaxSize(), animate = false)
                    if (isLocked) LockVeil()
                }
                Spacer(Modifier.height(8.dp))
                Text(g.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val target = goal(g)
                val line = when {
                    isLocked -> "Locked"
                    target != null && (best ?: 0) >= target -> "Goal reached · ${formatScore(best ?: 0)}"
                    target != null -> "Goal ${formatScore(target)}" + (best?.let { " · best ${formatScore(it)}" } ?: "")
                    else -> best?.let { "Best ${formatScore(it)}" } ?: g.category.label
                }
                Text(line, style = MaterialTheme.typography.bodySmall, color = if (target != null && !isLocked && (best ?: 0) >= target) Palette.Success else Palette.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Dark veil with a padlock over a locked game's art. */
@Composable
fun LockVeil() {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.15f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Lock, "Locked", tint = Color.White)
        }
    }
}

@Composable
fun GamesScreen(c: AppContainer, onGame: (GameId) -> Unit, onPlay: (GameId, GameMode) -> Unit) {
    val s by c.store.state.collectAsState()
    var query by remember { mutableStateOf("") }
    var cat by remember { mutableStateOf<Category?>(null) }
    val list = GameCatalog.all.filter { (cat == null || it.category == cat) && (query.isBlank() || it.title.contains(query, true) || it.tagline.contains(query, true)) }
    LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(20.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column {
                Text("All games", style = MaterialTheme.typography.headlineLarge)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth(), placeholder = { Text("Search games") }, singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) }, shape = RoundedCornerShape(18.dp),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Palette.Primary, unfocusedBorderColor = Palette.Outline, unfocusedContainerColor = Palette.Surface, focusedContainerColor = Palette.Surface),
                )
                Spacer(Modifier.height(12.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SelectChip("All", cat == null, { cat = null })
                    Category.entries.forEach { k -> SelectChip(k.label, cat == k, { cat = k }) }
                }
            }
        }
        if (list.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            Text("No games match \"$query\".", color = Palette.TextMuted, modifier = Modifier.padding(24.dp))
        }
        items(list, key = { it.id.key }) { g ->
            val best = s.bestAnyMode(g.id.key)
            val locked = !TrendingPack.isUnlocked(g.id, s.bests)
            Column(Modifier.clip(RoundedCornerShape(24.dp)).background(Palette.Surface).clickable { onGame(g.id) }) {
                Box {
                    GameArt(g, Modifier.fillMaxWidth().aspectRatio(1.1f), animate = false)
                    if (locked) Box(Modifier.matchParentSize()) { LockVeil() }
                    Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (g.isNew) Pill("New", Palette.Secondary, filled = true)
                        if (g.popular) Pill("Popular", Palette.Accent, filled = true)
                        if (g.id in TrendingPack) Pill(TrendingPack.TITLE, g.accent, filled = true)
                    }
                }
                Column(Modifier.padding(12.dp)) {
                    Text(g.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (locked) TrendingPack.lockHint(g.id, s.bests) else best?.let { "Best ${formatScore(it)}" } ?: "No score yet",
                        style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(12.dp)).background(if (locked) Palette.Outline.copy(alpha = 0.4f) else g.accent.copy(alpha = 0.18f))
                            .clickable { if (locked) onGame(g.id) else onPlay(g.id, GameMode.CLASSIC) },
                        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(if (locked) Icons.Rounded.Lock else Icons.Rounded.PlayArrow, null, tint = if (locked) Palette.TextMuted else g.accent, modifier = Modifier.size(18.dp))
                        Text(if (locked) "Locked" else "Play", style = MaterialTheme.typography.labelLarge, color = if (locked) Palette.TextMuted else g.accent)
                    }
                }
            }
        }
    }
}

@Composable
fun GameDetailScreen(c: AppContainer, id: GameId, onBack: () -> Unit, onPlay: (GameId, GameMode) -> Unit, onLeaderboard: (GameId) -> Unit) {
    val info = GameCatalog[id]
    val s by c.store.state.collectAsState()
    var mode by remember { mutableStateOf(GameMode.CLASSIC) }
    var top by remember { mutableStateOf<List<BoardEntry>>(emptyList()) }
    var online by remember { mutableStateOf(false) }
    LaunchedEffect(id, mode) {
        val page = c.leaderboards.load(id, mode, Periods.Period.ALL_TIME, BoardScope.Global, null)
        top = page.entries.take(5); online = page.online
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Box(Modifier.fillMaxWidth().height(320.dp)) {
            GameArt(info, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.3f), Color.Transparent, Palette.Background))))
            Box(Modifier.padding(top = 24.dp)) { TopBar("", onBack) }
        }
        Column(Modifier.padding(horizontal = 20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Pill(info.category.label, info.accent)
                Spacer(Modifier.width(8.dp))
                Pill("~${info.averageSeconds}s", Palette.TextMuted)
                Spacer(Modifier.width(8.dp))
                Pill("●".repeat(info.difficulty) + "○".repeat(3 - info.difficulty), Palette.TextMuted)
            }
            Spacer(Modifier.height(8.dp))
            Text(info.title, style = MaterialTheme.typography.displaySmall)
            Text(info.tagline, style = MaterialTheme.typography.bodyLarge, color = Palette.TextMuted)
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Card(Modifier.weight(1f)) {
                    Column { Text("Your best", style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted); Text(s.best(id.key, mode.key)?.let(::formatScore) ?: "—", style = ScoreStyle.copy(fontSize = 26.sp)) }
                }
                Card(Modifier.weight(1f)) {
                    Column { Text("Global top", style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted); Text(if (online) top.firstOrNull()?.score?.let(::formatScore) ?: "—" else "Offline", style = ScoreStyle.copy(fontSize = 26.sp), color = Palette.Accent) }
                }
            }
            if (id in TrendingPack) TrendingGoalCard(info, s.bests)
            SectionHeader("Mode")
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GameMode.entries.filter { it.selectable }.forEach { m -> SelectChip(m.label, mode == m, { mode = m }) }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                when (mode) {
                    GameMode.CLASSIC -> "The game's natural rules. Beat your record."
                    GameMode.TIME_ATTACK_30, GameMode.TIME_ATTACK_60 -> "Score as much as you can before the clock runs out."
                    GameMode.ENDLESS -> "No clock. Keeps getting harder until you fail."
                    else -> ""
                },
                style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted,
            )
            SectionHeader("How to play")
            info.instructions.forEachIndexed { i, line ->
                Row(Modifier.padding(vertical = 5.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(info.accent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = info.accent)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(line, style = MaterialTheme.typography.bodyMedium)
                }
            }
            SectionHeader("Leaderboard", action = "See all", onAction = { onLeaderboard(id) })
            if (top.isEmpty()) Text(if (online) "No scores yet — be the first." else "Global rankings appear when you're online.", style = MaterialTheme.typography.bodyMedium, color = Palette.TextMuted)
            top.forEach { e ->
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    RankBadge(e.rank, Modifier.width(40.dp))
                    Avatar(e.avatarId, 32.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(asTyped("${flagEmoji(e.countryCode)}  ${e.username}"), Modifier.weight(1f), maxLines = 1, color = if (e.isMe) Palette.Secondary else Palette.Text)
                    Text(formatScore(e.score), style = ScoreStyle.copy(fontSize = 16.sp))
                }
            }
            Spacer(Modifier.height(24.dp))
            if (TrendingPack.isUnlocked(id, s.bests)) {
                GradientButton("Play ${mode.label}", { onPlay(id, mode) }, Modifier.fillMaxWidth().padding(bottom = 24.dp), icon = Icons.Rounded.PlayArrow, height = 60.dp)
            } else {
                GhostButton(TrendingPack.lockHint(id, s.bests), {}, Modifier.fillMaxWidth().padding(bottom = 24.dp), icon = Icons.Rounded.Lock)
            }
        }
    }
}

/** Goal and lock status for a Trending pack game on its detail screen. */
@Composable
private fun TrendingGoalCard(info: GameInfo, bests: Map<String, Int>) {
    val goal = TrendingPack.goal(info.id)
    val best = TrendingPack.best(bests, info.id)
    val unlocked = TrendingPack.isUnlocked(info.id, bests)
    val reached = TrendingPack.isCleared(bests, info.id)
    Card(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(info.accent.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                Icon(if (unlocked) Icons.Rounded.LocalFireDepartment else Icons.Rounded.Lock, null, tint = info.accent)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        !unlocked -> "Locked · ${TrendingPack.TITLE} pack"
                        reached -> "Goal reached"
                        else -> "${TrendingPack.TITLE} goal: ${formatScore(goal)} ${info.scoreUnit}"
                    },
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    when {
                        !unlocked -> TrendingPack.lockHint(info.id, bests) + ". Goals count in any mode."
                        reached -> "Nice! This one counts towards opening the rest of the pack."
                        else -> "Score ${formatScore(goal)} in any mode to open the next Trending game." + (best?.let { " Best so far ${formatScore(it)}." } ?: "")
                    },
                    style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted,
                )
            }
        }
    }
}
