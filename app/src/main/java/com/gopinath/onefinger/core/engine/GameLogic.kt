package com.gopinath.onefinger.core.engine

import kotlin.math.min

/** Stable ids shared with the server. Never rename a value. */
enum class GameId(val key: String) {
    TAP_RUSH("tap_rush"),
    DONT_TOUCH_RED("dont_touch_red"),
    PERFECT_DROP("perfect_drop"),
    PRISM_HOP("prism_hop"),
    REACTION_MASTER("reaction_master"),
    STACK_MASTER("stack_master"),
    BALL_ESCAPE("ball_escape"),
    NUMBER_BLITZ("number_blitz"),
    JUMP_OR_DIE("jump_or_die"),
    LAST_SECOND("last_second"),

    // Trending pack (see domain.TrendingPack). Not part of the daily rotation.
    CHAI_POUR("chai_pour"),
    HIT_SIX("hit_six"),
    RICKSHAW_RUSH("rickshaw_rush"),
    PHONE_BALANCE("phone_balance"),
    REEL_RUSH("reel_rush"),
    LADOO_CATCH("ladoo_catch"),
    SIGNAL_GO("signal_go"),
    RANGOLI_DOTS("rangoli_dots");

    companion object {
        fun fromKey(key: String): GameId? = entries.firstOrNull { it.key == key }
    }
}

enum class GameMode(val key: String, val label: String, val ranked: Boolean) {
    CLASSIC("classic", "Classic", true),
    TIME_ATTACK_30("time_attack_30", "Time Attack 30s", true),
    TIME_ATTACK_60("time_attack_60", "Time Attack 60s", true),
    ENDLESS("endless", "Endless", true),
    DAILY("daily", "Daily Challenge", true),
    FRIEND("friend", "Friend Challenge", false),
    TOURNAMENT("tournament", "Tournament", true),

    /** Level Ladder runs: local only, never ranked or sent to the server. */
    LADDER("ladder", "Level", false);

    /** Modes the player picks directly on a game's detail screen. */
    val selectable: Boolean get() = this == CLASSIC || this == TIME_ATTACK_30 || this == TIME_ATTACK_60 || this == ENDLESS

    val timeLimitMs: Long?
        get() = when (this) {
            TIME_ATTACK_30 -> 30_000
            TIME_ATTACK_60 -> 60_000
            else -> null
        }

    companion object {
        fun fromKey(key: String): GameMode? = entries.firstOrNull { it.key == key }
    }
}

data class GameConfig(
    val mode: GameMode = GameMode.CLASSIC,
    val seed: Long = 1L,
    /** Overrides the mode's clock (null = the mode/game default). */
    val timeLimitMs: Long? = mode.timeLimitMs,
)

enum class RunStatus { Running, Over }

data class Hud(
    val score: Int,
    val timeLeftMs: Long? = null,
    val lives: Int? = null,
    val maxLives: Int? = null,
    val label: String? = null,
)

/** Feedback events: the host turns them into sound and haptics. */
enum class GameEvent { Tap, Hit, Perfect, Coin, Miss, Fail, LevelUp, Tick }

data class RunResult(
    val gameId: GameId,
    val mode: GameMode,
    val score: Int,
    val durationMs: Long,
    val continued: Boolean,
    /** Game-specific numbers for the game-over screen and the server (e.g. bestMs, perfects). */
    val stats: Map<String, Long> = emptyMap(),
    /** Human readable lines for the game-over screen, e.g. "Average 241 ms". */
    val highlights: List<String> = emptyList(),
)

/**
 * A one-finger game as a pure state machine. Implementations must not touch Android APIs so
 * every rule can be unit tested on the JVM. Coordinates are canvas pixels.
 */
interface GameLogic {
    val id: GameId
    val status: RunStatus
    val hud: Hud
    val width: Float
    val height: Float
    val elapsedMs: Long

    fun start(width: Float, height: Float, config: GameConfig)
    fun update(dtMs: Long)
    fun onTap(x: Float, y: Float)
    fun drainEvents(): List<GameEvent>
    fun result(): RunResult

    /** True when a rewarded continue is fair for this run (single-player, not yet continued). */
    val canContinue: Boolean
    fun continueRun()
}

/**
 * Shared plumbing: clock, time-attack limit, lives, seeded RNG and the event queue.
 * Subclasses implement [onStart], [step] and [handleTap].
 */
