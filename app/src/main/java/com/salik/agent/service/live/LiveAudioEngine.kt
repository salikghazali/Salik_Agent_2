package com.salik.agent.service.live

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Base64
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.sqrt

/**
 * Manages full-duplex PCM audio for Gemini Live with automatic system routing:
 * - When Bluetooth or wired/USB earphones are connected, Android routes directly to them.
 * - When no external headset is connected, audio plays cleanly through the built-in speaker.
 * - Uses a sequential playback executor so incoming 24 kHz PCM chunks are never clipped
 *   or dropped while still supporting instant barge-in flushing via generation counter.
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
    private var deviceCallback: AudioDeviceCallback? = null
    private val playbackExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "SalikLivePlayback").apply { isDaemon = true }
    }
    private val playbackGeneration = AtomicLong(0L)
    private val pendingPlaybackChunks = java.util.concurrent.atomic.AtomicInteger(0)

    @Volatile
    private var outputRmsListener: ((Float) -> Unit)? = null

    @Volatile
    private var muted = false

    fun setMuted(isMuted: Boolean) {
        muted = isMuted
    }

    fun isExternalHeadsetConnected(): Boolean = runCatching {
        audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.any { dev ->
            dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                dev.type == AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                dev.type == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                dev.type == AudioDeviceInfo.TYPE_USB_HEADSET ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                    (dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                        dev.type == AudioDeviceInfo.TYPE_BLE_SPEAKER))
        } ?: false
    }.getOrDefault(false)

    fun isBluetoothDeviceAvailable(): Boolean = runCatching {
        audioManager?.getDevices(AudioManager.GET_DEVICES_OUTPUTS)?.any { dev ->
            dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO ||
                dev.type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && dev.type == AudioDeviceInfo.TYPE_BLE_HEADSET)
        } ?: false
    }.getOrDefault(false)

    /**
     * Automatically follows connected earphones/Bluetooth; falls back to speakerphone
     * when no external audio device is connected. No manual Bluetooth/SCO forcing.
     */
    fun applyAutoAudioRoute() {
        val manager = audioManager ?: return
        runCatching {
            manager.mode = AudioManager.MODE_IN_COMMUNICATION
            val externalConnected = isExternalHeadsetConnected()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (externalConnected) {
                    // Let Android route directly to the connected Bluetooth / wired / USB headset.
                    manager.clearCommunicationDevice()
                } else {
                    val speaker = manager.availableCommunicationDevices.firstOrNull {
                        it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER
                    }
                    if (speaker != null) {
                        manager.setCommunicationDevice(speaker)
                    } else {
                        manager.clearCommunicationDevice()
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                manager.isSpeakerphoneOn = !externalConnected
            }
        }
    }

    /** Kept for compatibility; delegates to automatic system routing. */
    @Suppress("UNUSED_PARAMETER")
    fun applyAudioRoute(route: AudioRouteMode) {
        applyAutoAudioRoute()
    }

    private fun registerDeviceCallback() {
        val manager = audioManager ?: return
        if (deviceCallback != null) return
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                applyAutoAudioRoute()
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                applyAutoAudioRoute()
            }
        }
        runCatching {
            manager.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
            deviceCallback = callback
        }
    }

    private fun unregisterDeviceCallback() {
        val cb = deviceCallback ?: return
        deviceCallback = null
        runCatching { audioManager?.unregisterAudioDeviceCallback(cb) }
    }

    @SuppressLint("MissingPermission")
    fun start(
        scope: CoroutineScope,
        initialRoute: AudioRouteMode = AudioRouteMode.SPEAKER,
        onPcm16kChunk: (base64: String, rmsLevel: Float) -> Unit,
        onOutputRms: ((rmsLevel: Float) -> Unit)? = null,
        onMicError: (String) -> Unit
    ) {
        stop()
        outputRmsListener = onOutputRms
        pendingPlaybackChunks.set(0)
        playbackGeneration.incrementAndGet()
        applyAutoAudioRoute()
        registerDeviceCallback()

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
                .setBufferSizeInBytes(outMinBuf * 3)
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
        val bytes = runCatching { Base64.decode(base64Pcm, Base64.DEFAULT) }.getOrNull() ?: return
        if (bytes.isEmpty()) return
        val gen = playbackGeneration.get()
        pendingPlaybackChunks.incrementAndGet()
        playbackExecutor.execute {
            try {
                if (playbackGeneration.get() != gen) return@execute
                val track = audioTrack ?: return@execute
                runCatching {
                    var offset = 0
                    while (offset < bytes.size && playbackGeneration.get() == gen) {
                        val remaining = bytes.size - offset
                        val sliceSize = remaining.coerceAtMost(OUT_RMS_SLICE_BYTES)
                        val sliceRms = computeRmsNormalizedOffset(bytes, offset, sliceSize)
                        outputRmsListener?.invoke(sliceRms)
                        val written = track.write(bytes, offset, sliceSize, AudioTrack.WRITE_BLOCKING)
                        if (written <= 0) break
                        offset += written
                    }
                }
            } finally {
                if (pendingPlaybackChunks.decrementAndGet() <= 0 && playbackGeneration.get() == gen) {
                    outputRmsListener?.invoke(0f)
                }
            }
        }
    }

    fun flushPlaybackForBargeIn() {
        playbackGeneration.incrementAndGet()
        pendingPlaybackChunks.set(0)
        outputRmsListener?.invoke(0f)
        val track = audioTrack ?: return
        runCatching {
            track.pause()
            track.flush()
            track.play()
        }
    }

    fun stop() {
        playbackGeneration.incrementAndGet()
        pendingPlaybackChunks.set(0)
        outputRmsListener?.invoke(0f)
        outputRmsListener = null
        unregisterDeviceCallback()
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
                manager.isSpeakerphoneOn = false
            }
            manager.mode = AudioManager.MODE_NORMAL
        }
    }

    private fun computeRmsNormalized(buffer: ByteArray, length: Int): Float =
        computeRmsNormalizedOffset(buffer, 0, length)

    private fun computeRmsNormalizedOffset(buffer: ByteArray, offset: Int, length: Int): Float {
        var sum = 0.0
        var samples = 0
        val end = (offset + length).coerceAtMost(buffer.size)
        var i = offset
        while (i + 1 < end) {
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
        private const val OUT_RMS_SLICE_BYTES = 2400 // 50ms of PCM16 @ 24kHz
    }
}
