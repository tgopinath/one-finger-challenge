package com.gopinath.onefinger.ui.screens.play

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PeopleAlt
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.gopinath.onefinger.AppContainer
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.data.repo.RunSummary
import com.gopinath.onefinger.ui.components.GhostButton
import com.gopinath.onefinger.ui.components.GradientButton
import com.gopinath.onefinger.ui.components.Pill
import com.gopinath.onefinger.ui.components.CharacterIcon
import com.gopinath.onefinger.domain.Ladder
import com.gopinath.onefinger.domain.TrendingPack
import com.gopinath.onefinger.games.GameCatalog
import com.gopinath.onefinger.ui.components.GameArt
import com.gopinath.onefinger.ui.components.formatScore
import com.gopinath.onefinger.ui.share.ShareCard
import com.gopinath.onefinger.ui.theme.Palette
import com.gopinath.onefinger.ui.theme.ScoreStyle
import kotlinx.coroutines.launch
import kotlin.random.Random

@Composable
fun PlayScreen(c: AppContainer, vm: PlayViewModel, onHome: () -> Unit, onLeaderboard: () -> Unit, onNextLevel: (Int) -> Unit = {}) {
    val context = LocalContext.current
    val measurer = rememberTextMeasurer()
    val scope = rememberCoroutineScope()
    val phase = vm.phase

    // Frame loop: runs only while playing. dt is measured from vsync timestamps.
    LaunchedEffect(phase) {
        if (phase != PlayViewModel.Phase.Playing) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                vm.tick(((now - last) / 1_000_000L).coerceAtLeast(0))
                last = now
            }
        }
    }

    // Auto-pause when the app goes to the background.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) vm.pause() }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }

    DisposableEffect(Unit) {
        c.sound.startMusic()
        onDispose { c.sound.stopMusic() }
    }

    BackHandler(enabled = phase == PlayViewModel.Phase.Playing || phase is PlayViewModel.Phase.Countdown) { vm.pause() }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        Canvas(
            Modifier
                .fillMaxSize()
                .onSizeChanged { vm.onSize(it.width.toFloat(), it.height.toFloat()) }
                .pointerInput(Unit) {
                    // React on finger-down, not on release: that is what feels instant.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (vm.phase == PlayViewModel.Phase.Playing) vm.tap(down.position.x, down.position.y) else vm.earlyTap()
                    }
                },
        ) {
            vm.frame.longValue // read in draw phase → redraw every frame without recomposition
            if (vm.logic.width > 0f) vm.info.render(this, vm.logic, measurer)
        }

        Hud(vm, onPause = vm::pause)

        when (phase) {
            PlayViewModel.Phase.Preparing, PlayViewModel.Phase.Finishing -> Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Palette.Primary)
            }
            is PlayViewModel.Phase.Countdown -> CountdownOverlay(phase.n, vm)
            PlayViewModel.Phase.Paused -> PauseOverlay(onResume = vm::resume, onQuit = onHome)
            is PlayViewModel.Phase.Over -> GameOverOverlay(
                c, vm, phase.summary,
                onRetry = vm::retry,
                onHome = onHome,
                onLeaderboard = onLeaderboard,
                onNextLevel = onNextLevel,
                onShare = {
                    scope.launch {
                        val s = phase.summary
                        val link = vm.challengeLink(s)
                        val bmp = ShareCard.render(vm.info, s.record.score, s.ranks["alltime"], c.store.current.profile.username, s.isNewBest)
                        ShareCard.share(context, bmp, "I scored ${formatScore(s.record.score)} in ${vm.info.title} on One Finger Challenge. Beat me: $link")
                    }
                },
                onChallenge = {
                    scope.launch {
                        val s = phase.summary
                        val link = vm.challengeLink(s)
                        ShareCard.shareText(context, "I challenge you! Beat my ${formatScore(s.record.score)} in ${vm.info.title} — same layout, one finger: $link")
                    }
                },
            )
            PlayViewModel.Phase.Playing -> Unit
        }
    }
}

