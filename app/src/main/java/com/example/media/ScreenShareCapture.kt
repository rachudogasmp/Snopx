package com.example.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.WindowManager
import com.example.data.PerformanceProfile
import java.io.ByteArrayOutputStream

/**
 * Captures the Android screen using MediaProjection + VirtualDisplay + ImageReader
 * and emits downscaled JPEG frames tuned for the active low-end PerformanceProfile.
 */
class ScreenShareCapture(
    private val context: Context,
    private val onJpegFrame: (ByteArray) -> Unit,
    private val onLocalPreview: (Bitmap) -> Unit,
    private val onProjectionStopped: () -> Unit
) {
    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null

    @Volatile private var lastFrameAtMs = 0L
    @Volatile private var activeProfile: PerformanceProfile = PerformanceProfile.BALANCED
    private val outStream = ByteArrayOutputStream(32 * 1024)

    fun start(projection: MediaProjection, profile: PerformanceProfile) {
        stop()
        activeProfile = profile
        mediaProjection = projection

        val thread = HandlerThread("SnopxScreenCapture").apply { start() }
        handlerThread = thread
        val bgHandler = Handler(thread.looper)
        handler = bgHandler

        // Android 14+ requirement: register callback before createVirtualDisplay
        projection.registerCallback(object : MediaProjection.Callback() {
            override fun onStop() {
                onProjectionStopped()
                stop()
            }
        }, bgHandler)

        val dm = context.getSystemService(DisplayManager::class.java)
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        if (display != null) {
            display.getRealMetrics(metrics)
        } else {
            val wm = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
            @Suppress("DEPRECATION")
            wm?.defaultDisplay?.getRealMetrics(metrics)
        }

        val srcW = metrics.widthPixels.coerceAtLeast(360)
        val srcH = metrics.heightPixels.coerceAtLeast(640)
        val density = metrics.densityDpi.coerceAtLeast(160)

        val scale = (profile.screenMaxWidth.toFloat() / srcW.toFloat()).coerceAtMost(1f)
        val dstW = ((srcW * scale).toInt() / 2 * 2).coerceAtLeast(240)
        val dstH = ((srcH * scale).toInt() / 2 * 2).coerceAtLeast(320)

        val reader = ImageReader.newInstance(dstW, dstH, PixelFormat.RGBA_8888, 2)
        imageReader = reader

        val minIntervalMs = (1000L / profile.screenFps.coerceAtLeast(1))
        reader.setOnImageAvailableListener({ ir ->
            val image = runCatching { ir.acquireLatestImage() }.getOrNull() ?: return@setOnImageAvailableListener
            try {
                val now = System.currentTimeMillis()
                if (now - lastFrameAtMs < minIntervalMs) return@setOnImageAvailableListener
                lastFrameAtMs = now

                val plane = image.planes.firstOrNull() ?: return@setOnImageAvailableListener
                val buffer = plane.buffer
                val pixelStride = plane.pixelStride
                val rowStride = plane.rowStride
                val rowPadding = rowStride - pixelStride * dstW
                val fullW = dstW + rowPadding / pixelStride

                val rawBitmap = Bitmap.createBitmap(fullW, dstH, Bitmap.Config.ARGB_8888)
                rawBitmap.copyPixelsFromBuffer(buffer)
                val cropped = if (fullW != dstW) {
                    Bitmap.createBitmap(rawBitmap, 0, 0, dstW, dstH).also { rawBitmap.recycle() }
                } else {
                    rawBitmap
                }

                outStream.reset()
                cropped.compress(Bitmap.CompressFormat.JPEG, activeProfile.screenJpegQuality, outStream)
                val jpeg = outStream.toByteArray()
                onJpegFrame(jpeg)

                // Copy lightweight preview thumbnail without keeping huge bitmaps alive
                val preview = cropped.copy(Bitmap.Config.RGB_565, false)
                cropped.recycle()
                if (preview != null) onLocalPreview(preview)
            } catch (e: Exception) {
                Log.d(TAG, "Screen frame error: ${e.message}")
            } finally {
                runCatching { image.close() }
            }
        }, bgHandler)

        virtualDisplay = projection.createVirtualDisplay(
            "SnopxScreenShare",
            dstW,
            dstH,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            bgHandler
        )
    }

    fun updateProfile(profile: PerformanceProfile) {
        activeProfile = profile
    }

    fun stop() {
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        runCatching { imageReader?.close() }
        imageReader = null
        runCatching { mediaProjection?.stop() }
        mediaProjection = null
        runCatching { handlerThread?.quitSafely() }
        handlerThread = null
        handler = null
    }

    companion object {
        private const val TAG = "ScreenShareCapture"
    }
}
