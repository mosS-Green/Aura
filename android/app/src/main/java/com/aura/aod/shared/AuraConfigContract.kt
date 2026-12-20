package com.aura.aod.shared

/**
 * Pure Android-SDK contract shared between the settings app, ContentProvider,
 * and the lightweight hook code running inside com.android.systemui.
 * Keep free of AndroidX/Compose dependencies so SystemUI classloading stays minimal.
 */
object AuraConfigContract {
    const val LOG_TAG = "AuraAOD"
    const val TARGET_SYSTEMUI_PACKAGE = "com.android.systemui"
    const val MODULE_PACKAGE = "com.aura.aod"

    const val PREFS_GROUP = "aura_aod_config"
    const val BACKUP_PREFS_NAME = "aura_aod_systemui_backup"

    const val PROVIDER_AUTHORITY = "com.aura.aod.provider"
    const val PROVIDER_URI = "content://$PROVIDER_AUTHORITY"
    const val RENDERED_IMAGE_PATH = "aod.png"
    const val METHOD_RENDER = "render_aod"
    const val METHOD_PING = "ping"

    // IPC bundle keys for METHOD_RENDER
    const val EXTRA_TITLE = "title"
    const val EXTRA_ARTIST = "artist"
    const val EXTRA_PACKAGE = "package"
    const val EXTRA_DURATION_MS = "duration_ms"
    const val EXTRA_POSITION_MS = "position_ms"
    const val EXTRA_IS_PLAYING = "is_playing"
    const val EXTRA_WIDTH = "width"
    const val EXTRA_HEIGHT = "height"
    const val EXTRA_BURN_IN_X = "burn_in_x"
    const val EXTRA_BURN_IN_Y = "burn_in_y"
    const val EXTRA_LOCKSCREEN_SECURE = "lockscreen_secure"
    const val EXTRA_ALLOW_PRIVATE = "allow_private"
    const val EXTRA_ALBUM_ART_THUMB = "album_art_thumb"

    // IPC result keys
    const val RESULT_OK = "ok"
    const val RESULT_ERROR = "error"
    const val RESULT_REDACTED = "redacted"
    const val RESULT_IMAGE_TIMESTAMP = "timestamp"

    // Remote preference keys (written by UI via XposedService, read by SystemUI hook)
    const val KEY_MASTER_ENABLED = "master_enabled"
    const val KEY_PHASE2_CUSTOM_AOD = "phase2_custom_aod"
    const val KEY_ALLOW_ALL_MEDIA_APPS = "allow_all_media_apps"
    const val KEY_ALLOWED_PACKAGES = "allowed_packages"
    const val KEY_OFF_DEBOUNCE_MS = "off_debounce_ms"
    const val KEY_PAUSE_TIMEOUT_MINUTES = "pause_timeout_minutes"
    const val KEY_WAKE_SLEEP_CYCLE = "wake_sleep_cycle"
    const val KEY_VERBOSE_LOGS = "verbose_logs"

    // Visual design keys (used by renderer & preview)
    const val KEY_AOD_BRIGHTNESS_PERCENT = "aod_brightness_percent"
    const val KEY_AURA_INTENSITY_PERCENT = "aura_intensity_percent"
    const val KEY_GRAIN_PERCENT = "grain_percent"
    const val KEY_SHOW_CLOCK = "show_clock"
    const val KEY_CLOCK_24H = "clock_24h"
    const val KEY_SHOW_DATE = "show_date"
    const val KEY_SHOW_LYRICS = "show_lyrics"
    const val KEY_SHOW_PROGRESS = "show_progress"
    const val KEY_MINIMAL_MODE = "minimal_mode"
    const val KEY_HIDE_ON_SENSITIVE = "hide_on_sensitive"
    const val KEY_BURN_IN_MAX_X = "burn_in_max_x"
    const val KEY_BURN_IN_MAX_Y = "burn_in_max_y"
    const val KEY_USE_DYNAMIC_COLOR = "use_dynamic_color"

    // Safe defaults: master defaults to false on fresh install for safety.
    const val DEFAULT_MASTER_ENABLED = false
    const val DEFAULT_PHASE2_CUSTOM_AOD = false
    const val DEFAULT_ALLOW_ALL_MEDIA_APPS = false
    const val DEFAULT_OFF_DEBOUNCE_MS = 5000
    const val DEFAULT_PAUSE_TIMEOUT_MINUTES = 0
    const val DEFAULT_WAKE_SLEEP_CYCLE = false
    const val DEFAULT_VERBOSE_LOGS = true

    const val DEFAULT_AOD_BRIGHTNESS_PERCENT = 48
    const val DEFAULT_AURA_INTENSITY_PERCENT = 65
    const val DEFAULT_GRAIN_PERCENT = 45
    const val DEFAULT_SHOW_CLOCK = true
    const val DEFAULT_CLOCK_24H = true
    const val DEFAULT_SHOW_DATE = false
    const val DEFAULT_SHOW_LYRICS = false
    const val DEFAULT_SHOW_PROGRESS = true
    const val DEFAULT_MINIMAL_MODE = false
    const val DEFAULT_HIDE_ON_SENSITIVE = true
    const val DEFAULT_BURN_IN_MAX_X = 12
    const val DEFAULT_BURN_IN_MAX_Y = 24
    const val DEFAULT_USE_DYNAMIC_COLOR = true

    val DEFAULT_ALLOWED_PACKAGES: Set<String> = linkedSetOf(
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "com.apple.android.music",
        "com.aspiro.tidal",
        "com.maxmpz.audioplayer",
        "org.videolan.vlc",
        "deezer.android.app",
        "com.amazon.mp3",
        "com.soundcloud.android",
        "com.bandcamp.android",
        "in.krosbits.musicolet",
        "com.symfonium.music.player",
        "org.lineageos.eleven"
    )
}
