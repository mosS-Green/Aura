package com.aura.aod.xposed

import android.content.SharedPreferences
import com.aura.aod.shared.AuraConfigContract as C
import com.aura.aod.shared.AuraLog

/**
 * Snapshot of remote configuration read from Vector's daemon-backed SharedPreferences.
 */
data class SystemUiConfig(
    val masterEnabled: Boolean = C.DEFAULT_MASTER_ENABLED,
    val phase2CustomAod: Boolean = C.DEFAULT_PHASE2_CUSTOM_AOD,
    val allowAllMediaApps: Boolean = C.DEFAULT_ALLOW_ALL_MEDIA_APPS,
    val allowedPackages: Set<String> = C.DEFAULT_ALLOWED_PACKAGES,
    val offDebounceMs: Long = C.DEFAULT_OFF_DEBOUNCE_MS.toLong(),
    val pauseTimeoutMinutes: Int = C.DEFAULT_PAUSE_TIMEOUT_MINUTES,
    val wakeSleepCycle: Boolean = C.DEFAULT_WAKE_SLEEP_CYCLE,
    val verboseLogs: Boolean = C.DEFAULT_VERBOSE_LOGS,
    val dynamicAodMode: Boolean = C.DEFAULT_DYNAMIC_AOD_MODE,
    val showBgAura: Boolean = C.DEFAULT_SHOW_BG_AURA,
    val showControls: Boolean = C.DEFAULT_SHOW_CONTROLS,
    val aodBrightnessPercent: Int = C.DEFAULT_AOD_BRIGHTNESS_PERCENT,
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
    val burnInMaxX: Int = C.DEFAULT_BURN_IN_MAX_X,
    val burnInMaxY: Int = C.DEFAULT_BURN_IN_MAX_Y,
    val topOffsetDp: Int = C.DEFAULT_TOP_OFFSET_DP,
    val bottomOffsetDp: Int = C.DEFAULT_BOTTOM_OFFSET_DP
) {
    companion object {
        fun from(prefs: SharedPreferences): SystemUiConfig = try {
            val rawAllowed = prefs.getStringSet(C.KEY_ALLOWED_PACKAGES, null)
            val packages = rawAllowed?.toSet() ?: C.DEFAULT_ALLOWED_PACKAGES
            val config = SystemUiConfig(
                masterEnabled = prefs.getBoolean(C.KEY_MASTER_ENABLED, C.DEFAULT_MASTER_ENABLED),
                phase2CustomAod = prefs.getBoolean(C.KEY_PHASE2_CUSTOM_AOD, C.DEFAULT_PHASE2_CUSTOM_AOD),
                allowAllMediaApps = prefs.getBoolean(C.KEY_ALLOW_ALL_MEDIA_APPS, C.DEFAULT_ALLOW_ALL_MEDIA_APPS),
                allowedPackages = packages,
                offDebounceMs = prefs.getInt(C.KEY_OFF_DEBOUNCE_MS, C.DEFAULT_OFF_DEBOUNCE_MS)
                    .coerceIn(0, 30_000).toLong(),
                pauseTimeoutMinutes = prefs.getInt(C.KEY_PAUSE_TIMEOUT_MINUTES, C.DEFAULT_PAUSE_TIMEOUT_MINUTES)
                    .coerceIn(0, 120),
                wakeSleepCycle = prefs.getBoolean(C.KEY_WAKE_SLEEP_CYCLE, C.DEFAULT_WAKE_SLEEP_CYCLE),
                verboseLogs = prefs.getBoolean(C.KEY_VERBOSE_LOGS, C.DEFAULT_VERBOSE_LOGS),
                dynamicAodMode = prefs.getBoolean(C.KEY_DYNAMIC_AOD_MODE, C.DEFAULT_DYNAMIC_AOD_MODE),
                showBgAura = prefs.getBoolean(C.KEY_SHOW_BG_AURA, C.DEFAULT_SHOW_BG_AURA),
                showControls = prefs.getBoolean(C.KEY_SHOW_CONTROLS, C.DEFAULT_SHOW_CONTROLS),
                aodBrightnessPercent = prefs.getInt(C.KEY_AOD_BRIGHTNESS_PERCENT, C.DEFAULT_AOD_BRIGHTNESS_PERCENT)
                    .coerceIn(20, 100),
                auraIntensityPercent = prefs.getInt(C.KEY_AURA_INTENSITY_PERCENT, C.DEFAULT_AURA_INTENSITY_PERCENT)
                    .coerceIn(0, 100),
                grainPercent = prefs.getInt(C.KEY_GRAIN_PERCENT, C.DEFAULT_GRAIN_PERCENT)
                    .coerceIn(0, 100),
                showClock = prefs.getBoolean(C.KEY_SHOW_CLOCK, C.DEFAULT_SHOW_CLOCK),
                clock24h = prefs.getBoolean(C.KEY_CLOCK_24H, C.DEFAULT_CLOCK_24H),
                showDate = prefs.getBoolean(C.KEY_SHOW_DATE, C.DEFAULT_SHOW_DATE),
                showLyrics = prefs.getBoolean(C.KEY_SHOW_LYRICS, C.DEFAULT_SHOW_LYRICS),
                lyricTextSizeSp = prefs.getInt(C.KEY_LYRIC_TEXT_SIZE_SP, C.DEFAULT_LYRIC_TEXT_SIZE_SP)
                    .coerceIn(16, 36),
                lyricStrokeLevel = prefs.getInt(C.KEY_LYRIC_STROKE_LEVEL, C.DEFAULT_LYRIC_STROKE_LEVEL)
                    .coerceIn(0, 4),
                lyricWidthPercent = prefs.getInt(C.KEY_LYRIC_WIDTH_PERCENT, C.DEFAULT_LYRIC_WIDTH_PERCENT)
                    .coerceIn(48, 92),
                showProgress = prefs.getBoolean(C.KEY_SHOW_PROGRESS, C.DEFAULT_SHOW_PROGRESS),
                minimalMode = prefs.getBoolean(C.KEY_MINIMAL_MODE, C.DEFAULT_MINIMAL_MODE),
                hideOnSensitive = prefs.getBoolean(C.KEY_HIDE_ON_SENSITIVE, C.DEFAULT_HIDE_ON_SENSITIVE),
                burnInMaxX = prefs.getInt(C.KEY_BURN_IN_MAX_X, C.DEFAULT_BURN_IN_MAX_X).coerceIn(0, 48),
                burnInMaxY = prefs.getInt(C.KEY_BURN_IN_MAX_Y, C.DEFAULT_BURN_IN_MAX_Y).coerceIn(0, 64),
                topOffsetDp = prefs.getInt(C.KEY_TOP_OFFSET_DP, C.DEFAULT_TOP_OFFSET_DP).coerceIn(0, 120),
                bottomOffsetDp = prefs.getInt(C.KEY_BOTTOM_OFFSET_DP, C.DEFAULT_BOTTOM_OFFSET_DP).coerceIn(0, 160)
            )
            AuraLog.verboseEnabled = config.verboseLogs
            config
        } catch (t: Throwable) {
            AuraLog.w("Failed to read remote preferences; falling back to safe defaults", t)
            SystemUiConfig()
        }
    }
}
