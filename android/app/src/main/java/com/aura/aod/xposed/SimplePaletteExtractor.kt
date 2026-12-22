package com.aura.aod.xposed

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.abs

/**
 * Zero-dependency OLED palette extractor safe inside com.android.systemui.
 * Samples pixels from a small album-art thumbnail and selects 3 harmonious,
 * distinct, saturated colors that look luminous against pure #000000.
 */
object SimplePaletteExtractor {
    private val defaultColors = intArrayOf(
        Color.parseColor("#A020F0"),
        Color.parseColor("#2A5CFF"),
        Color.parseColor("#FF2E93")
    )

    fun extractThreeColors(bitmap: Bitmap?): IntArray {
        if (bitmap == null || bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) {
            return defaultColors
        }
        return try {
            val w = bitmap.width
            val h = bitmap.height
            val stepX = (w / 16).coerceAtLeast(1)
            val stepY = (h / 16).coerceAtLeast(1)

            // 12 hue buckets (30 degrees each)
            val bucketWeight = FloatArray(12)
            val bucketR = FloatArray(12)
            val bucketG = FloatArray(12)
            val bucketB = FloatArray(12)
            val hsv = FloatArray(3)

            var y = 0
            while (y < h) {
                var x = 0
                while (x < w) {
                    val px = bitmap.getPixel(x, y)
                    val a = Color.alpha(px)
                    if (a > 128) {
                        Color.colorToHSV(px, hsv)
                        val sat = hsv[1]
                        val v = hsv[2]
                        // Prefer vibrant, mid-bright colors; ignore pure blacks/whites
                        if (v > 0.14f && !(sat < 0.08f && v > 0.92f)) {
                            val weight = (sat * 1.8f + 0.15f) * v.coerceAtMost(0.95f)
                            val bucket = ((hsv[0] / 30f).toInt()).coerceIn(0, 11)
                            bucketWeight[bucket] += weight
                            bucketR[bucket] += Color.red(px) * weight
                            bucketG[bucket] += Color.green(px) * weight
                            bucketB[bucket] += Color.blue(px) * weight
                        }
                    }
                    x += stepX
                }
                y += stepY
            }

            val rankedBuckets = (0 until 12)
                .filter { bucketWeight[it] > 0f }
                .sortedByDescending { bucketWeight[it] }

            if (rankedBuckets.isEmpty()) return defaultColors

            val avgColor: (Int) -> Int = { idx ->
                val wt = bucketWeight[idx]
                Color.rgb(
                    (bucketR[idx] / wt).toInt().coerceIn(0, 255),
                    (bucketG[idx] / wt).toInt().coerceIn(0, 255),
                    (bucketB[idx] / wt).toInt().coerceIn(0, 255)
                )
            }

            val c1 = boostForOled(avgColor(rankedBuckets[0]))
            val secondBucket = rankedBuckets.firstOrNull { hueDistance(it, rankedBuckets[0]) >= 2 }
            val c2 = if (secondBucket != null) {
                boostForOled(avgColor(secondBucket))
            } else {
                shiftHue(c1, 52f)
            }
            val thirdBucket = rankedBuckets.firstOrNull {
                hueDistance(it, rankedBuckets[0]) >= 2 &&
                    (secondBucket == null || hueDistance(it, secondBucket) >= 2)
            }
            val c3 = if (thirdBucket != null) {
                boostForOled(avgColor(thirdBucket))
            } else {
                shiftHue(c1, -48f)
            }
            intArrayOf(c1, c2, c3)
        } catch (_: Throwable) {
            defaultColors
        }
    }

    private fun hueDistance(a: Int, b: Int): Int {
        val diff = abs(a - b)
        return diff.coerceAtMost(12 - diff)
    }

    private fun boostForOled(color: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        if (hsv[2] < 0.42f) hsv[2] = 0.58f
        if (hsv[1] < 0.35f) hsv[1] = 0.45f
        return Color.HSVToColor(hsv)
    }

    private fun shiftHue(color: Int, delta: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[0] = (hsv[0] + delta + 360f) % 360f
        hsv[1] = hsv[1].coerceAtLeast(0.55f)
        hsv[2] = hsv[2].coerceIn(0.50f, 0.92f)
        return Color.HSVToColor(hsv)
    }
}