abstract class BaseGame : GameLogic {
    final override var status: RunStatus = RunStatus.Over
        protected set
    final override var width: Float = 0f
        private set
    final override var height: Float = 0f
        private set
    final override var elapsedMs: Long = 0
        private set

    protected var config: GameConfig = GameConfig()
        private set
    protected lateinit var rng: Rng
        private set
    protected var score: Int = 0
    protected var lives: Int? = null
    protected open val maxLives: Int? = null
    private var continued = false
    private val events = ArrayList<GameEvent>(8)

    /** Clock for this run: the explicit config limit, else the game's own default for the mode. */
    protected val timeLimitMs: Long? get() = config.timeLimitMs ?: defaultTimeLimit(config.mode)

    /** A game with a natural clock (e.g. Tap Rush = 30 s) overrides this. */
    protected open fun defaultTimeLimit(mode: GameMode): Long? = null

    /** Unit used for scaling sizes so games look the same on every screen. */
    protected val unit: Float get() = min(width, height)

    val timeLeftMs: Long? get() = timeLimitMs?.let { (it - elapsedMs).coerceAtLeast(0) }

    final override fun start(width: Float, height: Float, config: GameConfig) {
        require(width > 0 && height > 0) { "Canvas size must be positive" }
        this.width = width
        this.height = height
        this.config = config
        this.rng = Rng(config.seed)
        elapsedMs = 0
        score = 0
        continued = false
        lives = maxLives
        events.clear()
        status = RunStatus.Running
        onStart()
    }

    final override fun update(dtMs: Long) {
        if (status != RunStatus.Running) return
        val dt = dtMs.coerceIn(0, MAX_STEP_MS)
        val limit = timeLimitMs
        val stepDt = if (limit != null) min(dt, limit - elapsedMs).coerceAtLeast(0) else dt
        elapsedMs += stepDt
        step(stepDt)
        if (status == RunStatus.Running && limit != null && elapsedMs >= limit) {
            onTimeUp()
        }
    }

    final override fun onTap(x: Float, y: Float) {
        if (status != RunStatus.Running) return
        handleTap(x, y)
    }

    override fun drainEvents(): List<GameEvent> {
        if (events.isEmpty()) return emptyList()
        val copy = events.toList()
        events.clear()
        return copy
    }

    override val hud: Hud
        get() = Hud(score = score, timeLeftMs = timeLeftMs, lives = lives, maxLives = maxLives, label = hudLabel())

    protected open fun hudLabel(): String? = null

    override fun result(): RunResult = RunResult(
        gameId = id,
        mode = config.mode,
        score = score.coerceAtLeast(0),
        durationMs = elapsedMs,
        continued = continued,
        stats = stats(),
        highlights = highlights(),
    )

    protected open fun stats(): Map<String, Long> = emptyMap()
    protected open fun highlights(): List<String> = emptyList()

    /** Continues are allowed only in classic/endless and only once. */
    override val canContinue: Boolean
        get() = supportsContinue && !continued && status == RunStatus.Over &&
            (config.mode == GameMode.CLASSIC || config.mode == GameMode.ENDLESS) &&
            (timeLimitMs == null || elapsedMs < timeLimitMs!!)

    protected open val supportsContinue: Boolean = true

    override fun continueRun() {
        if (!canContinue) return
        continued = true
        lives = maxLives?.let { 1 }
        status = RunStatus.Running
        onContinue()
    }

    /** Clear the immediate danger so the continued run is playable. */
    protected open fun onContinue() {}

    protected open fun onTimeUp() = finish()

    protected fun emit(event: GameEvent) {
        events += event
    }

    protected fun finish() {
        if (status == RunStatus.Over) return
        status = RunStatus.Over
    }

    /** Lose one life; ends the run at zero. Returns true if the run is over. */
    protected fun loseLife(): Boolean {
        val l = lives ?: run { emit(GameEvent.Fail); finish(); return true }
        lives = l - 1
        if (l - 1 <= 0) {
            emit(GameEvent.Fail)
            finish()
            return true
        }
        emit(GameEvent.Miss)
        return false
    }

    protected fun addScore(points: Int) {
        score = (score + points).coerceAtLeast(0)
    }

    protected abstract fun onStart()
    protected abstract fun step(dtMs: Long)
    protected abstract fun handleTap(x: Float, y: Float)

    companion object {
        const val MAX_STEP_MS = 50L
    }
}
