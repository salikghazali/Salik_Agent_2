package com.salik.agent.service.live

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt

/**
 * Manages full-duplex PCM audio for Gemini Live:
 * - Mic input: 16 kHz mono PCM16 with AcousticEchoCanceler when available.
 * - Speaker output: 24 kHz mono PCM16 with instant flush for barge-in.
 * - Hardened with safe casts and try/catch around all AudioManager/AudioTrack/AudioRecord calls.
 */
class LiveAudioEngine(
    private val context: Context
) {
    private val audioManager: AudioManager? =
        context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var audioRecord: AudioRecord? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var audioTrack: AudioTrack? = null
    private var recordJob: Job? = null

    @Volatile
    private var muted = false

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
    }

    fun isBluetoothDeviceAvailable(): Boolean = runCatching {
        audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.any { dev ->
            dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        } ?: false
    }.getOrDefault(false)

    fun applyAudioRoute(route: AudioRouteMode) {
        val manager = audioManager ?: return
        runCatching {
            manager.mode = AudioManager.MODE_IN_COMMUNICATION
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val devices = manager.availableCommunicationDevices
                val target = when (route) {
                    AudioRouteMode.SPEAKER -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    AudioRouteMode.BLUETOOTH -> devices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                            it.type == AudioDeviceInfo.TYPE_BLE_HEADSET
                    }
                    AudioRouteMode.EARPIECE -> devices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_EARPIECE }
                }
                if (target != null) {
                    manager.setCommunicationDevice(target)
                } else {
                    manager.clearCommunicationDevice()
                }
            } else {
                @Suppress("DEPRECATION")
                when (route) {
                    AudioRouteMode.SPEAKER -> {
                        manager.stopBluetoothSco()
                        manager.isBluetoothScoOn = false
                        manager.isSpeakerphoneOn = true
                    }
                    AudioRouteMode.BLUETOOTH -> {
                        manager.isSpeakerphoneOn = false
                        manager.startBluetoothSco()
                        manager.isBluetoothScoOn = true
                    }
                    AudioRouteMode.EARPIECE -> {
                        manager.stopBluetoothSco()
                        manager.isBluetoothScoOn = false
                        manager.isSpeakerphoneOn = false
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        initialRoute: AudioRouteMode,
        onPcm16kChunk: (base64: String, rmsLevel: Float) -> Unit,
        onMicError: (String) -> Unit
    ) {
        stop()
        applyAudioRoute(initialRoute)

        val rawOutMin = runCatching {
            AudioTrack.getMinBufferSize(
                OUT_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
        }.getOrDefault(4800)
        val outMinBuf = if (rawOutMin > 0) rawOutMin.coerceAtLeast(4800) else 4800

        audioTrack = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(OUT_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(outMinBuf * 2)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
                .also { it.play() }
        }.getOrNull()

        val rawInMin = runCatching {
            AudioRecord.getMinBufferSize(
                IN_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
        }.getOrDefault(-1)
        if (rawInMin <= 0) {
            onMicError("Microphone audio format is unsupported on this device.")
            return
        }
        val inMinBuf = rawInMin.coerceAtLeast(3200)

        val recorder = runCatching {
            AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                IN_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                inMinBuf * 2
            )
        }.getOrElse { err ->
            onMicError(err.message ?: "Unable to initialize microphone.")
            return
        }

        if (recorder.state != AudioRecord.STATE_INITIALIZED) {
            runCatching { recorder.release() }
            onMicError("Microphone failed to initialize. Check permission.")
            return
        }

        if (runCatching { AcousticEchoCanceler.isAvailable() }.getOrDefault(false)) {
            echoCanceler = runCatching {
                AcousticEchoCanceler.create(recorder.audioSessionId)?.apply { enabled = true }
            }.getOrNull()
        }
        if (runCatching { NoiseSuppressor.isAvailable() }.getOrDefault(false)) {
            noiseSuppressor = runCatching {
                NoiseSuppressor.create(recorder.audioSessionId)?.apply { enabled = true }
            }.getOrNull()
        }

        val started = runCatching {
            recorder.startRecording()
            true
        }.getOrElse { err ->
            runCatching { recorder.release() }
            onMicError(err.message ?: "Unable to start microphone recording.")
            false
        }
        if (!started) return

        audioRecord = recorder

        recordJob = scope.launch(Dispatchers.IO) {
            val buffer = ByteArray(IN_CHUNK_BYTES)
            while (isActive) {
                val read = runCatching {
                    recorder.read(buffer, 0, buffer.size)
                }.getOrElse { err ->
                    onMicError(err.message ?: "Microphone stream interrupted.")
                    break
                }
                if (read > 0) {
                    if (muted) {
                        onPcm16kChunk("", 0f)
                    } else {
                        val rms = computeRmsNormalized(buffer, read)
                        val b64 = Base64.encodeToString(buffer, 0, read, Base64.NO_WRAP)
                        onPcm16kChunk(b64, rms)
                    }
                } else if (read < 0) {
                    onMicError("Microphone read error ($read).")
                    break
                }
            }
        }
    }

    fun playPcm24kBase64(base64Pcm: String) {
        val track = audioTrack ?: return
        val bytes = runCatching { Base64.decode(base64Pcm, Base64.DEFAULT) }.getOrNull() ?: return
        if (bytes.isNotEmpty()) {
            runCatching {
                track.write(bytes, 0, bytes.size, AudioTrack.WRITE_NON_BLOCKING)
            }
        }
    }

    fun flushPlaybackForBargeIn() {
        val track = audioTrack ?: return
        runCatching {
            track.pause()
            track.flush()
            track.play()
        }
    }

    fun stop() {
        recordJob?.cancel()
        recordJob = null
        runCatching { noiseSuppressor?.release() }
        noiseSuppressor = null
        runCatching { echoCanceler?.release() }
        echoCanceler = null
        runCatching {
            audioRecord?.stop()
            audioRecord?.release()
        }
        audioRecord = null
        runCatching {
            audioTrack?.pause()
            audioTrack?.flush()
            audioTrack?.release()
        }
        audioTrack = null
        runCatching {
            val manager = audioManager ?: return@runCatching
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                manager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                manager.stopBluetoothSco()
                @Suppress("DEPRECATION")
                manager.isBluetoothScoOn = false
                @Suppress("DEPRECATION")
                manager.isSpeakerphoneOn = false
            }
            manager.mode = AudioManager.MODE_NORMAL
        }
    }

    private fun computeRmsNormalized(buffer: ByteArray, length: Int): Float {
        var sum = 0.0
        var samples = 0
        var i = 0
        while (i + 1 < length) {
            val low = buffer[i].toInt() and 0xFF
            val high = buffer[i + 1].toInt()
            val sample = (high shl 8) or low
            sum += sample.toDouble() * sample.toDouble()
            samples++
            i += 2
        }
        if (samples == 0) return 0f
        val rms = sqrt(sum / samples)
        return (rms / 10_000.0).toFloat().coerceIn(0f, 1f)
    }

    companion object {
        private const val IN_SAMPLE_RATE = 16_000
        private const val OUT_SAMPLE_RATE = 24_000
        private const val IN_CHUNK_BYTES = 3200 // 100ms of PCM16 @ 16kHz
    }
}
