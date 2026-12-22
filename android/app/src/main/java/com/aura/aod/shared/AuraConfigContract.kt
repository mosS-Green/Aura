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
    const val METHOD_FETCH_LYRICS = "fetch_lyrics"
    const val METHOD_PING = "ping"

    // IPC bundle keys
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
    const val RESULT_LYRIC_TIMES = "lyric_times"
    const val RESULT_LYRIC_TEXTS = "lyric_texts"

    // Remote preference keys (written by UI via XposedService, read live by SystemUI hook)
    const val KEY_MASTER_ENABLED = "master_enabled"
    const val KEY_PHASE2_CUSTOM_AOD = "phase2_custom_aod"
    const val KEY_ALLOW_ALL_MEDIA_APPS = "allow_all_media_apps"
    const val KEY_ALLOWED_PACKAGES = "allowed_packages"
    const val KEY_OFF_DEBOUNCE_MS = "off_debounce_ms"
    const val KEY_PAUSE_TIMEOUT_MINUTES = "pause_timeout_minutes"
    const val KEY_WAKE_SLEEP_CYCLE = "wake_sleep_cycle"
    const val KEY_VERBOSE_LOGS = "verbose_logs"

    // Visual & dynamic AOD keys
    const val KEY_DYNAMIC_AOD_MODE = "dynamic_aod_mode"
    const val KEY_SHOW_BG_AURA = "show_bg_aura"
    const val KEY_SHOW_CONTROLS = "show_controls"
    const val KEY_AOD_BRIGHTNESS_PERCENT = "aod_brightness_percent"
    const val KEY_AURA_INTENSITY_PERCENT = "aura_intensity_percent"
    const val KEY_GRAIN_PERCENT = "grain_percent"
    const val KEY_SHOW_CLOCK = "show_clock"
    const val KEY_CLOCK_24H = "clock_24h"
    const val KEY_SHOW_DATE = "show_date"
    const val KEY_SHOW_LYRICS = "show_lyrics"
    const val KEY_LYRIC_TEXT_SIZE_SP = "lyric_text_size_sp"
    const val KEY_LYRIC_STROKE_LEVEL = "lyric_stroke_level"
    const val KEY_LYRIC_WIDTH_PERCENT = "lyric_width_percent"
    const val KEY_SHOW_PROGRESS = "show_progress"
    const val KEY_MINIMAL_MODE = "minimal_mode"
    const val KEY_HIDE_ON_SENSITIVE = "hide_on_sensitive"
    const val KEY_BURN_IN_MAX_X = "burn_in_max_x"
    const val KEY_BURN_IN_MAX_Y = "burn_in_max_y"
    const val KEY_TOP_OFFSET_DP = "top_offset_dp"
    const val KEY_BOTTOM_OFFSET_DP = "bottom_offset_dp"
    const val KEY_USE_DYNAMIC_COLOR = "use_dynamic_color"

    // Safe defaults
    const val DEFAULT_MASTER_ENABLED = false
    const val DEFAULT_PHASE2_CUSTOM_AOD = false
    const val DEFAULT_ALLOW_ALL_MEDIA_APPS = false
    const val DEFAULT_OFF_DEBOUNCE_MS = 5000
    const val DEFAULT_PAUSE_TIMEOUT_MINUTES = 0
    const val DEFAULT_WAKE_SLEEP_CYCLE = false
    const val DEFAULT_VERBOSE_LOGS = true

    const val DEFAULT_DYNAMIC_AOD_MODE = true
    const val DEFAULT_SHOW_BG_AURA = true
    const val DEFAULT_SHOW_CONTROLS = true
    const val DEFAULT_AOD_BRIGHTNESS_PERCENT = 62
    const val DEFAULT_AURA_INTENSITY_PERCENT = 72
    const val DEFAULT_GRAIN_PERCENT = 40
    const val DEFAULT_SHOW_CLOCK = true
    const val DEFAULT_CLOCK_24H = true
    const val DEFAULT_SHOW_DATE = false
    const val DEFAULT_SHOW_LYRICS = true
    const val DEFAULT_LYRIC_TEXT_SIZE_SP = 24
    const val DEFAULT_LYRIC_STROKE_LEVEL = 2
    const val DEFAULT_LYRIC_WIDTH_PERCENT = 72
    const val DEFAULT_SHOW_PROGRESS = true
    const val DEFAULT_MINIMAL_MODE = false
    const val DEFAULT_HIDE_ON_SENSITIVE = true
    const val DEFAULT_BURN_IN_MAX_X = 12
    const val DEFAULT_BURN_IN_MAX_Y = 20
    const val DEFAULT_TOP_OFFSET_DP = 24
    const val DEFAULT_BOTTOM_OFFSET_DP = 44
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
