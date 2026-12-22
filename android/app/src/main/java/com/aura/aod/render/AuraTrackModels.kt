package com.aura.aod.render

import android.graphics.Color
import com.aura.aod.shared.AuraConfigContract as C

data class LyricLine(
    val timeMs: Long,
    val text: String
)

data class AuraRenderOptions(
    val brightnessPercent: Int = C.DEFAULT_AOD_BRIGHTNESS_PERCENT,
    val showBgAura: Boolean = C.DEFAULT_SHOW_BG_AURA,
    val showControls: Boolean = C.DEFAULT_SHOW_CONTROLS,
    val auraIntensityPercent: Int = C.DEFAULT_AURA_INTENSITY_PERCENT,
    val grainPercent: Int = C.DEFAULT_GRAIN_PERCENT,
    val showClock: Boolean = C.DEFAULT_SHOW_CLOCK,
    val clock24h: Boolean = C.DEFAULT_CLOCK_24H,
    val showDate: Boolean = C.DEFAULT_SHOW_DATE,
    val showLyrics: Boolean = C.DEFAULT_SHOW_LYRICS,
    val lyricTextSizeSp: Int = C.DEFAULT_LYRIC_TEXT_SIZE_SP,
    val lyricStrokeLevel: Int = C.DEFAULT_LYRIC_STROKE_LEVEL,
    val lyricWidthPercent: Int = C.DEFAULT_LYRIC_WIDTH_PERCENT,
    val showProgress: Boolean = C.DEFAULT_SHOW_PROGRESS,
    val minimalMode: Boolean = C.DEFAULT_MINIMAL_MODE,
    val hideOnSensitive: Boolean = C.DEFAULT_HIDE_ON_SENSITIVE,
    val topOffsetDp: Int = C.DEFAULT_TOP_OFFSET_DP,
    val bottomOffsetDp: Int = C.DEFAULT_BOTTOM_OFFSET_DP
)

data class AuraRenderRequest(
    val title: String,
    val artist: String,
    val packageName: String,
    val durationMs: Long,
    val positionMs: Long,
    val isPlaying: Boolean,
    val width: Int,
    val height: Int,
    val burnInX: Int = 0,
    val burnInY: Int = 0,
    val redacted: Boolean = false,
    val auraColors: IntArray = intArrayOf(
        Color.parseColor("#A020F0"),
        Color.parseColor("#2A4BFF"),
        Color.parseColor("#FF00A8")
    ),
    val lyrics: List<LyricLine> = emptyList(),
    val options: AuraRenderOptions = AuraRenderOptions()
)

data class SampleTrack(
    val id: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val positionMs: Long,
    val colors: IntArray,
    val sampleLyrics: List<LyricLine>
)

/**
 * Sample tracks carried over from the original Aura Music AOD concept
 * so users can preview the exact OLED aesthetic before connecting Vector.
 */
object SampleTracks {
    val all: List<SampleTrack> = listOf(
        SampleTrack(
            id = "midnight_city",
            title = "Midnight City",
            artist = "M83",
            durationMs = 243_000L,
            positionMs = 94_000L,
            colors = intArrayOf(
                Color.parseColor("#A020F0"),
                Color.parseColor("#0000FF"),
                Color.parseColor("#FF00FF")
            ),
            sampleLyrics = listOf(
                LyricLine(80_000L, "Waiting in a car"),
                LyricLine(92_000L, "Waiting for a ride in the dark"),
                LyricLine(104_000L, "The night city grows")
            )
        ),
        SampleTrack(
            id = "space_oddity",
            title = "Space Oddity",
            artist = "David Bowie",
            durationMs = 315_000L,
            positionMs = 132_000L,
            colors = intArrayOf(
                Color.parseColor("#FFA500"),
                Color.parseColor("#FF4500"),
                Color.parseColor("#8B4513")
            ),
            sampleLyrics = listOf(
                LyricLine(120_000L, "Planet Earth is blue"),
                LyricLine(130_000L, "And there's nothing I can do"),
                LyricLine(146_000L, "Though I'm past one hundred thousand miles")
            )
        ),
        SampleTrack(
            id = "cornfield_chase",
            title = "Cornfield Chase",
            artist = "Hans Zimmer",
            durationMs = 126_000L,
            positionMs = 68_000L,
            colors = intArrayOf(
                Color.parseColor("#F0E68C"),
                Color.parseColor("#DAA520"),
                Color.parseColor("#BDB76B")
            ),
            sampleLyrics = emptyList()
        ),
        SampleTrack(
            id = "nightcall",
            title = "Nightcall",
            artist = "Kavinsky",
            durationMs = 256_000L,
            positionMs = 115_000L,
            colors = intArrayOf(
                Color.parseColor("#DC143C"),
                Color.parseColor("#400018"),
                Color.parseColor("#191970")
            ),
            sampleLyrics = listOf(
                LyricLine(104_000L, "I'm giving you a night call"),
                LyricLine(112_000L, "To tell you how I feel"),
                LyricLine(122_000L, "I want to drive you through the night")
            )
        )
    )
}