@Composable
private fun Hud(vm: PlayViewModel, onPause: () -> Unit) {
    val hud = run { vm.hudScore; vm.logic.hud }
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(formatScore(vm.hudScore), style = ScoreStyle.copy(fontSize = 40.sp), color = Color.White)
            hud.label?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f)) }
            vm.ladderTargets?.let { t ->
                val stars = t.stars(vm.hudScore)
                Text("Goal ${formatScore(t.one)} · " + "★".repeat(stars) + "☆".repeat(3 - stars), style = MaterialTheme.typography.labelMedium, color = Palette.Accent)
            }
        }
        // The timer reads frame state so it updates every frame.
        val frame = vm.frame.longValue
        val live = remember(frame) { vm.logic.hud }
        live.timeLeftMs?.let { ms ->
            val urgent = ms <= 5_000
            Text(
                "%d.%d".format(ms / 1000, (ms % 1000) / 100),
                style = ScoreStyle.copy(fontSize = 22.sp),
                color = if (urgent) Palette.Danger else Color.White,
                modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color.Black.copy(alpha = 0.3f)).padding(horizontal = 10.dp, vertical = 4.dp),
            )
            Spacer(Modifier.width(10.dp))
        }
        live.lives?.let { lives ->
            Row(Modifier.padding(end = 8.dp)) {
                repeat(live.maxLives ?: lives) { i ->
                    Icon(Icons.Rounded.Favorite, null, tint = if (i < lives) Palette.Danger else Color.White.copy(alpha = 0.2f), modifier = Modifier.size(18.dp))
                }
            }
        }
        IconButton(onClick = onPause, modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.3f))) {
            Icon(Icons.Rounded.Pause, "Pause", tint = Color.White)
        }
    }
}

@Composable
private fun CountdownOverlay(n: Int, vm: PlayViewModel) {
    val scale = remember(n) { Animatable(1.6f) }
    LaunchedEffect(n) { scale.animateTo(1f, tween(380)) }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(vm.info.title, style = MaterialTheme.typography.titleLarge, color = Color.White.copy(alpha = 0.8f))
            val lv = vm.ladder
            if (lv != null) Pill("Level ${lv.number} · goal ${formatScore(vm.ladderTargets?.one ?: 0)}", Palette.Accent, Modifier.padding(top = 6.dp))
            else if (vm.mode != GameMode.CLASSIC) Pill(vm.mode.label, Palette.Secondary, Modifier.padding(top = 6.dp))
            Text(
                "$n", style = ScoreStyle.copy(fontSize = 140.sp), color = Color.White,
                modifier = Modifier.padding(vertical = 12.dp).graphicsLayer(scaleX = scale.value, scaleY = scale.value),
            )
            Text(vm.info.instructions.first(), style = MaterialTheme.typography.bodyLarge, color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 40.dp))
        }
    }
}

@Composable
private fun PauseOverlay(onResume: () -> Unit, onQuit: () -> Unit) {
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.7f)), contentAlignment = Alignment.Center) {
        Column(Modifier.padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("Paused", style = MaterialTheme.typography.displaySmall)
            Text("Resume restarts a short countdown.", style = MaterialTheme.typography.bodyMedium, color = Palette.TextMuted)
            Spacer(Modifier.height(8.dp))
            GradientButton("Resume", onResume, Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow)
            GhostButton("Quit run", onQuit, Modifier.fillMaxWidth(), icon = Icons.Rounded.Home)
        }
    }
}

