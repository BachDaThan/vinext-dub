package com.vinext.dub.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.util.DisplayMetrics
import android.view.WindowManager

/**
 * Half-Res (540p) MediaProjection screen capture in RAM with clean resource disposal.
 * Runs image callbacks on a background HandlerThread with low-power thread priority.
 */
class ScreenCaptureController(
    context: Context,
    private val mediaProjection: MediaProjection
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val metrics = DisplayMetrics().also {
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(it)
    }

    // Half-Res ~540p capture to cut memory bandwidth and OCR latency
    @Volatile
    var captureWidth: Int = 540
        private set
    @Volatile
    var captureHeight: Int = 960
        private set
    private var densityDpi: Int = metrics.densityDpi

    private var handlerThread: HandlerThread? = null
    private var handler: Handler? = null
    private var imageReader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var projectionCallback: MediaProjection.Callback? = null

    init {
        recomputeDimensions()
    }

    private fun recomputeDimensions(): Boolean {
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay.getRealMetrics(metrics)
        densityDpi = metrics.densityDpi
        val rawW = metrics.widthPixels.coerceAtLeast(1)
        val rawH = metrics.heightPixels.coerceAtLeast(1)
        val targetShortEdge = 540
        val newW: Int
        val newH: Int
        if (rawW <= rawH) {
            newW = targetShortEdge
            newH = ((rawH.toFloat() / rawW) * targetShortEdge).toInt().coerceAtLeast(1)
        } else {
            newH = targetShortEdge
            newW = ((rawW.toFloat() / rawH) * targetShortEdge).toInt().coerceAtLeast(1)
        }
        val changed = (newW != captureWidth || newH != captureHeight)
        captureWidth = newW
        captureHeight = newH
        return changed
    }

    private fun ensureOrientationSynced() {
        val vd = virtualDisplay ?: return
        if (!recomputeDimensions()) return
        val oldReader = imageReader
        val newReader = ImageReader.newInstance(
            captureWidth,
            captureHeight,
            PixelFormat.RGBA_8888,
            2
        )
        imageReader = newReader
        vd.resize(captureWidth, captureHeight, densityDpi)
        vd.setSurface(newReader.surface)
        try {
            oldReader?.close()
        } catch (_: Throwable) {
        }
    }

    fun start(onProjectionStopped: (() -> Unit)? = null) {
        val thread = HandlerThread("ViNextCaptureThread", Process.THREAD_PRIORITY_LESS_FAVORABLE)
        thread.start()
        handlerThread = thread
        val bgHandler = Handler(thread.looper)
        handler = bgHandler

        // Android 14+ requires registering a MediaProjection.Callback before createVirtualDisplay.
        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                onProjectionStopped?.invoke()
            }
        }
        projectionCallback = callback
        mediaProjection.registerCallback(callback, bgHandler)

        val reader = ImageReader.newInstance(
            captureWidth,
            captureHeight,
            PixelFormat.RGBA_8888,
            2
        )
        imageReader = reader

        virtualDisplay = mediaProjection.createVirtualDisplay(
            "ViNextDubCapture",
            captureWidth,
            captureHeight,
            densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            bgHandler
        )
    }

    /**
     * Grabs the latest frame into a RAM Bitmap and computes a compact luminance sample
     * for FrameDiff. Caller must recycle the returned Bitmap when done.
     */
    fun captureFrame(): Pair<Bitmap, ByteArray>? {
        ensureOrientationSynced()
        val reader = imageReader ?: return null
        val image = reader.acquireLatestImage() ?: return null
        return try {
            val plane = image.planes[0]
            val buffer = plane.buffer
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPadding = rowStride - pixelStride * captureWidth

            val paddedWidth = captureWidth + rowPadding / pixelStride
            val temp = Bitmap.createBitmap(paddedWidth, captureHeight, Bitmap.Config.ARGB_8888)
            buffer.rewind()
            temp.copyPixelsFromBuffer(buffer)

            val cropped = if (paddedWidth != captureWidth) {
                val c = Bitmap.createBitmap(temp, 0, 0, captureWidth, captureHeight)
                temp.recycle()
                c
            } else {
                temp
            }

            // Build compact 32x18 luminance grid (576 bytes) for FrameDiff
            val sampleW = 32
            val sampleH = 18
            val sample = ByteArray(sampleW * sampleH)
            var idx = 0
            for (y in 0 until sampleH) {
                val py = (y * captureHeight) / sampleH
                for (x in 0 until sampleW) {
                    val px = (x * captureWidth) / sampleW
                    val pixel = cropped.getPixel(px, py)
                    val r = (pixel shr 16) and 0xFF
                    val g = (pixel shr 8) and 0xFF
                    val b = pixel and 0xFF
                    val luma = (r * 30 + g * 59 + b * 11) / 100
                    sample[idx++] = luma.toByte()
                }
            }
            cropped to sample
        } catch (_: Throwable) {
            null
        } finally {
            image.close()
        }
    }

    fun release() {
        projectionCallback?.let { cb ->
            try {
                mediaProjection.unregisterCallback(cb)
            } catch (_: Throwable) {
            }
        }
        projectionCallback = null

        try {
            virtualDisplay?.release()
        } catch (_: Throwable) {
        }
        virtualDisplay = null

        try {
            imageReader?.close()
        } catch (_: Throwable) {
        }
        imageReader = null

        handlerThread?.quitSafely()
        handlerThread = null
        handler = null

        try {
            mediaProjection.stop()
        } catch (_: Throwable) {
        }
    }
}
