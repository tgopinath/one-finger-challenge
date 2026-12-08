package com.gopinath.onefinger.core.engine

import kotlin.math.exp

/** Difficulty curves. All return a value between [start] and [end]. */
object Difficulty {
    /** Linear ramp from start to end over [overMs], then holds at end. */
    fun linear(elapsedMs: Long, start: Float, end: Float, overMs: Long): Float {
        if (overMs <= 0) return end
        val t = (elapsedMs.toFloat() / overMs).coerceIn(0f, 1f)
        return start + (end - start) * t
    }

    /** Smooth ease-out ramp: fast early growth that never quite stops. Good for endless modes. */
    fun asymptotic(progress: Float, start: Float, end: Float, rate: Float): Float {
        val t = 1f - exp(-rate * progress.coerceAtLeast(0f))
        return start + (end - start) * t
    }

    /** Level-based step: every [perLevel] units of progress adds [step], capped at [cap]. */
    fun stepped(progress: Int, base: Float, step: Float, perLevel: Int, cap: Float): Float {
        val levels = progress / perLevel.coerceAtLeast(1)
        val v = base + levels * step
        return if (step >= 0) v.coerceAtMost(cap) else v.coerceAtLeast(cap)
    }
}
