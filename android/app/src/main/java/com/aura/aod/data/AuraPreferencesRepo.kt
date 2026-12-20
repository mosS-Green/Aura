package com.aura.aod.data

import android.content.Context
import android.content.SharedPreferences
import com.aura.aod.render.AuraRenderOptions
import com.aura.aod.shared.AuraConfigContract as C
import com.aura.aod.shared.AuraLog
import io.github.libxposed.service.XposedService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class AuraUiSettings(
    val setupCompleted: Boolean = false,
    val masterEnabled: Boolean = C.DEFAULT_MASTER_ENABLED,
    val phase2CustomAod: Boolean = C.DEFAULT_PHASE2_CUSTOM_AOD,
    val allowAllMediaApps: Boolean = C.DEFAULT_ALLOW_ALL_MEDIA_APPS,
    val allowedPackages: Set<String> = C.DEFAULT_ALLOWED_PACKAGES,
    val offDebounceMs: Int = C.DEFAULT_OFF_DEBOUNCE_MS,
    val pauseTimeoutMinutes: Int = C.DEFAULT_PAUSE_TIMEOUT_MINUTES,
    val wakeSleepCycle: Boolean = C.DEFAULT_WAKE_SLEEP_CYCLE,
    val verboseLogs: Boolean = C.DEFAULT_VERBOSE_LOGS,
    val aodBrightnessPercent: Int = C.DEFAULT_AOD_BRIGHTNESS_PERCENT,
    val auraIntensityPercent: Int = C.DEFAULT_AURA_INTENSITY_PERCENT,
    val grainPercent: Int = C.DEFAULT_GRAIN_PERCENT,
    val showClock: Boolean = C.DEFAULT_SHOW_CLOCK,
    val clock24h: Boolean = C.DEFAULT_CLOCK_24H,
    val showDate: Boolean = C.DEFAULT_SHOW_DATE,
    val showLyrics: Boolean = C.DEFAULT_SHOW_LYRICS,
    val showProgress: Boolean = C.DEFAULT_SHOW_PROGRESS,
    val minimalMode: Boolean = C.DEFAULT_MINIMAL_MODE,
    val hideOnSensitive: Boolean = C.DEFAULT_HIDE_ON_SENSITIVE,
    val burnInMaxX: Int = C.DEFAULT_BURN_IN_MAX_X,
    val burnInMaxY: Int = C.DEFAULT_BURN_IN_MAX_Y,
    val useDynamicColor: Boolean = C.DEFAULT_USE_DYNAMIC_COLOR
) {
    fun toRenderOptions(): AuraRenderOptions = AuraRenderOptions(
        brightnessPercent = aodBrightnessPercent,
        auraIntensityPercent = auraIntensityPercent,
        grainPercent = grainPercent,
        showClock = showClock,
        clock24h = clock24h,
        showDate = showDate,
        showLyrics = showLyrics,
        showProgress = showProgress,
        minimalMode = minimalMode,
        hideOnSensitive = hideOnSensitive
    )
}

/**
 * Persists user settings locally (so the preview UI always works) and mirrors
 * module-facing keys into Vector's RemotePreferences whenever XposedService is bound.
 */
class AuraPreferencesRepo private constructor(context: Context) {

    companion object {
        private const val LOCAL_PREFS_NAME = "aura_aod_local_prefs"
        private const val KEY_SETUP_COMPLETED = "setup_completed"

        @Volatile
        private var instance: AuraPreferencesRepo? = null

        fun get(context: Context): AuraPreferencesRepo =
            instance ?: synchronized(this) {
                instance ?: AuraPreferencesRepo(context.applicationContext).also { instance = it }
            }
    }

