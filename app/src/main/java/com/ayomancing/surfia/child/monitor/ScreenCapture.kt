package com.ayomancing.surfia.child.monitor

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.hardware.HardwareBuffer
import android.util.Log
import android.view.Display
import com.ayomancing.surfia.BuildConfig
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executor
import kotlin.coroutines.resume
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Takes a screenshot of the child's screen through the accessibility service and returns it as a
 * JPEG sized for the classifier. Unlike MediaProjection this needs no per-session consent: the
 * one-time Accessibility switch is the consent. Needs Android 11+ (`takeScreenshot`), which is the
 * app's minSdk, so there is no version fallback here.
 *
 * The screenshot is downscaled so its long side is at most [MAX_SIDE] px before it leaves this
 * class; the full-resolution frame is never kept or sent.
 */
class ScreenCapture(private val service: AccessibilityService) {

    // takeScreenshot's callback only hands back a buffer; running it inline avoids an extra thread.
    private val executor = Executor { it.run() }

    /** One screen frame as JPEG bytes, or null when it can't be taken (a secure window, an error). */
    suspend fun capture(): ByteArray? = suspendCancellableCoroutine { cont ->
        try {
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                executor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        val jpeg = try {
                            encode(result)
                        } catch (e: Exception) {
                            if (BuildConfig.DEBUG) Log.d(TAG, "encode failed: ${e.message}")
                            null
                        }
                        if (cont.isActive) cont.resume(jpeg)
                    }

                    override fun onFailure(errorCode: Int) {
                        // e.g. ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR, or a FLAG_SECURE window.
                        if (BuildConfig.DEBUG) Log.d(TAG, "screenshot error $errorCode")
                        if (cont.isActive) cont.resume(null)
                    }
                },
            )
        } catch (e: Exception) {
            if (BuildConfig.DEBUG) Log.d(TAG, "takeScreenshot failed: ${e.message}")
            if (cont.isActive) cont.resume(null)
        }
    }

    private fun encode(result: AccessibilityService.ScreenshotResult): ByteArray? {
        val buffer: HardwareBuffer = result.hardwareBuffer
        try {
            val hardware = Bitmap.wrapHardwareBuffer(buffer, result.colorSpace) ?: return null
            val software = try {
                hardware.copy(Bitmap.Config.ARGB_8888, false)
            } finally {
                hardware.recycle()
            } ?: return null

            val scaled = downscale(software)
            if (scaled !== software) software.recycle()
            return ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                scaled.recycle()
                out.toByteArray()
            }
        } finally {
            buffer.close()
        }
    }

    private fun downscale(bitmap: Bitmap): Bitmap {
        val longSide = max(bitmap.width, bitmap.height)
        if (longSide <= MAX_SIDE) return bitmap
        val scale = MAX_SIDE.toFloat() / longSide
        val width = (bitmap.width * scale).roundToInt().coerceAtLeast(1)
        val height = (bitmap.height * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, width, height, true)
    }

    private companion object {
        const val TAG = "SurfiaCapture"

        /**
         * The classifier accepts up to 1568 px per side, but a smaller frame is still enough to
         * judge a screen and uploads quickly on a slow connection (a few hundred kbit/s): a phone
         * screen scales to about 443×960, roughly 50–80 KB. ImagePreparer re-encodes it at its
         * own quality.
         */
        const val MAX_SIDE = 960
        const val JPEG_QUALITY = 80
    }
}
