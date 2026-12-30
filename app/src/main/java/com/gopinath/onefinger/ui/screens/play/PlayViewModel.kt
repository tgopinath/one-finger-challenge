package com.gopinath.onefinger.ui.screens.play

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gopinath.onefinger.AppContainer
import com.gopinath.onefinger.core.engine.GameConfig
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.GameLogic
import com.gopinath.onefinger.core.engine.GameMode
import com.gopinath.onefinger.core.engine.RunStatus
import com.gopinath.onefinger.data.repo.RunSummary
import com.gopinath.onefinger.data.repo.RunTicket
import com.gopinath.onefinger.domain.Characters
import com.gopinath.onefinger.domain.Ladder
import com.gopinath.onefinger.domain.TrendingPack
import com.gopinath.onefinger.games.CharacterArt
import com.gopinath.onefinger.games.GameCatalog
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PlayViewModel(
    private val c: AppContainer,
    val gameId: GameId,
    val mode: GameMode,
    private val challengeId: String?,
    private val tournamentId: String?,
    private val tournamentSeed: Long?,
    /** Level Ladder level number, when this run is a ladder level. */
    val ladderLevel: Int? = null,
) : ViewModel() {

    data class LadderOutcome(val level: Int, val score: Int, val targets: Ladder.Targets, val stars: Int, val bestStars: Int, val unlocked: List<Characters.Character>)

    val ladder: Ladder.Level? = ladderLevel?.takeIf { mode == GameMode.LADDER && it in 1..Ladder.SIZE }?.let(Ladder::level)?.takeIf { it.game == gameId }
    var ladderTargets by mutableStateOf<Ladder.Targets?>(null)
        private set
    var ladderOutcome by mutableStateOf<LadderOutcome?>(null)
        private set
    /** Trending pack games opened by the run that just ended. */
    var packUnlocked by mutableStateOf<List<GameId>>(emptyList())
        private set

    sealed interface Phase {
        data object Preparing : Phase
        data class Countdown(val n: Int) : Phase
        data object Playing : Phase
        data object Paused : Phase
        data object Finishing : Phase
        data class Over(val summary: RunSummary) : Phase
    }

    val info = GameCatalog[gameId]
    var logic: GameLogic = info.create()
        private set
    var phase by mutableStateOf<Phase>(Phase.Preparing)
        private set
    /** Bumped every frame; only the Canvas draw phase reads it, so frames don't recompose UI. */
    val frame = mutableLongStateOf(0L)
    var hudScore by mutableIntStateOf(0)
        private set
    var message by mutableStateOf<String?>(null)

    private var ticket: RunTicket? = null
    private var width = 0f
    private var height = 0f
    private var countdownJob: Job? = null
    private var startedAt = 0L

    init {
        prepare()
    }

    private fun prepare() {
        phase = Phase.Preparing
        viewModelScope.launch {
            val challenge = challengeId?.let { id -> c.store.current.received.firstOrNull { it.id == id } }
            val lv = ladder
            // Ladder levels are local only: fixed seed, never sent to the server.
            ticket = if (lv != null) RunTicket(gameId, mode, lv.seed, null) else c.games.begin(gameId, mode, challenge, tournamentId, tournamentSeed)
            maybeStart()
        }
    }

    fun onSize(w: Float, h: Float) {
        if (w <= 0 || h <= 0) return
        val first = width == 0f
        width = w; height = h
        if (first) maybeStart()
    }

    private fun maybeStart() {
        val t = ticket ?: return
        if (width == 0f || phase != Phase.Preparing) return
        val s = c.store.current
        CharacterArt.current = Characters.effective(s.character, Ladder.cleared(s.ladderStars))
        logic = info.create()
        val lv = ladder
        if (lv != null) {
            // Targets come from the reference run on this exact seed and canvas size.
            ladderTargets = Ladder.targets(lv, width, height)
            logic.start(width, height, lv.config)
        } else {
            logic.start(width, height, GameConfig(mode, t.seed))
        }
        hudScore = 0
        startedAt = System.currentTimeMillis()
        c.analytics.log("game_start", "game" to gameId.key, "mode" to mode.key)
        countdown()
    }

    private fun countdown(from: Int = 3) {
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            for (n in from downTo 1) {
                phase = Phase.Countdown(n)
                c.sound.play("count")
                delay(650)
            }
            c.sound.play("go")
            phase = Phase.Playing
        }
    }

    fun tick(dtMs: Long) {
        if (phase != Phase.Playing) return
        logic.update(dtMs)
        handleEvents()
        hudScore = logic.hud.score
        frame.longValue++
        if (logic.status == RunStatus.Over) onRunOver()
    }

    fun tap(x: Float, y: Float) {
        if (phase != Phase.Playing) return
        logic.onTap(x, y)
        handleEvents()
        hudScore = logic.hud.score
        frame.longValue++
        if (logic.status == RunStatus.Over) onRunOver()
    }

    private fun handleEvents() {
        for (e in logic.drainEvents()) {
            c.sound.play(e)
            c.haptics.on(e)
        }
    }

    fun pause() {
        if (phase == Phase.Playing || phase is Phase.Countdown) {
            countdownJob?.cancel()
            phase = Phase.Paused
        }
    }

    fun resume() {
        if (phase == Phase.Paused) countdown(from = 3)
    }

    private fun onRunOver() {
        if (phase is Phase.Over || phase == Phase.Finishing) return
        phase = Phase.Finishing
        val t = ticket ?: return
        val result = logic.result()
        viewModelScope.launch {
            val bestsBefore = c.store.current.bests
            var summary = c.games.finish(t, result)
            packUnlocked = if (gameId in TrendingPack) TrendingPack.newlyUnlocked(bestsBefore, c.store.current.bests) else emptyList()
            val lv = ladder
            val targets = ladderTargets
            if (lv != null && targets != null) {
                val stars = targets.stars(result.score)
                val before = Ladder.cleared(c.store.current.ladderStars)
                val next = c.store.update { st -> st.copy(ladderStars = Ladder.record(st.ladderStars, lv.number, stars)) }
                val after = Ladder.cleared(next.ladderStars)
                ladderOutcome = LadderOutcome(lv.number, result.score, targets, stars, next.ladderStars[lv.number.toString()] ?: 0, Characters.newlyUnlocked(before, after))
                summary = summary.copy(note = null)
            }
            c.analytics.log("game_end", "game" to gameId.key, "mode" to mode.key, "score" to result.score)
            if (summary.isNewBest) c.sound.play("celebrate")
            summary.newAchievements.forEach { _ -> c.haptics.click() }
            phase = Phase.Over(summary)
        }
    }

    fun retry() {
        ticket = null
        ladderOutcome = null
        packUnlocked = emptyList()
        prepare()
    }

    /** Tapping during the countdown is ignored but gives a tick so the player knows it registered. */
    fun earlyTap() {
        if (phase is Phase.Countdown) c.haptics.tick()
    }

    suspend fun challengeLink(summary: RunSummary): String = c.games.createChallenge(summary)

    fun playUiSound(e: GameEvent) = c.sound.play(e)
}
