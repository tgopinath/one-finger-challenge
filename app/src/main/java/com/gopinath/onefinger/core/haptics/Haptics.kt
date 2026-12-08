package com.gopinath.onefinger.core.haptics

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.gopinath.onefinger.core.engine.GameEvent

class Haptics(context: Context) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }
    var enabled = true

    fun on(event: GameEvent) = when (event) {
        GameEvent.Tap, GameEvent.Tick -> Unit
        GameEvent.Hit, GameEvent.Coin -> tick()
        GameEvent.Perfect, GameEvent.LevelUp -> click()
        GameEvent.Miss -> click()
        GameEvent.Fail -> heavy()
    }

    fun tick() = effect(VibrationEffect.EFFECT_TICK, 10)
    fun click() = effect(VibrationEffect.EFFECT_CLICK, 20)
    fun heavy() = effect(VibrationEffect.EFFECT_HEAVY_CLICK, 60)

    private fun effect(predefined: Int, fallbackMs: Long) {
        val v = vibrator ?: return
        if (!enabled || !v.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) v.vibrate(VibrationEffect.createPredefined(predefined))
            else v.vibrate(VibrationEffect.createOneShot(fallbackMs, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }
}
