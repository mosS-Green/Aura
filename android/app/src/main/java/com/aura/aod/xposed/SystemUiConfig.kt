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
    val burnInMaxX: Int = C.DEFAULT_BURN_IN_MAX_X,
    val burnInMaxY: Int = C.DEFAULT_BURN_IN_MAX_Y,
    val hideOnSensitive: Boolean = C.DEFAULT_HIDE_ON_SENSITIVE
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
                burnInMaxX = prefs.getInt(C.KEY_BURN_IN_MAX_X, C.DEFAULT_BURN_IN_MAX_X).coerceIn(0, 48),
                burnInMaxY = prefs.getInt(C.KEY_BURN_IN_MAX_Y, C.DEFAULT_BURN_IN_MAX_Y).coerceIn(0, 64),
                hideOnSensitive = prefs.getBoolean(C.KEY_HIDE_ON_SENSITIVE, C.DEFAULT_HIDE_ON_SENSITIVE)
            )
            AuraLog.verboseEnabled = config.verboseLogs
            config
        } catch (t: Throwable) {
            AuraLog.w("Failed to read remote preferences; falling back to safe defaults", t)
            SystemUiConfig()
        }
    }
}
