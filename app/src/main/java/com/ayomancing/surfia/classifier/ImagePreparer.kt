package com.ayomancing.surfia.classifier

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import java.io.ByteArrayOutputStream
import java.util.Base64

/**
 * Turns a PNG/JPEG into what the classifyImage callable accepts: a base64 JPEG with each side in
 * [IMAGE_MIN_SIDE]..[IMAGE_MAX_SIDE] px (see [computeTargetSize]). Transparent areas and padding
 * become white. CPU-bound: call it off the main thread.
 */
object ImagePreparer {

    /** Enough to judge an image; kept low so it uploads quickly on a slow connection. */
    private const val JPEG_QUALITY = 70

    /** Returns the base64 (no line breaks) JPEG, or null when [bytes] can't be decoded. */
    fun toBase64Jpeg(bytes: ByteArray): String? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val firstTarget = computeTargetSize(bounds.outWidth, bounds.outHeight)
        val options = BitmapFactory.Options().apply {
            inSampleSize = decodeSampleSize(
                bounds.outWidth, bounds.outHeight, firstTarget.scaledWidth, firstTarget.scaledHeight,
            )
        }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null

        // Recompute from the decoded size: sampling may have changed it by a few pixels.
        val target = computeTargetSize(decoded.width, decoded.height)
        val scaled = if (decoded.width == target.scaledWidth && decoded.height == target.scaledHeight) {
            decoded
        } else {
            Bitmap.createScaledBitmap(decoded, target.scaledWidth, target.scaledHeight, true)
        }

        val output = Bitmap.createBitmap(target.canvasWidth, target.canvasHeight, Bitmap.Config.ARGB_8888)
        Canvas(output).apply {
            drawColor(Color.WHITE)
            drawBitmap(
                scaled,
                ((target.canvasWidth - target.scaledWidth) / 2).toFloat(),
                ((target.canvasHeight - target.scaledHeight) / 2).toFloat(),
                Paint(Paint.FILTER_BITMAP_FLAG),
            )
        }

        val jpeg = ByteArrayOutputStream().use { stream ->
            output.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
            stream.toByteArray()
        }
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
        output.recycle()
        return Base64.getEncoder().encodeToString(jpeg)
    }
}
