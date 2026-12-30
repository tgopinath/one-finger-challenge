package com.gopinath.onefinger.games.reelrush

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId

/**
 * Reel Rush: a feed of short-video cards scrolls up the screen. The banner shows what is
 * trending right now; tap (like) every card of that topic before it scrolls away. Liking the
 * wrong topic or letting a trending card slip by costs a life. The trend changes every few
 * cards and the feed keeps scrolling faster.
 */
class ReelRushLogic : BaseGame() {
    override val id = GameId.REEL_RUSH

    enum class Topic(val label: String) { Food("Food"), Pets("Pets"), Music("Music"), Travel("Travel"), Sport("Sport"), Dance("Dance") }

    data class Card(val id: Int, val topic: Topic, var top: Float, var likedAtMs: Long = -1, var wrongAtMs: Long = -1) {
        val handled get() = likedAtMs >= 0 || wrongAtMs >= 0
    }

    val cards = ArrayList<Card>()
    var trend = Topic.Food
        private set
    var previousTrend: Topic? = null
        private set
    var trendChangedAtMs = -10_000L
        private set
    var combo = 0
        private set
    var likes = 0
        private set
    var mistakes = 0
        private set
    private var bestCombo = 0
    private var nextId = 0
    private var cardsUntilSwitch = 0

    private val timed get() = timeLimitMs != null
    override val maxLives: Int? get() = if (timed) null else 3

    /** The feed lives below the HUD and the trend banner. */
    val feedTop get() = height * 0.22f
    val cardHeight get() = height * 0.19f
    val cardGap get() = height * 0.025f
    val cardWidth get() = minOf(width * 0.84f, cardHeight * 1.6f)
    val cardLeft get() = (width - cardWidth) / 2f

    fun speed(): Float = height * speedFactor(elapsedMs)

    override fun onStart() {
        cards.clear()
        combo = 0; likes = 0; mistakes = 0; bestCombo = 0; nextId = 0
        trend = rng.pick(Topic.entries)
        previousTrend = null
        trendChangedAtMs = -10_000
        cardsUntilSwitch = rng.int(6, 10)
        // The first card starts a little below the bottom edge.
        spawn(height + cardGap)
    }

    private fun spawn(top: Float) {
        if (cardsUntilSwitch <= 0) {
            previousTrend = trend
            trend = rng.pick(Topic.entries.filter { it != trend })
            trendChangedAtMs = elapsedMs
            cardsUntilSwitch = rng.int(6, 10)
            emit(GameEvent.LevelUp)
        }
        cardsUntilSwitch--
        val topic = if (rng.chance(MATCH_CHANCE)) trend else rng.pick(Topic.entries.filter { it != trend })
        cards += Card(nextId++, topic, top)
    }

    override fun step(dtMs: Long) {
        val v = speed() * dtMs / 1000f
        for (c in cards) c.top -= v
        // Cards leaving under the banner.
        val it = cards.iterator()
        while (it.hasNext()) {
            val c = it.next()
            if (c.top + cardHeight < feedTop) {
                it.remove()
                if (!c.handled && c.topic == trend) {
                    mistakes++
                    combo = 0
                    if (timed) { addScore(-MISS_PENALTY); emit(GameEvent.Miss) } else if (loseLife()) return
                }
            }
        }
        val last = cards.lastOrNull()
        if (last == null || last.top + cardHeight + cardGap <= height) {
            spawn((last?.let { it.top + cardHeight + cardGap } ?: height))
        }
    }

    override fun handleTap(x: Float, y: Float) {
        if (x < cardLeft || x > cardLeft + cardWidth) return
        val c = cards.firstOrNull { !it.handled && y >= it.top && y <= it.top + cardHeight && y >= feedTop } ?: return
        if (c.topic == trend) {
            c.likedAtMs = elapsedMs
            val pts = pointsFor(combo)
            combo++
            bestCombo = maxOf(bestCombo, combo)
            likes++
            addScore(pts)
            emit(if (combo % 10 == 0) GameEvent.Perfect else GameEvent.Hit)
            return
        }
        if (inGrace(c.topic)) {
            // Just after a trend switch, liking the old trend is forgiven.
            c.likedAtMs = elapsedMs
            emit(GameEvent.Tap)
            return
        }
        c.wrongAtMs = elapsedMs
        mistakes++
        combo = 0
        if (timed) { addScore(-MISS_PENALTY); emit(GameEvent.Miss) } else loseLife()
    }

    fun inGrace(topic: Topic): Boolean = topic == previousTrend && elapsedMs - trendChangedAtMs <= GRACE_MS

    override fun onContinue() {
        // Clear the feed so the continued run starts calm.
        cards.removeAll { !it.handled }
        combo = 0
    }

    override fun hudLabel() = if (combo >= 3) "Like streak x$combo" else null

    override fun stats() = mapOf("likes" to likes.toLong(), "mistakes" to mistakes.toLong(), "bestCombo" to bestCombo.toLong())
    override fun highlights() = listOf("$likes trending reels liked", "Best streak x$bestCombo", "$mistakes slips")

    companion object {
        const val MATCH_CHANCE = 0.4f
        const val GRACE_MS = 1_000L
        const val MISS_PENALTY = 10

        /** Feed speed in screen heights per second: 0.2 rising towards 0.55. */
        fun speedFactor(elapsedMs: Long): Float = Difficulty.asymptotic(elapsedMs / 40_000f, 0.2f, 0.55f, 1.1f)

        /** 10 points, +2 per like already in the streak, capped at +20. */
        fun pointsFor(comboBefore: Int): Int = 10 + 2 * comboBefore.coerceIn(0, 10)
    }
}
