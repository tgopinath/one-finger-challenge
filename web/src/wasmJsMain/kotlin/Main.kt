@file:OptIn(ExperimentalComposeUiApi::class, ExperimentalWasmJsInterop::class)

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ComposeViewport
import com.gopinath.onefinger.core.engine.GameConfig
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameLogic
import com.gopinath.onefinger.core.engine.RunResult
import com.gopinath.onefinger.core.engine.RunStatus
import com.gopinath.onefinger.games.GameCatalog
import com.gopinath.onefinger.games.GameInfo
import kotlinx.coroutines.delay
import kotlin.random.Random

private fun load(key: String): String? = js("{ try { return localStorage.getItem(key); } catch (e) { return null; } }")
private fun save(key: String, value: String): Unit = js("{ try { localStorage.setItem(key, value); } catch (e) {} }")
private fun jsPlay(name: String): Unit = js("window.ofcPlay(name)")
private fun removeLoader(): Unit = js("{ var l = document.getElementById('load'); if (l) l.remove(); }")
private fun pageHidden(): Boolean = js("document.hidden")

private val Bg = Color(0xFF101116)
private val Surface = Color(0xFF1B1D26)
private val Primary = Color(0xFF8B5CF6)
private val Muted = Color(0xFFA1A1AA)
private val Gold = Color(0xFFFBBF24)

private fun best(g: GameInfo) = load("ofc.best.${g.id.key}")?.toIntOrNull() ?: 0

private object Sound {
    var on by mutableStateOf(load("ofc.sound") != "off")
    fun toggle() { on = !on; save("ofc.sound", if (on) "on" else "off") }
    fun play(name: String) { if (on) jsPlay(name) }
    fun play(e: GameEvent) = play(
        when (e) {
            GameEvent.LevelUp -> "level"
            else -> e.name.lowercase()
        },
    )
}

fun main() {
    ComposeViewport("app") {
        LaunchedEffect(Unit) { removeLoader() }
        Box(Modifier.fillMaxSize().background(Bg), Alignment.TopCenter) {
            var open by remember { mutableStateOf<GameInfo?>(null) }
            // Phone-shaped play area on wide screens, full width on phones.
            val game = open
            if (game == null) Menu { open = it } else key(game.id) {
                Box(Modifier.widthIn(max = 520.dp).fillMaxSize()) { Play(game) { open = null } }
            }
        }
    }
}

@Composable
private fun Label(
    text: String, size: Int = 14, color: Color = Color.White, weight: FontWeight = FontWeight.Medium,
    align: TextAlign = TextAlign.Start, modifier: Modifier = Modifier, maxLines: Int = Int.MAX_VALUE,
) = BasicText(text, modifier, TextStyle(color = color, fontSize = size.sp, lineHeight = (size * 1.35f).sp, fontWeight = weight, textAlign = align), maxLines = maxLines)

@Composable
private fun Btn(text: String, modifier: Modifier = Modifier, primary: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(16.dp)).background(if (primary) Primary else Color(0xFF2E3140))
            .clickable(role = Role.Button) { Sound.play("tap"); onClick() }.heightIn(min = 48.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        Alignment.Center,
    ) { Label(text, 16, weight = FontWeight.Bold) }
}

@Composable
private fun Menu(onOpen: (GameInfo) -> Unit) {
    LazyVerticalGrid(
        GridCells.Adaptive(158.dp), Modifier.widthIn(max = 1000.dp).fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label("One Finger Challenge", 26, weight = FontWeight.Black)
                    Label("${GameCatalog.all.size} games. One finger. One chance.", 14, Muted)
                }
                Btn(if (Sound.on) "Sound on" else "Sound off", primary = false) { Sound.toggle() }
            }
        }
        items(GameCatalog.all, key = { it.id.key }) { g ->
            Column(
                Modifier.clip(RoundedCornerShape(20.dp)).background(Surface).clickable(role = Role.Button) { Sound.play("tap"); onOpen(g) },
            ) {
                Canvas(Modifier.fillMaxWidth().aspectRatio(1.25f).clipToBounds().background(Brush.linearGradient(listOf(g.accent.copy(alpha = .55f), g.accent2.copy(alpha = .3f))))) {
                    g.thumbnail(this, 0.4f)
                }
                Column(Modifier.padding(12.dp)) {
                    Label(g.title, 15, weight = FontWeight.Bold, maxLines = 1)
                    val b = best(g)
                    Label(if (b > 0) "Best $b ${g.scoreUnit}" else g.category.label, 12, if (b > 0) Gold else Muted)
                }
            }
        }
    }
}

private enum class Phase { Ready, Count, Playing, Paused, Over }

