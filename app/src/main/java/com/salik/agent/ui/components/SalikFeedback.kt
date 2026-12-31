package com.salik.agent.ui.components

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Subtle audio cues and custom haptic vibration patterns tied directly to
 * [SalikRobot] state changes and touch interactions.
 *
 * Strictly safe: respects device ringer mode (silent/vibrate), catches any OEM
 * hardware exceptions, and keeps tones brief and gentle.
 */
object SalikFeedback {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    var audioEnabled: Boolean = true

    @Volatile
    var hapticsEnabled: Boolean = true

    fun triggerForState(context: Context, state: RobotState) {
        when (state) {
            RobotState.ANGRY_POKE -> {
                vibratePattern(context, longArrayOf(0, 38, 45, 55), intArrayOf(0, 210, 0, 240))
                playTone(context, ToneGenerator.TONE_PROP_NACK, durationMs = 110, volume = 42)
            }
            RobotState.PETTED_HAPPY -> {
                vibratePattern(context, longArrayOf(0, 28, 36, 28, 36, 32), intArrayOf(0, 95, 0, 120, 0, 85))
                playSequence(context, ToneGenerator.TONE_PROP_BEEP2, 70, ToneGenerator.TONE_SUP_PIP, 60, volume = 35)
            }
            RobotState.SUCCESS -> {
                vibratePattern(context, longArrayOf(0, 22, 35, 36), intArrayOf(0, 110, 0, 165))
                playTone(context, ToneGenerator.TONE_PROP_ACK, durationMs = 95, volume = 38)
            }
            RobotState.LISTENING -> {
                vibrateOneShot(context, durationMs = 20L, amplitude = 110)
                playTone(context, ToneGenerator.TONE_PROP_BEEP, durationMs = 55, volume = 30)
            }
            RobotState.SPEAKING -> {
                vibrateOneShot(context, durationMs = 16L, amplitude = 85)
            }
            RobotState.ERROR -> {
                vibratePattern(context, longArrayOf(0, 45, 55, 65), intArrayOf(0, 180, 0, 150))
                playTone(context, ToneGenerator.TONE_SUP_ERROR, durationMs = 120, volume = 36)
            }
            RobotState.WAITING_APPROVAL -> {
                vibrateOneShot(context, durationMs = 28L, amplitude = 135)
                playTone(context, ToneGenerator.TONE_PROP_PROMPT, durationMs = 80, volume = 32)
            }
            RobotState.EXECUTING -> {
                vibrateOneShot(context, durationMs = 18L, amplitude = 100)
            }
            else -> Unit
        }
    }

    fun triggerTap(context: Context) {
        vibrateOneShot(context, durationMs = 14L, amplitude = 90)
        playTone(context, ToneGenerator.TONE_SUP_PIP, durationMs = 35, volume = 24)
    }

    private fun resolveVibrator(context: Context): Vibrator? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }.getOrNull()

    private fun vibrateOneShot(context: Context, durationMs: Long, amplitude: Int) {
        if (!hapticsEnabled) return
        runCatching {
            val vib = resolveVibrator(context) ?: return
            if (!vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(durationMs)
            }
        }
    }

    private fun vibratePattern(context: Context, timings: LongArray, amplitudes: IntArray) {
        if (!hapticsEnabled) return
        runCatching {
            val vib = resolveVibrator(context) ?: return
            if (!vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vib.vibrate(VibrationEffect.createWaveform(timings, amplitudes, -1))
            } else {
                @Suppress("DEPRECATION")
                vib.vibrate(timings, -1)
            }
        }
    }

    private fun isAudioAllowed(context: Context): Boolean {
        if (!audioEnabled) return false
        return runCatching {
            val am = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
            am == null || am.ringerMode == AudioManager.RINGER_MODE_NORMAL
        }.getOrDefault(false)
    }

    private fun playTone(context: Context, toneType: Int, durationMs: Int, volume: Int) {
        if (!isAudioAllowed(context)) return
        scope.launch {
            runCatching {
                val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, volume.coerceIn(10, 60))
                try {
                    tg.startTone(toneType, durationMs)
                    delay(durationMs.toLong() + 40L)
                } finally {
                    tg.release()
                }
            }
        }
    }

    private fun playSequence(
        context: Context,
        firstTone: Int,
        firstMs: Int,
        secondTone: Int,
        secondMs: Int,
        volume: Int
    ) {
        if (!isAudioAllowed(context)) return
        scope.launch {
            runCatching {
                val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, volume.coerceIn(10, 60))
                try {
                    tg.startTone(firstTone, firstMs)
                    delay(firstMs.toLong() + 45L)
                    tg.startTone(secondTone, secondMs)
                    delay(secondMs.toLong() + 40L)
                } finally {
                    tg.release()
                }
            }
        }
    }
}
