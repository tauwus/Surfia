package com.ayomancing.surfia.child.browser

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private const val MAX_IMAGE_BYTES = 3 * 1024 * 1024
private const val TIMEOUT_MS = 8_000

// classifyImage needs 280..1568 px per side (docs/ARCHITECTURE.md); the client resizes.
private const val CLASSIFIER_MIN_SIDE = 280
private const val CLASSIFIER_MAX_SIDE = 1568
private const val JPEG_QUALITY = 85

/**
 * Downloads [src] (http(s) or a base64 data: URI) on [Dispatchers.IO], at most 3 MB with 8 s
 * timeouts, and re-encodes it as a JPEG sized for the classifier. Returns null when it can't be
 * fetched or decoded (SVG, animated formats BitmapFactory can't read, too large, …).
 */
internal suspend fun loadImageForClassifier(src: String, pageUrl: String): ByteArray? = withContext(Dispatchers.IO) {
    val bytes = if (src.startsWith("data:", ignoreCase = true)) decodeDataUri(src) else download(src, pageUrl)
    bytes?.let(::toClassifierJpeg)
}

private fun decodeDataUri(src: String): ByteArray? {
    val header = src.substringBefore(',', missingDelimiterValue = "")
    if (!header.contains(";base64", ignoreCase = true)) return null
    val data = src.substringAfter(',')
    if (data.length > MAX_IMAGE_BYTES / 3 * 4 + 4) return null
    return runCatching { Base64.getMimeDecoder().decode(data) }.getOrNull()
}

private fun download(src: String, pageUrl: String): ByteArray? {
    if (!isWebUrl(src)) return null
    val connection = try {
        URL(src).openConnection() as HttpURLConnection
    } catch (e: Exception) {
        return null
    }
    return try {
        connection.connectTimeout = TIMEOUT_MS
        connection.readTimeout = TIMEOUT_MS
        connection.instanceFollowRedirects = true
        connection.setRequestProperty("Accept", "image/jpeg,image/png,image/webp,image/*;q=0.8")
        if (isWebUrl(pageUrl)) connection.setRequestProperty("Referer", pageUrl)
        // The same cookies the WebView sent, so the image matches what the child would see.
        runCatching { CookieManager.getInstance().getCookie(src) }.getOrNull()
            ?.let { connection.setRequestProperty("Cookie", it) }
        if (connection.responseCode !in 200..299) return null
        if (connection.contentLengthLong > MAX_IMAGE_BYTES) return null
        connection.inputStream.use { it.readAtMost(MAX_IMAGE_BYTES) }
    } catch (e: Exception) {
        null // network errors, bad URLs, security exceptions: no image
    } finally {
        connection.disconnect()
    }
}

/** Reads the whole stream, or returns null when it is longer than [limit] bytes. */
private fun InputStream.readAtMost(limit: Int): ByteArray? {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    var total = 0
    while (true) {
        val n = read(buffer)
        if (n < 0) break
        total += n
        if (total > limit) return null
        out.write(buffer, 0, n)
    }
    return out.toByteArray()
}

/**
 * Decodes [bytes] and scales the image so its longer side is ≤ 1568 px and, where the aspect
 * ratio allows, its shorter side ≥ 280 px; very thin images are padded to 280 px. JPEG output.
 */
private fun toClassifierJpeg(bytes: ByteArray): ByteArray? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= CLASSIFIER_MAX_SIDE) sample *= 2
    val decoded = BitmapFactory.decodeByteArray(
        bytes, 0, bytes.size,
        BitmapFactory.Options().apply { inSampleSize = sample },
    ) ?: return null

    val w = decoded.width.toFloat()
    val h = decoded.height.toFloat()
    val scale = min(max(1f, CLASSIFIER_MIN_SIDE / min(w, h)), CLASSIFIER_MAX_SIDE / max(w, h))
    val scaledW = (w * scale).roundToInt().coerceAtLeast(1)
    val scaledH = (h * scale).roundToInt().coerceAtLeast(1)
    val outW = max(scaledW, CLASSIFIER_MIN_SIDE)
    val outH = max(scaledH, CLASSIFIER_MIN_SIDE)

    val output = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
    try {
        Canvas(output).apply {
            drawColor(Color.BLACK) // JPEG has no alpha; also the padding color
            val left = (outW - scaledW) / 2f
            val top = (outH - scaledH) / 2f
            drawBitmap(
                decoded,
                null,
                RectF(left, top, left + scaledW, top + scaledH),
                Paint(Paint.FILTER_BITMAP_FLAG),
            )
        }
        return ByteArrayOutputStream().use { stream ->
            output.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
            stream.toByteArray()
        }
    } finally {
        decoded.recycle()
        output.recycle()
    }
}
