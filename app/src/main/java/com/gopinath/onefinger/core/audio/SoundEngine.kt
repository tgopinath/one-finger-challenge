package com.gopinath.onefinger.core.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.gopinath.onefinger.core.engine.GameEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * All sound is synthesised on first launch into tiny WAV files in the cache, then played with
 * SoundPool for low latency. No recorded or licensed audio ships with the app.
 */
class SoundEngine(private val context: Context, scope: CoroutineScope) {
    private val pool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
        .build()
    private val ids = HashMap<String, Int>()
    private var musicStream = 0
    var soundOn = true
    var musicOn = true
        set(value) { field = value; if (!value) stopMusic() }

    init {
        scope.launch(Dispatchers.IO) {
            val dir = File(context.cacheDir, "sfx_v1").apply { mkdirs() }
            fun load(name: String, pcm: () -> ShortArray) {
                val f = File(dir, "$name.wav")
                if (!f.exists()) f.writeBytes(Synth.wav(pcm()))
                ids[name] = pool.load(f.absolutePath, 1)
            }
            load("tap") { Synth.blip(880.0, 0.04, 0.35) }
            load("hit") { Synth.chirp(660.0, 990.0, 0.08, 0.45) }
            load("perfect") { Synth.arp(listOf(784.0, 988.0, 1319.0), 0.06, 0.45) }
            load("coin") { Synth.arp(listOf(1319.0, 1760.0), 0.05, 0.4) }
            load("miss") { Synth.chirp(300.0, 200.0, 0.12, 0.4) }
            load("fail") { Synth.chirp(420.0, 90.0, 0.45, 0.55, noise = 0.15) }
            load("level") { Synth.arp(listOf(523.0, 659.0, 784.0, 1047.0), 0.07, 0.4) }
            load("tick") { Synth.blip(1200.0, 0.03, 0.3) }
            load("celebrate") { Synth.arp(listOf(523.0, 659.0, 784.0, 1047.0, 1319.0, 1568.0), 0.09, 0.45) }
            load("count") { Synth.blip(600.0, 0.09, 0.4) }
            load("go") { Synth.blip(1000.0, 0.18, 0.45) }
            load("music") { Synth.musicLoop() }
        }
    }

    fun play(event: GameEvent) = play(
        when (event) {
            GameEvent.Tap -> "tap"
            GameEvent.Hit -> "hit"
            GameEvent.Perfect -> "perfect"
            GameEvent.Coin -> "coin"
            GameEvent.Miss -> "miss"
            GameEvent.Fail -> "fail"
            GameEvent.LevelUp -> "level"
            GameEvent.Tick -> "tick"
        },
    )

    fun play(name: String, volume: Float = 1f) {
        if (!soundOn) return
        val id = ids[name] ?: return
        pool.play(id, volume, volume, 1, 0, 1f)
    }

    fun startMusic() {
        if (!musicOn || musicStream != 0) return
        val id = ids["music"] ?: return
        musicStream = pool.play(id, 0.22f, 0.22f, 0, -1, 1f)
    }

    fun stopMusic() {
        if (musicStream != 0) pool.stop(musicStream)
        musicStream = 0
    }
}

/** Tiny synthesiser: sine/square voices with exponential envelopes. 22.05 kHz mono 16-bit. */
internal object Synth {
    const val RATE = 22_050

    private fun env(i: Int, n: Int, attack: Int = 60): Double {
        val a = if (i < attack) i / attack.toDouble() else 1.0
        return a * exp(-4.0 * i / n)
    }

    fun blip(freq: Double, seconds: Double, vol: Double): ShortArray {
        val n = (RATE * seconds).toInt()
        return ShortArray(n) { i -> (sin(2 * PI * freq * i / RATE) * env(i, n) * vol * Short.MAX_VALUE).toInt().toShort() }
    }

    fun chirp(from: Double, to: Double, seconds: Double, vol: Double, noise: Double = 0.0): ShortArray {
        val n = (RATE * seconds).toInt()
        var phase = 0.0
        val rnd = java.util.Random(7)
        return ShortArray(n) { i ->
            val f = from + (to - from) * i / n
            phase += 2 * PI * f / RATE
            val s = sin(phase) * (1 - noise) + (rnd.nextDouble() * 2 - 1) * noise
            (s * env(i, n) * vol * Short.MAX_VALUE).toInt().toShort()
        }
    }

    fun arp(freqs: List<Double>, step: Double, vol: Double): ShortArray {
        val parts = freqs.map { blip(it, step * 1.6, vol) }
        val stepN = (RATE * step).toInt()
        val out = ShortArray(stepN * (freqs.size - 1) + parts.last().size)
        parts.forEachIndexed { k, p ->
            for (i in p.indices) {
                val j = k * stepN + i
                out[j] = (out[j] + p[i]).coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
        }
        return out
    }

    /** An original 8-bar loop (I–vi–IV–V in C) with a soft bass and arpeggio. */
    fun musicLoop(): ShortArray {
        val bpm = 112.0
        val beat = 60.0 / bpm
        val bars = listOf(listOf(261.63, 329.63, 392.0), listOf(220.0, 261.63, 329.63), listOf(174.61, 220.0, 261.63), listOf(196.0, 246.94, 293.66))
        val total = (RATE * beat * 4 * 8).toInt()
        val out = DoubleArray(total)
        val eighth = (RATE * beat / 2).toInt()
        for (bar in 0 until 8) {
            val chord = bars[bar % 4]
            val barStart = (RATE * beat * 4 * bar).toInt()
            // Bass on beats 1 and 3
            for (b in listOf(0, 2)) {
                val st = barStart + (RATE * beat * b).toInt()
                val n = (RATE * beat * 1.8).toInt()
                for (i in 0 until n) if (st + i < total) out[st + i] += sin(2 * PI * chord[0] / 2 * i / RATE) * env(i, n, 200) * 0.35
            }
            // Arpeggio in eighths
            for (k in 0 until 8) {
                val f = chord[k % 3] * (if (k >= 4) 2 else 1)
                val st = barStart + k * eighth
                val n = (eighth * 1.5).toInt()
                for (i in 0 until n) if (st + i < total) {
                    val sq = if (sin(2 * PI * f * i / RATE) >= 0) 1.0 else -1.0
                    out[st + i] += (sq * 0.25 + sin(2 * PI * f * i / RATE) * 0.75) * env(i, n, 80) * 0.16
                }
            }
        }
        return ShortArray(total) { (out[it].coerceIn(-1.0, 1.0) * Short.MAX_VALUE * 0.9).toInt().toShort() }
    }

    fun wav(pcm: ShortArray): ByteArray {
        val data = ByteBuffer.allocate(pcm.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        pcm.forEach { data.putShort(it) }
        val body = data.array()
        val out = ByteArrayOutputStream()
        val h = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
        h.put("RIFF".toByteArray()); h.putInt(36 + body.size); h.put("WAVE".toByteArray())
        h.put("fmt ".toByteArray()); h.putInt(16); h.putShort(1); h.putShort(1); h.putInt(RATE); h.putInt(RATE * 2); h.putShort(2); h.putShort(16)
        h.put("data".toByteArray()); h.putInt(body.size)
        out.write(h.array()); out.write(body)
        return out.toByteArray()
    }
}