@Composable
private fun GameOverOverlay(
    c: AppContainer,
    vm: PlayViewModel,
    s: RunSummary,
    onRetry: () -> Unit,
    onHome: () -> Unit,
    onLeaderboard: () -> Unit,
    onNextLevel: (Int) -> Unit,
    onShare: () -> Unit,
    onChallenge: () -> Unit,
) {
    val ladder = vm.ladderOutcome
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val counted = remember { Animatable(0f) }
    LaunchedEffect(s) { counted.animateTo(s.record.score.toFloat(), tween(900)) }
    Box(Modifier.fillMaxSize().background(Palette.Background.copy(alpha = 0.94f))) {
        if (s.isNewBest || (s.challenge != null && (s.challenge.myScore ?: 0) > s.challenge.targetScore)) Confetti()
        AnimatedVisibility(visible, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut()) {
            Column(
                Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(24.dp))
                Text(vm.info.title.uppercase(), style = MaterialTheme.typography.labelLarge, color = vm.info.accent)
                if (ladder != null) Text("Level ${ladder.level} of ${Ladder.SIZE}", style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                else if (vm.mode != GameMode.CLASSIC) Text(vm.mode.label, style = MaterialTheme.typography.bodySmall, color = Palette.TextMuted)
                Spacer(Modifier.height(8.dp))
                if (s.isNewBest) Pill("New personal best", Palette.Accent, filled = true)
                Text(formatScore(counted.value.toInt()), style = ScoreStyle.copy(fontSize = 84.sp), color = Color.White)
                Text(vm.info.scoreUnit, style = MaterialTheme.typography.titleMedium, color = Palette.TextMuted)
                Spacer(Modifier.height(16.dp))
                if (ladder != null) {
                    LadderResult(ladder)
                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ResultTile("Personal best", formatScore(s.best), Modifier.weight(1f))
                    ResultTile("Global rank", s.ranks["alltime"]?.let { "#" + formatScore(it) } ?: "—", Modifier.weight(1f), Palette.Secondary)
                    ResultTile("Improvement", if (s.improvement > 0 && s.isNewBest) "+" + formatScore(s.improvement) else "—", Modifier.weight(1f), Palette.Success)
                }
                if (vm.mode == GameMode.DAILY) s.ranks["daily"]?.let {
                    Spacer(Modifier.height(10.dp))
                    Text("Today's challenge rank: #${formatScore(it)}", style = MaterialTheme.typography.titleMedium, color = Palette.Accent)
                }
                s.challenge?.let { ch ->
                    Spacer(Modifier.height(14.dp))
                    ChallengeResult(you = s.record.score, them = ch.targetScore, theirName = ch.fromName)
                }
                val highlights = vm.logic.result().highlights
                if (highlights.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    Text(highlights.joinToString("  ·  "), style = MaterialTheme.typography.bodyMedium, color = Palette.TextMuted, textAlign = TextAlign.Center)
                }
                if (s.coinsAwarded > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text("+${s.coinsAwarded} coins", style = MaterialTheme.typography.titleMedium, color = Palette.Accent)
                }
                s.newAchievements.forEach {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.Primary.copy(alpha = 0.18f)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.EmojiEvents, null, tint = Palette.Accent)
                        Spacer(Modifier.width(10.dp))
                        Column { Text("Achievement unlocked", style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted); Text(it.title, style = MaterialTheme.typography.titleMedium) }
                    }
                }
                vm.packUnlocked.forEach { id ->
                    val g = GameCatalog[id]
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(g.accent.copy(alpha = 0.18f)).padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GameArt(g, Modifier.size(44.dp).clip(RoundedCornerShape(12.dp)), animate = false)
                        Spacer(Modifier.width(10.dp))
                        Column { Text("New Trending game unlocked", style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted); Text(g.title, style = MaterialTheme.typography.titleMedium) }
                    }
                }
                if (vm.gameId in TrendingPack && ladder == null) {
                    val goal = TrendingPack.goal(vm.gameId)
                    val reached = TrendingPack.isCleared(c.store.current.bests, vm.gameId)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        if (reached) "Trending goal reached ($goal ${vm.info.scoreUnit})" else "Trending goal: ${formatScore(goal)} ${vm.info.scoreUnit} — reach it to open the next game",
                        style = MaterialTheme.typography.bodySmall, color = if (reached) Palette.Success else Palette.TextMuted, textAlign = TextAlign.Center,
                    )
                }
                s.note?.let {
                    Spacer(Modifier.height(10.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = Palette.TextFaint, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(24.dp))
                if (ladder != null) {
                    if (ladder.bestStars > 0 && ladder.level < Ladder.SIZE) {
                        GradientButton("Next level", { onNextLevel(ladder.level + 1) }, Modifier.fillMaxWidth(), icon = Icons.Rounded.PlayArrow, height = 60.dp)
                        Spacer(Modifier.height(10.dp))
                        GhostButton(if (ladder.stars < 3) "Retry for more stars" else "Play again", onRetry, Modifier.fillMaxWidth(), icon = Icons.Rounded.Refresh)
                    } else {
                        GradientButton("Try again", onRetry, Modifier.fillMaxWidth(), icon = Icons.Rounded.Refresh, height = 60.dp)
                    }
                    Spacer(Modifier.height(10.dp))
                    GhostButton("Back to the ladder", onHome, Modifier.fillMaxWidth(), icon = Icons.Rounded.Home)
                } else {
                GradientButton("Play again", onRetry, Modifier.fillMaxWidth(), icon = Icons.Rounded.Refresh, height = 60.dp)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    GhostButton("Challenge", onChallenge, Modifier.weight(1f), icon = Icons.Rounded.PeopleAlt)
                    GhostButton("Share", onShare, Modifier.weight(1f), icon = Icons.Rounded.Share)
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    GhostButton("Home", onHome, Modifier.weight(1f), icon = Icons.Rounded.Home)
                    GhostButton("Rankings", onLeaderboard, Modifier.weight(1f), icon = Icons.Rounded.EmojiEvents)
                }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

@Composable
private fun LadderResult(o: PlayViewModel.LadderOutcome) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (o.stars > 0) Palette.Success.copy(alpha = 0.15f) else Palette.Danger.copy(alpha = 0.12f)).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("★".repeat(o.stars) + "☆".repeat(3 - o.stars), style = ScoreStyle.copy(fontSize = 40.sp), color = Palette.Accent)
        Text(if (o.stars > 0) "Level ${o.level} cleared" else "Goal not reached", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ResultTile("★ goal", formatScore(o.targets.one), Modifier.weight(1f))
            ResultTile("★★", formatScore(o.targets.two), Modifier.weight(1f))
            ResultTile("★★★", formatScore(o.targets.three), Modifier.weight(1f))
        }
    }
    o.unlocked.forEach { ch ->
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Palette.Primary.copy(alpha = 0.18f)).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CharacterIcon(ch, 44.dp)
            Spacer(Modifier.width(10.dp))
            Column { Text("New character unlocked", style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted); Text(ch.name, style = MaterialTheme.typography.titleMedium) }
        }
    }
}

