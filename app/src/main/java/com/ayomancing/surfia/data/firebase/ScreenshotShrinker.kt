package com.ayomancing.surfia.data.firebase

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

/**
 * Makes an evidence screenshot small enough for a Firestore document (limit 1 MiB; we aim
 * under [MAX_BYTES]): at most [MAX_WIDTH] px wide, JPEG, lowering quality until it fits.
 * Returns null when the bytes can't be decoded or never get small enough.
 */
object ScreenshotShrinker {
    const val MAX_BYTES = 600 * 1024
    const val MAX_WIDTH = 720
    private val QUALITIES = intArrayOf(70, 55, 40, 30)

    fun shrink(bytes: ByteArray): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        val options = BitmapFactory.Options().apply { inSampleSize = sampleSize(bounds.outWidth, MAX_WIDTH) }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
        val scaled = if (decoded.width > MAX_WIDTH) {
            val height = (decoded.height.toLong() * MAX_WIDTH / decoded.width).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, MAX_WIDTH, height, true).also { if (it !== decoded) decoded.recycle() }
        } else {
            decoded
        }
        try {
            for (quality in QUALITIES) {
                val out = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
                if (out.size() <= MAX_BYTES) return out.toByteArray()
            }
            return null
        } finally {
            scaled.recycle()
        }
    }

    /** Largest power of two that keeps the decoded width at or above [target]. */
    internal fun sampleSize(width: Int, target: Int): Int {
        var size = 1
        while (width / (size * 2) >= target) size *= 2
        return size
    }
}
