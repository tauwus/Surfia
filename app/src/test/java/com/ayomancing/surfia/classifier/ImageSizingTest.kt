package com.ayomancing.surfia.classifier

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageSizingTest {

    @Test
    fun imageInRangeIsUnchanged() {
        assertEquals(TargetSize(1000, 800, 1000, 800), computeTargetSize(1000, 800))
        assertEquals(TargetSize(280, 1568, 280, 1568), computeTargetSize(280, 1568))
        assertFalse(computeTargetSize(1000, 800).needsPadding)
    }

    @Test
    fun largeImageIsScaledDownKeepingAspectRatio() {
        assertEquals(TargetSize(1568, 1000, 1568, 1000), computeTargetSize(3136, 2000))
        assertEquals(TargetSize(882, 1568, 882, 1568), computeTargetSize(2250, 4000))
    }

    @Test
    fun smallImageIsScaledUp() {
        assertEquals(TargetSize(280, 280, 280, 280), computeTargetSize(100, 100))
        assertEquals(TargetSize(560, 280, 560, 280), computeTargetSize(140, 70))
    }

    @Test
    fun extremeAspectRatioIsPadded() {
        val wide = computeTargetSize(4000, 100)
        assertEquals(TargetSize(1568, 39, 1568, 280), wide)
        assertTrue(wide.needsPadding)

        val tall = computeTargetSize(50, 1000)
        // Scaling the short side to 280 would make the long side 5600, so it stops at 1568.
        assertEquals(TargetSize(78, 1568, 280, 1568), tall)
    }

    @Test
    fun everyResultIsWithinLimits() {
        val sizes = listOf(1 to 1, 1 to 5000, 279 to 279, 1568 to 1569, 10_000 to 7_000, 300 to 20)
        for ((w, h) in sizes) {
            val t = computeTargetSize(w, h)
            for (side in listOf(t.canvasWidth, t.canvasHeight)) {
                assertTrue("$w x $h -> $t", side in IMAGE_MIN_SIDE..IMAGE_MAX_SIDE)
            }
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun nonPositiveSizeIsRejected() {
        computeTargetSize(0, 100)
    }

    @Test
    fun sampleSizeNeverDecodesBelowTarget() {
        assertEquals(1, decodeSampleSize(1000, 800, 1000, 800))
        assertEquals(2, decodeSampleSize(3200, 3200, 1568, 1568))
        assertEquals(4, decodeSampleSize(6272, 4000, 1568, 1000))
        assertEquals(1, decodeSampleSize(100, 100, 280, 280))
    }
}
