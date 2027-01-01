package com.gopinath.onefinger.ui.screens.leaderboard

import com.baniantree.lang.asTyped
import com.baniantree.lang.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import com.baniantree.lang.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.onefinger.AppContainer
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.data.model.BoardEntry
import com.gopinath.onefinger.data.remote.BoardScope
import com.gopinath.onefinger.domain.Periods
import com.gopinath.onefinger.games.GameCatalog
import com.gopinath.onefinger.ui.components.Avatar
import com.gopinath.onefinger.ui.components.Banner
import com.gopinath.onefinger.ui.components.EmptyState
import com.gopinath.onefinger.ui.components.RankBadge
import com.gopinath.onefinger.ui.components.SelectChip
import com.gopinath.onefinger.ui.components.flagEmoji
import com.gopinath.onefinger.ui.components.formatScore
import com.gopinath.onefinger.ui.theme.Palette
import com.gopinath.onefinger.ui.theme.ScoreStyle
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

class LeaderboardViewModel(private val c: AppContainer, initialGame: GameId) : ViewModel() {
    var game by mutableStateOf(initialGame); private set
    var mode by mutableStateOf(GameMode.CLASSIC); private set
    var scope by mutableStateOf(BoardScope.Global); private set
    var period by mutableStateOf(Periods.Period.ALL_TIME); private set
    var entries by mutableStateOf<List<BoardEntry>>(emptyList()); private set
    var myRank by mutableStateOf<Int?>(null); private set
    var myScore by mutableStateOf<Int?>(null); private set
    var online by mutableStateOf(true); private set
    var loading by mutableStateOf(false); private set
    private var cursor: Any? = null
    private var job: Job? = null

    init { reload() }

    fun select(game: GameId = this.game, mode: GameMode = this.mode, scope: BoardScope = this.scope, period: Periods.Period = this.period) {
        this.game = game; this.mode = mode; this.scope = scope; this.period = period
        reload()
    }

    private fun reload() {
        job?.cancel()
        entries = emptyList(); cursor = null; myRank = null; myScore = null
        job = viewModelScope.launch { fetch() }
    }

    fun loadMore() {
        if (loading || cursor == null) return
        job = viewModelScope.launch { fetch() }
    }

    private suspend fun fetch() {
        loading = true
        val page = c.leaderboards.load(game, mode, period, scope, cursor)
        entries = entries + page.entries
        cursor = page.nextCursor
        myRank = page.myRank ?: myRank
        myScore = page.myScore ?: myScore
        online = page.online
        loading = false
    }
}

@Composable
fun LeaderboardScreen(vm: LeaderboardViewModel, me: String) {
    val list = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= list.layoutInfo.totalItemsCount - 5 } ?: false } }
    LaunchedEffect(list) { snapshotFlow { nearEnd }.distinctUntilChanged().filter { it }.collect { vm.loadMore() } }
    val podium = vm.entries.take(3)
    val rest = vm.entries.drop(3)
    val meVisible = vm.entries.any { it.isMe }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = list, contentPadding = PaddingValues(bottom = 96.dp)) {
            item {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    Text("Leaderboard", style = MaterialTheme.typography.headlineLarge)
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GameCatalog.all.forEach { g -> SelectChip(g.title, vm.game == g.id, { vm.select(game = g.id) }) }
                    }
                }
                PrimaryTabRow(selectedTabIndex = vm.scope.ordinal, containerColor = Color.Transparent, contentColor = Palette.Text) {
                    BoardScope.entries.forEach { sc -> Tab(selected = vm.scope == sc, onClick = { vm.select(scope = sc) }, text = { Text(sc.name) }) }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Periods.Period.entries.forEach { p -> SelectChip(p.label, vm.period == p, { vm.select(period = p) }) }
                    Spacer(Modifier.width(8.dp))
                    listOf(GameMode.CLASSIC, GameMode.TIME_ATTACK_30, GameMode.TIME_ATTACK_60, GameMode.ENDLESS, GameMode.DAILY).forEach { m -> SelectChip(m.label, vm.mode == m, { vm.select(mode = m) }) }
                }
                if (!vm.online) Banner("Global rankings need a connection. Showing your own scores on this device.", Modifier.padding(horizontal = 20.dp))
                if (vm.entries.isEmpty() && !vm.loading) EmptyState("No scores yet", "Finish a run in this mode to appear here.")
                if (podium.isNotEmpty()) Podium(podium)
            }
            items(rest, key = { it.uid + it.rank }) { e -> EntryRow(e) }
            if (vm.loading) item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Palette.Primary) } }
        }
        // The player's own position stays visible even when it's beyond the loaded page.
        if (vm.myRank != null && !meVisible && vm.myScore != null) {
            Box(Modifier.align(Alignment.BottomCenter).padding(12.dp)) {
                EntryRow(BoardEntry(vm.myRank!!, "", me, 0, "", vm.myScore!!, true), pinned = true)
            }
        }
    }
}

@Composable
private fun EntryRow(e: BoardEntry, pinned: Boolean = false) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 3.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp))
            .background(if (e.isMe) Palette.Primary.copy(alpha = if (pinned) 0.9f else 0.18f) else Palette.Surface)
            .then(if (e.isMe && !pinned) Modifier.border(1.dp, Palette.Primary, RoundedCornerShape(16.dp)) else Modifier)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RankBadge(e.rank, Modifier.width(56.dp))
        Avatar(e.avatarId, 36.dp)
        Spacer(Modifier.width(10.dp))
        Text(flagEmoji(e.countryCode), Modifier.padding(end = 6.dp))
        Text(asTyped(if (e.isMe) "${e.username} ${tr("(you)")}" else e.username), Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.titleSmall)
        Text(formatScore(e.score), style = ScoreStyle.copy(fontSize = 18.sp))
    }
}

@Composable
private fun Podium(top: List<BoardEntry>) {
    val order = listOfNotNull(top.getOrNull(1), top.getOrNull(0), top.getOrNull(2))
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.Bottom) {
        order.forEach { e ->
            val (color, height, size) = when (e.rank) {
                1 -> Triple(Palette.Gold, 130.dp, 76.dp)
                2 -> Triple(Palette.Silver, 100.dp, 62.dp)
                else -> Triple(Palette.Bronze, 80.dp, 56.dp)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(e.avatarId, size, ring = color)
                Spacer(Modifier.height(6.dp))
                Text(asTyped(e.username), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (e.isMe) Palette.Secondary else Palette.Text)
                Text("${flagEmoji(e.countryCode)} ${formatScore(e.score)}", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                Spacer(Modifier.height(8.dp))
                PodiumBlock(e.rank, color, height)
            }
        }
    }
}

@Composable
private fun PodiumBlock(rank: Int, color: Color, height: Dp) {
    Box(
        Modifier.fillMaxWidth(0.86f).height(height).clip(RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .background(Brush.verticalGradient(listOf(color.copy(alpha = 0.9f), color.copy(alpha = 0.25f)))),
        contentAlignment = Alignment.TopCenter,
    ) {
        Text("$rank", style = ScoreStyle.copy(fontSize = 40.sp), color = Color.Black.copy(alpha = 0.6f), modifier = Modifier.padding(top = 8.dp))
    }
}