@Composable
private fun ResultTile(label: String, value: String, modifier: Modifier, color: Color = Color.White) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(Palette.Surface).padding(vertical = 14.dp, horizontal = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = ScoreStyle.copy(fontSize = 20.sp), color = color, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = Palette.TextMuted, maxLines = 1)
    }
}

@Composable
private fun ChallengeResult(you: Int, them: Int, theirName: String) {
    val won = you > them
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if (won) Palette.Success.copy(alpha = 0.15f) else Palette.Danger.copy(alpha = 0.12f)).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(if (won) "You beat $theirName!" else if (you == them) "A tie with $theirName" else "$theirName wins this time", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(formatScore(you), style = ScoreStyle.copy(fontSize = 28.sp)); Text("You", style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted) }
            Text("vs", style = MaterialTheme.typography.titleMedium, color = Palette.TextMuted, modifier = Modifier.align(Alignment.CenterVertically))
            Column(horizontalAlignment = Alignment.CenterHorizontally) { Text(formatScore(them), style = ScoreStyle.copy(fontSize = 28.sp)); Text(theirName, style = MaterialTheme.typography.labelMedium, color = Palette.TextMuted) }
        }
    }
}

/** Celebration confetti for a new record. */
@Composable
private fun Confetti() {
    val pieces = remember { List(90) { floatArrayOf(Random.nextFloat(), Random.nextFloat() * -1f, Random.nextFloat() * 0.6f + 0.4f, Random.nextFloat() * 360f, Random.nextInt(5).toFloat()) } }
    val t = remember { Animatable(0f) }
    LaunchedEffect(Unit) { t.animateTo(1f, tween(2800)) }
    val colors = listOf(Palette.Primary, Palette.Secondary, Palette.Accent, Palette.Success, Color(0xFFF472B6))
    Canvas(Modifier.fillMaxSize()) {
        val p = t.value
        for (f in pieces) {
            val x = f[0] * size.width + kotlin.math.sin((p * 10 + f[3]).toDouble()).toFloat() * 30f
            val y = (f[1] + p * 1.6f * f[2]) * size.height
            if (y < -20 || y > size.height) continue
            drawRect(colors[f[4].toInt()].copy(alpha = 1f - p * 0.6f), Offset(x, y), androidx.compose.ui.geometry.Size(14f, 22f))
        }
    }
}
