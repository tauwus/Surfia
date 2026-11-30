package com.ayomancing.surfia.classifier

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Smallest side, in px, the classifyImage callable accepts. */
const val IMAGE_MIN_SIDE = 280

/** Largest side, in px, the classifyImage callable accepts. */
const val IMAGE_MAX_SIDE = 1568

/**
 * How to fit an image into [IMAGE_MIN_SIDE]..[IMAGE_MAX_SIDE] per side: scale it to
 * [scaledWidth]×[scaledHeight], then center it on a [canvasWidth]×[canvasHeight] canvas
 * (padding only when the aspect ratio is too extreme for scaling alone).
 */
data class TargetSize(
    val scaledWidth: Int,
    val scaledHeight: Int,
    val canvasWidth: Int,
    val canvasHeight: Int,
) {
    val needsPadding: Boolean get() = canvasWidth != scaledWidth || canvasHeight != scaledHeight
}

/**
 * Pure size math for [ImagePreparer]. Large images are scaled down until the long side is at most
 * [IMAGE_MAX_SIDE]; small ones are scaled up until the short side is [IMAGE_MIN_SIDE], but never
 * past [IMAGE_MAX_SIDE] on the long side. Whatever is still under [IMAGE_MIN_SIDE] is padded.
 * Aspect ratio is always kept.
 */
fun computeTargetSize(width: Int, height: Int): TargetSize {
    require(width > 0 && height > 0) { "Image size must be positive: ${width}x$height" }
    val longSide = max(width, height).toDouble()
    val shortSide = min(width, height).toDouble()

    var scale = if (longSide > IMAGE_MAX_SIDE) IMAGE_MAX_SIDE / longSide else 1.0
    if (shortSide * scale < IMAGE_MIN_SIDE) {
        scale = min(IMAGE_MIN_SIDE / shortSide, IMAGE_MAX_SIDE / longSide)
    }

    val scaledWidth = (width * scale).roundToInt().coerceIn(1, IMAGE_MAX_SIDE)
    val scaledHeight = (height * scale).roundToInt().coerceIn(1, IMAGE_MAX_SIDE)
    return TargetSize(
        scaledWidth = scaledWidth,
        scaledHeight = scaledHeight,
        canvasWidth = max(scaledWidth, IMAGE_MIN_SIDE),
        canvasHeight = max(scaledHeight, IMAGE_MIN_SIDE),
    )
}

/**
 * Largest power-of-two `BitmapFactory.Options.inSampleSize` that still decodes at least
 * [targetWidth]×[targetHeight] px from a [width]×[height] source, so huge images are never
 * decoded at full size.
 */
fun decodeSampleSize(width: Int, height: Int, targetWidth: Int, targetHeight: Int): Int {
    var sample = 1
    while (width / (sample * 2) >= targetWidth && height / (sample * 2) >= targetHeight) {
        sample *= 2
    }
    return sample
}
