package com.aura.aod.render

import android.graphics.Bitmap
import android.graphics.Color
import androidx.palette.graphics.Palette

/**
 * Extracts a harmonious 3-color OLED ambient aura palette from an album art thumbnail.
 */
object PaletteExtractor {
    private val defaultPalette = intArrayOf(
        Color.parseColor("#A020F0"),
        Color.parseColor("#2A4BFF"),
        Color.parseColor("#FF00A8")
    )

    fun extractThreeColors(art: Bitmap?, fallback: IntArray = defaultPalette): IntArray {
        if (art == null || art.isRecycled) return fallback
        return try {
            val palette = Palette.from(art).maximumColorCount(12).generate()
            val c1 = palette.getVibrantColor(
                palette.getLightVibrantColor(
                    palette.getDominantColor(fallback[0])
                )
            )
            val c2 = palette.getDarkVibrantColor(
                palette.getMutedColor(
                    shiftHue(c1, 55f)
                )
            )
            val c3 = palette.getLightMutedColor(
                palette.getDarkMutedColor(
                    shiftHue(c1, -45f)
                )
            )
            intArrayOf(ensureVisibleOnOled(c1), ensureVisibleOnOled(c2), ensureVisibleOnOled(c3))
        } catch (_: Throwable) {
            fallback
        }
    }

    private fun shiftHue(color: Int, delta: Float): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[0] = (hsv[0] + delta + 360f) % 360f
        hsv[1] = hsv[1].coerceAtLeast(0.45f)
        hsv[2] = hsv[2].coerceIn(0.45f, 0.9f)
        return Color.HSVToColor(hsv)
    }

    private fun ensureVisibleOnOled(color: Int): Int {
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        if (hsv[2] < 0.25f) hsv[2] = 0.45f
        if (hsv[1] < 0.15f) hsv[1] = 0.20f
        return Color.HSVToColor(hsv)
    }
}
