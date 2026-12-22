package com.aura.aod.xposed

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.SystemClock
import com.aura.aod.shared.AuraLog

/**
 * Snapshot of the currently selected allowlisted media session.
 */
data class ActiveMediaSnapshot(
    val packageName: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val positionMs: Long,
    val lastPositionUpdateElapsedMs: Long,
    val isPlaying: Boolean,
    val playbackStateCode: Int,
    val albumArtThumb: Bitmap?
) {
    fun estimatedPositionMs(): Long {
        if (!isPlaying) return positionMs.coerceAtLeast(0L)
        val delta = (SystemClock.elapsedRealtime() - lastPositionUpdateElapsedMs).coerceAtLeast(0L)
        val estimated = positionMs + delta
        return if (durationMs > 0L) estimated.coerceAtMost(durationMs) else estimated
    }

    fun trackSignature(): String {
        val artHash = if (albumArtThumb != null && !albumArtThumb.isRecycled) albumArtThumb.generationId else 0
        return "$packageName|$title|$artist|$durationMs|$isPlaying|$artHash"
    }
}

/**
 * Phase 1 lifecycle controller using MediaSessionManager directly (never SystemUI's
 * internal MediaDataManager, which retains stale/resumable entries).
 */
class MediaLifecycleController(
    private val context: Context,
    private val mainHandler: Handler,
    private val dozeSettingManager: DozeSettingManager,
    private val configProvider: () -> SystemUiConfig,
    private val onStateChanged: (isMusicActive: Boolean, snapshot: ActiveMediaSnapshot?) -> Unit
) {
    companion object {
        private const val ACTION_PAUSE_TIMEOUT = "com.aura.aod.action.PAUSE_TIMEOUT"
        private const val ACTION_USER_SWITCHED = "android.intent.action.USER_SWITCHED"
        private const val REQUEST_CODE_PAUSE_TIMEOUT = 4201
        private const val THUMB_SIZE_PX = 64
    }

    private val sessionManager: MediaSessionManager? =
        context.getSystemService(MediaSessionManager::class.java)
    private val alarmManager: AlarmManager? =
        context.getSystemService(AlarmManager::class.java)

    private val trackedControllers = LinkedHashMap<MediaSession.Token, MediaController>()
    private val controllerCallbacks = LinkedHashMap<MediaSession.Token, MediaController.Callback>()

    private var registered = false
    private var musicActive = false
    private var pauseTimedOut = false
    private var currentSnapshot: ActiveMediaSnapshot? = null
    private var pendingOffRunnable: Runnable? = null
    private var pauseTimeoutPendingIntent: PendingIntent? = null

    private val activeSessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        try {
            syncControllers(controllers.orEmpty())
            evaluateState("sessions_changed")
        } catch (t: Throwable) {
            AuraLog.w("Error handling active sessions change", t)
        }
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(ctx: Context?, intent: Intent?) {
            try {
                when (intent?.action) {
                    ACTION_PAUSE_TIMEOUT -> {
                        AuraLog.i("Pause timeout expired; turning off music AOD")
                        pauseTimedOut = true
                        evaluateState("pause_timeout")
                    }
                    ACTION_USER_SWITCHED -> {
                        val newUser = intent.getIntExtra("android.intent.extra.user_handle", -1)
                        AuraLog.i("User switched to $newUser; refreshing media sessions")
                        pauseTimedOut = false
                        cancelPendingOff()
                        refreshSessions()
                    }
                }
            } catch (t: Throwable) {
                AuraLog.w("Error in MediaLifecycleController receiver", t)
            }
        }
    }

    fun start() {
        if (registered) return
        val sm = sessionManager ?: run {
            AuraLog.warnOnce("no_msm", "MediaSessionManager unavailable in SystemUI")
            return
        }

        try {
            registerReceivers()
            sm.addOnActiveSessionsChangedListener(activeSessionsListener, null, mainHandler)
            registered = true
            refreshSessions()
            AuraLog.i("Phase 1 MediaLifecycleController started")
        } catch (t: Throwable) {
            AuraLog.e("Failed to start MediaLifecycleController", t)
        }
    }

    fun stop(restoreSetting: Boolean, reason: String) {
        cancelPendingOff()
        cancelPauseTimeout()
        clearControllers()

        if (registered) {
            try {
                sessionManager?.removeOnActiveSessionsChangedListener(activeSessionsListener)
            } catch (_: Throwable) {
            }
            try {
                context.unregisterReceiver(systemReceiver)
            } catch (_: Throwable) {
            }
            registered = false
        }

        musicActive = false
        pauseTimedOut = false
        currentSnapshot = null

        if (restoreSetting) {
            dozeSettingManager.restoreOriginal(reason = reason)
        }
        onStateChanged(false, null)
        AuraLog.i("Phase 1 MediaLifecycleController stopped (reason=$reason)")
    }

    fun onConfigChanged() {
        val cfg = configProvider()
        if (!cfg.masterEnabled) {
            cancelPendingOff()
            cancelPauseTimeout()
            musicActive = false
            pauseTimedOut = false
            dozeSettingManager.restoreOriginal(reason = "kill_switch_disabled")
            onStateChanged(false, null)
            return
        }
        pauseTimedOut = false
        refreshSessions()
    }

    fun isMusicActive(): Boolean = musicActive

    fun getCurrentSnapshot(): ActiveMediaSnapshot? = currentSnapshot

    fun skipToPrevious() {
        val controller = findBestActiveController(configProvider()) ?: return
        try {
            controller.transportControls.skipToPrevious()
            AuraLog.d("Dispatched skipToPrevious to ${controller.packageName}")
        } catch (t: Throwable) {
            AuraLog.w("skipToPrevious failed", t)
        }
    }

    fun togglePlayPause() {
        val controller = findBestActiveController(configProvider()) ?: return
        try {
            if (isActivelyPlaying(controller.playbackState)) {
                controller.transportControls.pause()
                AuraLog.d("Dispatched pause to ${controller.packageName}")
            } else {
                controller.transportControls.play()
                AuraLog.d("Dispatched play to ${controller.packageName}")
            }
        } catch (t: Throwable) {
            AuraLog.w("togglePlayPause failed", t)
        }
    }

    fun skipToNext() {
        val controller = findBestActiveController(configProvider()) ?: return
        try {
            controller.transportControls.skipToNext()
            AuraLog.d("Dispatched skipToNext to ${controller.packageName}")
        } catch (t: Throwable) {
            AuraLog.w("skipToNext failed", t)
        }
    }

    private fun registerReceivers() {
        val filter = IntentFilter().apply {
            addAction(ACTION_PAUSE_TIMEOUT)
            addAction(ACTION_USER_SWITCHED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(systemReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(systemReceiver, filter)
        }
    }

    private fun refreshSessions() {
        try {
            val controllers = sessionManager?.getActiveSessions(null).orEmpty()
            syncControllers(controllers)
            evaluateState("refresh")
        } catch (t: Throwable) {
            AuraLog.warnOnce("getActiveSessions", "getActiveSessions(null) failed: ${t.message}")
        }
    }

    private fun syncControllers(controllers: List<MediaController>) {
        val newTokens = HashSet<MediaSession.Token>(controllers.size)
        for (controller in controllers) {
            newTokens.add(controller.sessionToken)
        }

        // Remove stale controllers
        val iterator = trackedControllers.entries.iterator()
        while (iterator.hasNext()) {
            val (token, controller) = iterator.next()
            if (token !in newTokens) {
                controllerCallbacks.remove(token)?.let { callback ->
                    try {
                        controller.unregisterCallback(callback)
                    } catch (_: Throwable) {
                    }
                }
                iterator.remove()
            }
        }

        // Register callbacks for new controllers
        for (controller in controllers) {
            val token = controller.sessionToken
            if (token in trackedControllers) continue
            val callback = createCallback(token, controller.packageName)
            try {
                controller.registerCallback(callback, mainHandler)
                trackedControllers[token] = controller
                controllerCallbacks[token] = callback
            } catch (t: Throwable) {
                AuraLog.w("Failed to register MediaController.Callback for ${controller.packageName}", t)
            }
        }
    }

    private fun createCallback(token: MediaSession.Token, pkg: String): MediaController.Callback =
        object : MediaController.Callback() {
            override fun onPlaybackStateChanged(state: PlaybackState?) {
                try {
                    AuraLog.d("PlaybackState[$pkg] -> ${state?.state}")
                    if (isActivelyPlaying(state)) {
                        pauseTimedOut = false
                    }
                    evaluateState("playback_state:$pkg")
                } catch (t: Throwable) {
                    AuraLog.w("onPlaybackStateChanged error for $pkg", t)
                }
            }

            override fun onMetadataChanged(metadata: MediaMetadata?) {
                try {
                    AuraLog.d("MetadataChanged[$pkg]")
                    evaluateState("metadata:$pkg")
                } catch (t: Throwable) {
                    AuraLog.w("onMetadataChanged error for $pkg", t)
                }
            }

            override fun onSessionDestroyed() {
                try {
                    AuraLog.d("SessionDestroyed[$pkg]")
                    trackedControllers.remove(token)
                    controllerCallbacks.remove(token)
                    evaluateState("destroyed:$pkg")
                } catch (t: Throwable) {
                    AuraLog.w("onSessionDestroyed error for $pkg", t)
                }
            }
        }

    private fun clearControllers() {
        for ((token, controller) in trackedControllers) {
            controllerCallbacks[token]?.let { callback ->
                try {
                    controller.unregisterCallback(callback)
                } catch (_: Throwable) {
                }
            }
        }
        trackedControllers.clear()
        controllerCallbacks.clear()
    }

    private fun evaluateState(reason: String) {
        val cfg = configProvider()
        if (!cfg.masterEnabled) {
            cancelPendingOff()
            cancelPauseTimeout()
            return
        }

        val matching = findBestActiveController(cfg)
        if (matching != null) {
            val isPlayingNow = isActivelyPlaying(matching.playbackState)
            if (isPlayingNow) {
                pauseTimedOut = false
                cancelPauseTimeout()
            } else if (cfg.pauseTimeoutMinutes > 0 && !pauseTimedOut) {
                schedulePauseTimeoutIfNeeded(cfg.pauseTimeoutMinutes)
            } else if (cfg.pauseTimeoutMinutes <= 0) {
                pauseTimedOut = false
                cancelPauseTimeout()
            }

            if (!pauseTimedOut) {
                cancelPendingOff()
                val snapshot = buildSnapshot(matching)
                val changed = !musicActive || currentSnapshot?.trackSignature() != snapshot.trackSignature()
                musicActive = true
                currentSnapshot = snapshot
                dozeSettingManager.activateForMusic(cfg.wakeSleepCycle)
                if (changed) {
                    AuraLog.d("Music active ($reason): ${snapshot.packageName} - ${snapshot.title} (playing=${snapshot.isPlaying})")
                    onStateChanged(true, snapshot)
                }
                return
            }
        } else {
            cancelPauseTimeout()
            pauseTimedOut = false
        }

        // Inactive transition (debounced so track changes / session recreation don't flicker AOD)
        if (musicActive || dozeSettingManager.isCurrentlyManaging()) {
            scheduleDebouncedOff(cfg.offDebounceMs, reason)
        }
    }

    private fun findBestActiveController(cfg: SystemUiConfig): MediaController? {
        var pausedCandidate: MediaController? = null
        for (controller in trackedControllers.values) {
            val pkg = controller.packageName ?: continue
            if (!cfg.allowAllMediaApps && pkg !in cfg.allowedPackages) continue

            val state = controller.playbackState ?: continue
            if (!isSessionActive(state)) continue

            if (isActivelyPlaying(state)) {
                return controller
            }
            if (pausedCandidate == null) {
                pausedCandidate = controller
            }
        }
        return pausedCandidate
    }

    private fun isSessionActive(state: PlaybackState): Boolean = when (state.state) {
        PlaybackState.STATE_NONE,
        PlaybackState.STATE_STOPPED,
        PlaybackState.STATE_ERROR -> false
        else -> true // Paused still counts as active per spec
    }

    private fun isActivelyPlaying(state: PlaybackState?): Boolean = when (state?.state) {
        PlaybackState.STATE_PLAYING,
        PlaybackState.STATE_BUFFERING,
        PlaybackState.STATE_CONNECTING,
        PlaybackState.STATE_FAST_FORWARDING,
        PlaybackState.STATE_REWINDING,
        PlaybackState.STATE_SKIPPING_TO_NEXT,
        PlaybackState.STATE_SKIPPING_TO_PREVIOUS,
        PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM -> true
        else -> false
    }

    private fun scheduleDebouncedOff(debounceMs: Long, reason: String) {
        if (pendingOffRunnable != null) return
        val task = Runnable {
            pendingOffRunnable = null
            musicActive = false
            currentSnapshot = null
            dozeSettingManager.restoreOriginal(reason = "music_inactive:$reason")
            onStateChanged(false, null)
        }
        pendingOffRunnable = task
        if (debounceMs <= 0L) {
            task.run()
        } else {
            AuraLog.d("Scheduling AOD off in ${debounceMs}ms (reason=$reason)")
            mainHandler.postDelayed(task, debounceMs)
        }
    }

    private fun cancelPendingOff() {
        pendingOffRunnable?.let { mainHandler.removeCallbacks(it) }
        pendingOffRunnable = null
    }

    private fun schedulePauseTimeoutIfNeeded(minutes: Int) {
        if (pauseTimeoutPendingIntent != null) return
        val am = alarmManager ?: return
        val intent = Intent(ACTION_PAUSE_TIMEOUT).setPackage(context.packageName)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val pi = PendingIntent.getBroadcast(context, REQUEST_CODE_PAUSE_TIMEOUT, intent, flags)
        pauseTimeoutPendingIntent = pi

        val triggerAt = SystemClock.elapsedRealtime() + minutes * 60_000L
        am.set(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
        AuraLog.d("Scheduled pause timeout in ${minutes}m")
    }

    private fun cancelPauseTimeout() {
        val pi = pauseTimeoutPendingIntent ?: return
        try {
            alarmManager?.cancel(pi)
            pi.cancel()
        } catch (_: Throwable) {
        }
        pauseTimeoutPendingIntent = null
    }

    private fun buildSnapshot(controller: MediaController): ActiveMediaSnapshot {
        val metadata = controller.metadata
        val state = controller.playbackState
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: "Unknown Track"
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: controller.packageName.orEmpty()
        val duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val rawArt = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val thumb = rawArt?.let { downscaleThumbnail(it) }

        return ActiveMediaSnapshot(
            packageName = controller.packageName.orEmpty(),
            title = title,
            artist = artist,
            durationMs = duration,
            positionMs = state?.position ?: 0L,
            lastPositionUpdateElapsedMs = state?.lastPositionUpdateTime ?: SystemClock.elapsedRealtime(),
            isPlaying = isActivelyPlaying(state),
            playbackStateCode = state?.state ?: PlaybackState.STATE_NONE,
            albumArtThumb = thumb
        )
    }

    private fun downscaleThumbnail(source: Bitmap): Bitmap? = try {
        if (source.isRecycled) null
        else Bitmap.createScaledBitmap(source, THUMB_SIZE_PX, THUMB_SIZE_PX, true)
    } catch (_: Throwable) {
        null
    }
}