    private val localPrefs: SharedPreferences =
        context.getSharedPreferences(LOCAL_PREFS_NAME, Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(readFromPrefs(localPrefs))
    val settings: StateFlow<AuraUiSettings> = _settings.asStateFlow()

    fun currentRenderOptions(): AuraRenderOptions = _settings.value.toRenderOptions()

    fun update(transform: (AuraUiSettings) -> AuraUiSettings) {
        val next = transform(_settings.value)
        writeToLocal(next)
        writeToRemoteIfConnected(next)
        _settings.value = next
    }

    fun syncLocalToRemote(service: XposedService) {
        try {
            val remote = service.getRemotePreferences(C.PREFS_GROUP)
            val current = _settings.value
            writeRemoteValues(remote, current)
            AuraLog.d("Synced local Aura settings to Vector RemotePreferences")
        } catch (t: Throwable) {
            AuraLog.warnOnce("remote_sync", "Unable to write RemotePreferences: ${t.message}")
        }
    }

    private fun readFromPrefs(prefs: SharedPreferences): AuraUiSettings {
        val rawSet = prefs.getStringSet(C.KEY_ALLOWED_PACKAGES, null)
        return AuraUiSettings(
            setupCompleted = prefs.getBoolean(KEY_SETUP_COMPLETED, false),
            masterEnabled = prefs.getBoolean(C.KEY_MASTER_ENABLED, C.DEFAULT_MASTER_ENABLED),
            phase2CustomAod = prefs.getBoolean(C.KEY_PHASE2_CUSTOM_AOD, C.DEFAULT_PHASE2_CUSTOM_AOD),
            allowAllMediaApps = prefs.getBoolean(C.KEY_ALLOW_ALL_MEDIA_APPS, C.DEFAULT_ALLOW_ALL_MEDIA_APPS),
            allowedPackages = rawSet?.toSet() ?: C.DEFAULT_ALLOWED_PACKAGES,
            offDebounceMs = prefs.getInt(C.KEY_OFF_DEBOUNCE_MS, C.DEFAULT_OFF_DEBOUNCE_MS),
            pauseTimeoutMinutes = prefs.getInt(C.KEY_PAUSE_TIMEOUT_MINUTES, C.DEFAULT_PAUSE_TIMEOUT_MINUTES),
            wakeSleepCycle = prefs.getBoolean(C.KEY_WAKE_SLEEP_CYCLE, C.DEFAULT_WAKE_SLEEP_CYCLE),
            verboseLogs = prefs.getBoolean(C.KEY_VERBOSE_LOGS, C.DEFAULT_VERBOSE_LOGS),
            aodBrightnessPercent = prefs.getInt(C.KEY_AOD_BRIGHTNESS_PERCENT, C.DEFAULT_AOD_BRIGHTNESS_PERCENT),
            auraIntensityPercent = prefs.getInt(C.KEY_AURA_INTENSITY_PERCENT, C.DEFAULT_AURA_INTENSITY_PERCENT),
            grainPercent = prefs.getInt(C.KEY_GRAIN_PERCENT, C.DEFAULT_GRAIN_PERCENT),
            showClock = prefs.getBoolean(C.KEY_SHOW_CLOCK, C.DEFAULT_SHOW_CLOCK),
            clock24h = prefs.getBoolean(C.KEY_CLOCK_24H, C.DEFAULT_CLOCK_24H),
            showDate = prefs.getBoolean(C.KEY_SHOW_DATE, C.DEFAULT_SHOW_DATE),
            showLyrics = prefs.getBoolean(C.KEY_SHOW_LYRICS, C.DEFAULT_SHOW_LYRICS),
            showProgress = prefs.getBoolean(C.KEY_SHOW_PROGRESS, C.DEFAULT_SHOW_PROGRESS),
            minimalMode = prefs.getBoolean(C.KEY_MINIMAL_MODE, C.DEFAULT_MINIMAL_MODE),
            hideOnSensitive = prefs.getBoolean(C.KEY_HIDE_ON_SENSITIVE, C.DEFAULT_HIDE_ON_SENSITIVE),
            burnInMaxX = prefs.getInt(C.KEY_BURN_IN_MAX_X, C.DEFAULT_BURN_IN_MAX_X),
            burnInMaxY = prefs.getInt(C.KEY_BURN_IN_MAX_Y, C.DEFAULT_BURN_IN_MAX_Y),
            useDynamicColor = prefs.getBoolean(C.KEY_USE_DYNAMIC_COLOR, C.DEFAULT_USE_DYNAMIC_COLOR)
        )
    }

    private fun writeToLocal(s: AuraUiSettings) {
        localPrefs.edit()
            .putBoolean(KEY_SETUP_COMPLETED, s.setupCompleted)
            .putBoolean(C.KEY_MASTER_ENABLED, s.masterEnabled)
            .putBoolean(C.KEY_PHASE2_CUSTOM_AOD, s.phase2CustomAod)
            .putBoolean(C.KEY_ALLOW_ALL_MEDIA_APPS, s.allowAllMediaApps)
            .putStringSet(C.KEY_ALLOWED_PACKAGES, LinkedHashSet(s.allowedPackages))
            .putInt(C.KEY_OFF_DEBOUNCE_MS, s.offDebounceMs)
            .putInt(C.KEY_PAUSE_TIMEOUT_MINUTES, s.pauseTimeoutMinutes)
            .putBoolean(C.KEY_WAKE_SLEEP_CYCLE, s.wakeSleepCycle)
            .putBoolean(C.KEY_VERBOSE_LOGS, s.verboseLogs)
            .putInt(C.KEY_AOD_BRIGHTNESS_PERCENT, s.aodBrightnessPercent)
            .putInt(C.KEY_AURA_INTENSITY_PERCENT, s.auraIntensityPercent)
            .putInt(C.KEY_GRAIN_PERCENT, s.grainPercent)
            .putBoolean(C.KEY_SHOW_CLOCK, s.showClock)
            .putBoolean(C.KEY_CLOCK_24H, s.clock24h)
            .putBoolean(C.KEY_SHOW_DATE, s.showDate)
            .putBoolean(C.KEY_SHOW_LYRICS, s.showLyrics)
            .putBoolean(C.KEY_SHOW_PROGRESS, s.showProgress)
            .putBoolean(C.KEY_MINIMAL_MODE, s.minimalMode)
            .putBoolean(C.KEY_HIDE_ON_SENSITIVE, s.hideOnSensitive)
            .putInt(C.KEY_BURN_IN_MAX_X, s.burnInMaxX)
            .putInt(C.KEY_BURN_IN_MAX_Y, s.burnInMaxY)
            .putBoolean(C.KEY_USE_DYNAMIC_COLOR, s.useDynamicColor)
            .apply()
    }

    private fun writeToRemoteIfConnected(s: AuraUiSettings) {
        val svc = AuraApp.xposedService ?: return
        try {
            val remote = svc.getRemotePreferences(C.PREFS_GROUP)
            writeRemoteValues(remote, s)
        } catch (t: Throwable) {
            AuraLog.warnOnce("remote_write", "Failed writing RemotePreferences: ${t.message}")
        }
    }

    private fun writeRemoteValues(prefs: SharedPreferences, s: AuraUiSettings) {
        prefs.edit()
            .putBoolean(C.KEY_MASTER_ENABLED, s.masterEnabled)
            .putBoolean(C.KEY_PHASE2_CUSTOM_AOD, s.phase2CustomAod)
            .putBoolean(C.KEY_ALLOW_ALL_MEDIA_APPS, s.allowAllMediaApps)
            .putStringSet(C.KEY_ALLOWED_PACKAGES, LinkedHashSet(s.allowedPackages))
            .putInt(C.KEY_OFF_DEBOUNCE_MS, s.offDebounceMs)
            .putInt(C.KEY_PAUSE_TIMEOUT_MINUTES, s.pauseTimeoutMinutes)
            .putBoolean(C.KEY_WAKE_SLEEP_CYCLE, s.wakeSleepCycle)
            .putBoolean(C.KEY_VERBOSE_LOGS, s.verboseLogs)
            .putInt(C.KEY_BURN_IN_MAX_X, s.burnInMaxX)
            .putInt(C.KEY_BURN_IN_MAX_Y, s.burnInMaxY)
            .putBoolean(C.KEY_HIDE_ON_SENSITIVE, s.hideOnSensitive)
            .apply()
    }
}