@Composable
private fun Play(info: GameInfo, onExit: () -> Unit) {
    val measurer = rememberTextMeasurer(64)
    val logic: GameLogic = remember { info.create() }
    var phase by remember { mutableStateOf(Phase.Ready) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    var frame by remember { mutableLongStateOf(0L) }
    var count by remember { mutableIntStateOf(3) }
    var started by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<RunResult?>(null) }
    var previousBest by remember { mutableIntStateOf(best(info)) }

    fun drain() = logic.drainEvents().forEach(Sound::play)
    fun over() {
        val r = logic.result()
        previousBest = best(info)
        if (r.score > previousBest) save("ofc.best.${info.id.key}", r.score.toString())
        result = r
        phase = Phase.Over
    }

    LaunchedEffect(phase) {
        when (phase) {
            Phase.Count -> {
                for (n in 3 downTo 1) { count = n; Sound.play("count"); delay(550) }
                Sound.play("go")
                if (!started) {
                    logic.start(size.width.toFloat(), size.height.toFloat(), GameConfig(seed = Random.nextLong()))
                    started = true
                }
                phase = Phase.Playing
            }
            Phase.Playing -> {
                var last = withFrameMillis { it }
                while (phase == Phase.Playing) {
                    val now = withFrameMillis { it }
                    if (pageHidden() || now - last > 1000) { phase = Phase.Paused; break }
                    logic.update(now - last)
                    last = now
                    frame++
                    drain()
                    if (logic.status == RunStatus.Over) { delay(450); over() }
                }
            }
            else -> {}
        }
    }

    Column(Modifier.fillMaxSize()) {
        // The bar sits above the canvas so a tap on it never counts as a move.
        Row(Modifier.fillMaxWidth().height(60.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            frame
            val hud = if (started) logic.hud else null
            Btn(if (phase == Phase.Playing) "Pause" else "Games", primary = false) { if (phase == Phase.Playing) phase = Phase.Paused else onExit() }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Label((hud?.score ?: 0).toString(), 24, weight = FontWeight.Black)
                hud?.label?.let { Label(it, 11, Muted, maxLines = 1) }
            }
            Column(Modifier.width(84.dp), horizontalAlignment = Alignment.End) {
                hud?.timeLeftMs?.let { Label("${(it + 999) / 1000}s", 16, Gold, FontWeight.Bold) }
                hud?.lives?.let { Label("Lives $it", 13, Color(0xFFF87171), FontWeight.Bold) }
            }
        }
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds()) {
            Canvas(
                Modifier.fillMaxSize()
                    // Games lay themselves out once, so a resize or rotation restarts the run.
                    .onSizeChanged { if (started && it != size && phase != Phase.Over) { started = false; phase = Phase.Ready }; size = it }
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            if (phase == Phase.Playing) { logic.onTap(down.position.x, down.position.y); drain() }
                        }
                    },
            ) {
                frame
                if (started) info.render(this, logic, measurer)
            }
            when (phase) {
                Phase.Ready -> Panel {
                    Label(info.title, 28, weight = FontWeight.Black, align = TextAlign.Center)
                    Label(info.tagline, 15, Muted, align = TextAlign.Center)
                    Column(Modifier.widthIn(max = 380.dp), Arrangement.spacedBy(6.dp)) { info.instructions.forEach { Label("•  $it", 14) } }
                    Btn("Start", Modifier.fillMaxWidth()) { phase = Phase.Count }
                    Btn("All games", Modifier.fillMaxWidth(), false, onExit)
                }
                Phase.Count -> Box(Modifier.fillMaxSize().background(Bg.copy(alpha = .6f)), Alignment.Center) { Label("$count", 96, weight = FontWeight.Black) }
                Phase.Paused -> Panel {
                    Label("Paused", 28, weight = FontWeight.Black)
                    Btn("Resume", Modifier.fillMaxWidth()) { phase = Phase.Count }
                    Btn("Restart", Modifier.fillMaxWidth(), false) { started = false; phase = Phase.Count }
                    Btn("All games", Modifier.fillMaxWidth(), false, onExit)
                }
                Phase.Over -> Panel {
                    // Ignore the last frantic taps of the run, so they cannot press a button here.
                    var armed by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) { delay(500); armed = true }
                    val r = result
                    val score = r?.score ?: 0
                    Label(if (score > previousBest) "New best!" else "Game over", 22, if (score > previousBest) Gold else Color.White, FontWeight.Black)
                    Label("$score ${info.scoreUnit}", 44, weight = FontWeight.Black)
                    Label("Best ${maxOf(score, previousBest)}", 14, Muted)
                    r?.highlights?.forEach { Label(it, 13, Muted) }
                    Btn("Play again", Modifier.fillMaxWidth()) { if (armed) { started = false; phase = Phase.Count } }
                    if (logic.canContinue) Btn("Continue this run", Modifier.fillMaxWidth(), false) { if (armed) { logic.continueRun(); phase = Phase.Count } }
                    Btn("All games", Modifier.fillMaxWidth(), false) { if (armed) onExit() }
                }
                Phase.Playing -> {}
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Bg.copy(alpha = .82f)).pointerInput(Unit) { awaitEachGesture { awaitFirstDown().consume() } }.padding(20.dp), Alignment.Center) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(Surface).padding(24.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally, content,
        )
    }
}
