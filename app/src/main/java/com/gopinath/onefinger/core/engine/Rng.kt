package com.gopinath.onefinger.core.engine

/**
 * Deterministic PRNG (SplitMix64) so a seed yields the same run on every device: the daily
 * challenge, friend challenges and tournaments are fair because everyone sees the same spawns.
 */
class Rng(seed: Long) {
    private var state: Long = seed xor -0x61c8864680b583ebL

    fun nextLong(): Long {
        state += -0x61c8864680b583ebL
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L
        return z xor (z ushr 31)
    }

    /** Uniform in [0, 1). */
    fun nextFloat(): Float = ((nextLong() ushr 40).toFloat() / (1L shl 24).toFloat())

    fun range(from: Float, until: Float): Float = from + (until - from) * nextFloat()

    /** Uniform int in [from, until). */
    fun int(from: Int, until: Int): Int {
        require(until > from)
        val span = (until - from).toLong()
        return from + ((nextLong() ushr 1) % span).toInt()
    }

    fun chance(p: Float): Boolean = nextFloat() < p

    fun <T> pick(items: List<T>): T = items[int(0, items.size)]
}
