package com.gopinath.onefinger.games.stackmaster

import com.gopinath.onefinger.core.engine.BaseGame
import com.gopinath.onefinger.core.engine.Difficulty
import com.gopinath.onefinger.core.engine.GameEvent
import com.gopinath.onefinger.core.engine.GameId
import com.gopinath.onefinger.core.engine.Geometry
import kotlin.math.abs

/**
 * Stack Master: platforms glide in from alternating sides at the top of the tower. Tap to lock
 * the platform in place. Misaligned parts break off and the tower narrows. Four perfect locks
 * in a row regrow the platform a little.
 */
class StackMasterLogic : BaseGame() {
    override val id = GameId.STACK_MASTER

    data class Layer(val left: Float, val right: Float, val hue: Float) {
        val width get() = right - left
        val center get() = (left + right) / 2f
    }

    data class Chip(val left: Float, val right: Float, val layer: Int, val atMs: Long, val hue: Float)

    val layers = ArrayList<Layer>()
    val chips = ArrayList<Chip>()
    var sliderLeft = 0f
        private set
    var sliderWidth = 0f
        private set
    var fromLeft = true
        private set
    var perfectRun = 0
        private set
    var perfects = 0
        private set
    var lastPerfectAtMs = -10_000L
        private set
    private var baseWidth = 0f
    private var travel = 0f
    private var hue = 0f

    val towerHeight get() = layers.size - 1
    val perfectTolerance get() = unit * 0.014f

    fun speed(): Float = unit * Difficulty.asymptotic(towerHeight / 30f, 0.55f, 1.45f, 1.2f)

    override fun onStart() {
        layers.clear(); chips.clear()
        baseWidth = width * 0.6f
        hue = rng.range(0f, 360f)
        layers += Layer((width - baseWidth) / 2, (width + baseWidth) / 2, hue)
        perfectRun = 0; perfects = 0; lastPerfectAtMs = -10_000
        fromLeft = rng.chance(0.5f)
        nextSlider()
    }

    private fun nextSlider() {
        val top = layers.last()
        sliderWidth = top.width
        fromLeft = !fromLeft
        // Start fully off-screen on its side, glide across, then bounce between the edges.
        sliderLeft = if (fromLeft) -sliderWidth else width
        travel = if (fromLeft) 1f else -1f
        hue = (hue + 9f) % 360f
    }

    override fun step(dtMs: Long) {
        chips.removeAll { elapsedMs - it.atMs > 1000 }
        sliderLeft += travel * speed() * dtMs / 1000f
        val minL = -sliderWidth * 0.5f
        val maxL = width - sliderWidth * 0.5f
        if (travel > 0 && sliderLeft > maxL) { sliderLeft = maxL; travel = -1f }
        if (travel < 0 && sliderLeft < minL) {
            // The entering slide from the right starts beyond minL only once; afterwards bounce.
            sliderLeft = minL; travel = 1f
        }
    }

    override fun handleTap(x: Float, y: Float) {
        val pts = lock(sliderLeft, sliderWidth)
        if (pts < 0) {
            chips += Chip(sliderLeft, sliderLeft + sliderWidth, layers.size, elapsedMs, hue)
            emit(GameEvent.Fail)
            finish()
            return
        }
        addScore(pts)
        emit(if (perfectRun > 0) GameEvent.Perfect else GameEvent.Hit)
        if (towerHeight % 10 == 0) emit(GameEvent.LevelUp)
        nextSlider()
    }

    /** Locks a slider at [left]; returns points or -1 when it missed the tower. */
    internal fun lock(left: Float, w: Float): Int {
        val top = layers.last()
        if (abs(left - top.left) <= perfectTolerance) {
            perfectRun++
            perfects++
            lastPerfectAtMs = elapsedMs
            var nl = top.left
            var nr = top.right
            if (perfectRun % REGROW_EVERY == 0) {
                val grow = (baseWidth - top.width).coerceAtMost(baseWidth * 0.08f).coerceAtLeast(0f)
                nl -= grow / 2; nr += grow / 2
            }
            layers += Layer(nl, nr, hue)
            return 1 + PERFECT_BONUS
        }
        val ov = Geometry.overlap(left, left + w, top.left, top.right) ?: return -1
        val (l, r) = ov
        if (r - l < unit * 0.02f) return -1
        if (left < l) chips += Chip(left, l, layers.size, elapsedMs, hue)
        if (left + w > r) chips += Chip(r, left + w, layers.size, elapsedMs, hue)
        layers += Layer(l, r, hue)
        perfectRun = 0
        return 1
    }

    override fun onContinue() {
        val top = layers.last()
        if (top.width < baseWidth * 0.3f) {
            layers[layers.lastIndex] = top.copy(left = top.center - baseWidth * 0.15f, right = top.center + baseWidth * 0.15f)
        }
        nextSlider()
    }

    override fun hudLabel() = if (perfectRun >= 2) "Perfect ×$perfectRun" else null
    override fun stats() = mapOf("height" to towerHeight.toLong(), "perfects" to perfects.toLong())
    override fun highlights() = listOf("Tower height $towerHeight", "$perfects perfect locks")

    companion object {
        const val PERFECT_BONUS = 3
        const val REGROW_EVERY = 4
    }
}
