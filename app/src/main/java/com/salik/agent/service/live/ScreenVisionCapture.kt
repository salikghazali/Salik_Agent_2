package com.salik.agent.service.live

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Handler
import android.os.HandlerThread
import android.util.Base64
import java.io.ByteArrayOutputStream

/**
 * Lightweight MediaProjection + ImageReader frame grabber for Live Screen Vision.
 * Caps output to ~720p max dimension at <= 1 FPS JPEG so bandwidth & battery stay minimal.
 */
class ScreenVisionCapture(private val context: Context) {
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var bgHandler: Handler? = null

    @Volatile
    private var lastFrameSentMs: Long = 0L

    @Volatile
    var isActive: Boolean = false
        private set

    fun start(
        resultCode: Int,
        data: Intent,
        onJpegBase64Frame: (String) -> Unit,
        onStopped: () -> Unit = {}
    ): Boolean {
        stop()
        val mgr = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as? MediaProjectionManager
            ?: return false
        val projection = runCatching { mgr.getMediaProjection(resultCode, data) }.getOrNull()
            ?: return false

        val dm = context.resources.displayMetrics
        val rawW = dm.widthPixels.coerceAtLeast(360)
        val rawH = dm.heightPixels.coerceAtLeast(640)
        val maxDim = 720
        val scale = if (maxOf(rawW, rawH) > maxDim) maxDim.toFloat() / maxOf(rawW, rawH) else 1f
        val width = (rawW * scale).toInt().coerceAtLeast(2) and 0xFFFE
        val height = (rawH * scale).toInt().coerceAtLeast(2) and 0xFFFE
        val dpi = dm.densityDpi.coerceAtLeast(160)

        val thread = HandlerThread("salik-screen-vision").apply { start() }
        val handler = Handler(thread.looper)

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader.setOnImageAvailableListener({ imgReader ->
            val image = runCatching { imgReader.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                val now = System.currentTimeMillis()
                if (now - lastFrameSentMs < MIN_FRAME_INTERVAL_MS) return@setOnImageAvailableListener
                val plane = image.planes.firstOrNull() ?: return@setOnImageAvailableListener
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * width
                val paddedW = width + (rowPadding / pixelStride).coerceAtLeast(0)
                val fullBitmap = Bitmap.createBitmap(paddedW, height, Bitmap.Config.ARGB_8888)
                fullBitmap.copyPixelsFromBuffer(buffer)
                val cropped = if (paddedW != width) {
                    Bitmap.createBitmap(fullBitmap, 0, 0, width, height).also { fullBitmap.recycle() }
                } else {
                    fullBitmap
                }
                val out = ByteArrayOutputStream()
                cropped.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                cropped.recycle()
                lastFrameSentMs = now
                val b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
                onJpegBase64Frame(b64)
            } catch (_: Throwable) {
                // Skip transient frame errors cleanly
            } finally {
                runCatching { image.close() }
            }
        }, handler)

        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                stop()
                onStopped()
            }
        }, handler)

        val display = runCatching {
            projection.createVirtualDisplay(
                "SalikLiveVision",
                width,
                height,
                dpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                handler
            )
        }.getOrNull()

        if (display == null) {
            runCatching { reader.close() }
            runCatching { projection.stop() }
            runCatching { thread.quitSafely() }
            return false
        }

        mediaProjection = projection
        virtualDisplay = display
        imageReader = reader
        handlerThread = thread
        bgHandler = handler
        isActive = true
        return true
    }

    fun stop() {
        isActive = false
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        runCatching { handlerThread?.quitSafely() }
        handlerThread = null
        bgHandler = null
    }

    companion object {
        const val MIN_FRAME_INTERVAL_MS = 1_000L
        const val JPEG_QUALITY = 55
    }
}
