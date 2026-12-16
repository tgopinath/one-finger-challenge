package com.gopinath.onefinger.ui.screens.ladder

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gopinath.onefinger.AppContainer
import com.gopinath.onefinger.domain.Characters
import com.gopinath.onefinger.domain.Ladder
import com.gopinath.onefinger.games.GameCatalog
import com.gopinath.onefinger.ui.components.Card
import com.gopinath.onefinger.ui.components.CharacterIcon
import com.gopinath.onefinger.ui.components.GhostButton
import com.gopinath.onefinger.ui.components.GradientButton
import com.gopinath.onefinger.ui.components.TopBar
import com.gopinath.onefinger.ui.theme.Palette
import com.gopinath.onefinger.ui.theme.ScoreStyle
import kotlinx.coroutines.launch

/** The 1000-level ladder: levels open one after another; each needs a score goal. */
@Composable
fun LadderScreen(c: AppContainer, onBack: () -> Unit, onPlayLevel: (Ladder.Level) -> Unit, onCharacters: () -> Unit) {
    val s by c.store.state.collectAsState()
    val cleared = Ladder.cleared(s.ladderStars)
    val totalStars = s.ladderStars.values.sum()
    val next = (cleared + 1).coerceAtMost(Ladder.SIZE)
    val grid = rememberLazyGridState()
    LaunchedEffect(Unit) { if (next > 12) grid.scrollToItem(next - 8) }
    val hero = Characters.effective(s.character, cleared)
    val nextUnlock = Characters.all.firstOrNull { it.unlockLevel > cleared }

    Column(Modifier.fillMaxSize()) {
        TopBar("Level Ladder", onBack)
        LazyVerticalGrid(
            GridCells.Adaptive(64.dp), state = grid,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Card(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CharacterIcon(hero, 56.dp, Modifier.clickable(onClick = onCharacters))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("$cleared / ${Ladder.SIZE} cleared", style = MaterialTheme.typography.titleLarge)
                                Text("★ $totalStars of ${Ladder.SIZE * 3}", style = MaterialTheme.typography.bodyMedium, color = Palette.Accent)
                                nextUnlock?.let { Text("Clear level ${it.unlockLevel} to unlock ${it.name}", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted) }
                            }
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "1000 generated levels across five games. Every goal was set from a reference run on the same layout, and all 1000 are checked by automated replays.",
                            style = MaterialTheme.typography.bodySmall, color = Palette.TextFaint,
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GradientButton("Play level $next", { onPlayLevel(Ladder.level(next)) }, Modifier.weight(1f), icon = Icons.Rounded.PlayArrow, height = 48.dp)
                            GhostButton("Characters", onCharacters, Modifier.weight(1f))
                        }
                    }
                }
            }
            items((1..Ladder.SIZE).toList(), key = { it }) { n ->
                val open = Ladder.isOpen(s.ladderStars, n)
                val stars = s.ladderStars[n.toString()] ?: 0
                val info = GameCatalog[Ladder.level(n).game]
                Box(
                    Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp))
                        .background(if (open) info.accent.copy(alpha = if (stars > 0) 0.35f else 0.18f) else Palette.Surface)
                        .then(if (n == next) Modifier.border(2.dp, Palette.Accent, RoundedCornerShape(16.dp)) else Modifier)
                        .clickable(enabled = open) { onPlayLevel(Ladder.level(n)) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (!open) Icon(Icons.Rounded.Lock, "Locked level $n", tint = Palette.TextFaint)
                    else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("$n", style = ScoreStyle.copy(fontSize = 18.sp), color = Color.White)
                        Text("★".repeat(stars) + "☆".repeat(3 - stars), style = MaterialTheme.typography.labelSmall, color = Palette.Accent)
                    }
                }
            }
        }
    }
}

/** Pick a character. Characters unlock by clearing ladder levels; none can be bought. */
@Composable
fun CharactersScreen(c: AppContainer, onBack: () -> Unit) {
    val s by c.store.state.collectAsState()
    val cleared = Ladder.cleared(s.ladderStars)
    val selected = Characters.effective(s.character, cleared)
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize()) {
        TopBar("Characters", onBack)
        Text(
            "Your character runs in Jump or Die and rolls in Ball Escape. Unlock more by climbing the Level Ladder.",
            style = MaterialTheme.typography.bodyMedium, color = Palette.TextMuted, modifier = Modifier.padding(horizontal = 20.dp),
        )
        LazyVerticalGrid(
            GridCells.Adaptive(104.dp), contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(Characters.all, key = { it.id }) { ch ->
                val unlocked = Characters.isUnlocked(ch, cleared)
                val isSel = ch.id == selected.id
                Column(
                    Modifier.clip(RoundedCornerShape(18.dp)).background(Palette.Surface)
                        .then(if (isSel) Modifier.border(2.dp, Palette.Secondary, RoundedCornerShape(18.dp)) else Modifier)
                        .clickable(enabled = unlocked && !isSel) { scope.launch { c.store.update { it.copy(character = ch.id) } } }
                        .padding(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    CharacterIcon(ch, 72.dp, locked = !unlocked)
                    Text(ch.name, style = MaterialTheme.typography.titleSmall)
                    Text(
                        when { isSel -> "Selected"; unlocked -> ch.blurb; else -> "Clear level ${ch.unlockLevel}" },
                        style = MaterialTheme.typography.labelSmall, color = if (isSel) Palette.Secondary else Palette.TextMuted,
                        textAlign = TextAlign.Center, maxLines = 2,
                    )
                }
            }
        }
    }
}
