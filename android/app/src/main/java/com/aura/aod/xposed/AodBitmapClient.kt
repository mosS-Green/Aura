package com.aura.aod.xposed

import android.app.KeyguardManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import com.aura.aod.shared.AuraConfigContract as C
import com.aura.aod.shared.AuraLog
import java.util.concurrent.Executors

/**
 * Fetches rendered AOD bitmaps from Aura's UID/permission-protected ContentProvider.
 * Holds a short capped PARTIAL_WAKE_LOCK per update and always releases it immediately.
 */
class AodBitmapClient(private val context: Context) {

    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "AuraAOD-Renderer").apply { isDaemon = true }
    }

    private val powerManager: PowerManager? = context.getSystemService(PowerManager::class.java)
    private val keyguardManager: KeyguardManager? = context.getSystemService(KeyguardManager::class.java)

    private val providerUri: Uri = Uri.parse(C.PROVIDER_URI)
    private val imageUri: Uri = Uri.parse("${C.PROVIDER_URI}/${C.RENDERED_IMAGE_PATH}")

    fun fetchLyricsAsync(
        artist: String,
        title: String,
        onComplete: (LongArray, Array<String>) -> Unit
    ) {
        executor.execute {
            val wakeLock = acquireShortWakeLock()
            try {
                val isSecure = try {
                    keyguardManager?.isDeviceLocked == true && keyguardManager?.isKeyguardSecure == true
                } catch (_: Throwable) {
                    false
                }
                val allowPrivate = try {
                    Settings.Secure.getInt(
                        context.contentResolver,
                        "lock_screen_allow_private_notifications",
                        1
                    ) == 1
                } catch (_: Throwable) {
                    false
                }
                val args = Bundle().apply {
                    putString(C.EXTRA_ARTIST, artist)
                    putString(C.EXTRA_TITLE, title)
                    putBoolean(C.EXTRA_LOCKSCREEN_SECURE, isSecure)
                    putBoolean(C.EXTRA_ALLOW_PRIVATE, allowPrivate)
                }
                val result = context.contentResolver.call(providerUri, C.METHOD_FETCH_LYRICS, null, args)
                if (result?.getBoolean(C.RESULT_OK, false) == true) {
                    val times = result.getLongArray(C.RESULT_LYRIC_TIMES) ?: LongArray(0)
                    val texts = result.getStringArray(C.RESULT_LYRIC_TEXTS) ?: emptyArray()
                    onComplete(times, texts)
                } else {
                    onComplete(LongArray(0), emptyArray())
                }
            } catch (t: Throwable) {
                AuraLog.warnOnce("lyrics_ipc", "AuraContentProvider fetch_lyrics failed: ${t.message}")
                onComplete(LongArray(0), emptyArray())
            } finally {
                releaseWakeLock(wakeLock)
            }
        }
    }

    fun requestRenderAsync(
        snapshot: ActiveMediaSnapshot,
        width: Int,
        height: Int,
        burnInX: Int,
        burnInY: Int,
        onComplete: (Bitmap?) -> Unit
    ) {
        executor.execute {
            val wakeLock = acquireShortWakeLock()
            try {
                val bitmap = renderAndFetch(snapshot, width, height, burnInX, burnInY)
                onComplete(bitmap)
            } catch (t: Throwable) {
                AuraLog.warnOnce("render_ipc", "AuraContentProvider render failed: ${t.message}")
                onComplete(null)
            } finally {
                releaseWakeLock(wakeLock)
            }
        }
    }

    fun shutdown() {
        executor.shutdownNow()
    }

    private fun renderAndFetch(
        snapshot: ActiveMediaSnapshot,
        width: Int,
        height: Int,
        burnInX: Int,
        burnInY: Int
    ): Bitmap? {
        val isSecure = try {
            keyguardManager?.isDeviceLocked == true && keyguardManager?.isKeyguardSecure == true
        } catch (_: Throwable) {
            false
        }
        val allowPrivate = try {
            Settings.Secure.getInt(
                context.contentResolver,
                "lock_screen_allow_private_notifications",
                1
            ) == 1
        } catch (_: Throwable) {
            false
        }

        val args = Bundle().apply {
            putString(C.EXTRA_TITLE, snapshot.title)
            putString(C.EXTRA_ARTIST, snapshot.artist)
            putString(C.EXTRA_PACKAGE, snapshot.packageName)
            putLong(C.EXTRA_DURATION_MS, snapshot.durationMs)
            putLong(C.EXTRA_POSITION_MS, snapshot.estimatedPositionMs())
            putBoolean(C.EXTRA_IS_PLAYING, snapshot.isPlaying)
            putInt(C.EXTRA_WIDTH, width.coerceIn(360, 1080))
            putInt(C.EXTRA_HEIGHT, height.coerceIn(640, 2400))
            putInt(C.EXTRA_BURN_IN_X, burnInX)
            putInt(C.EXTRA_BURN_IN_Y, burnInY)
            putBoolean(C.EXTRA_LOCKSCREEN_SECURE, isSecure)
            putBoolean(C.EXTRA_ALLOW_PRIVATE, allowPrivate)
            snapshot.albumArtThumb?.let { thumb ->
                if (!thumb.isRecycled) {
                    putParcelable(C.EXTRA_ALBUM_ART_THUMB, thumb)
                }
            }
        }

        val result = context.contentResolver.call(providerUri, C.METHOD_RENDER, null, args)
        if (result?.getBoolean(C.RESULT_OK, false) != true) {
            val err = result?.getString(C.RESULT_ERROR) ?: "unknown"
            AuraLog.warnOnce("render_result", "Provider render returned error: $err")
            return null
        }

        context.contentResolver.openFileDescriptor(imageUri, "r")?.use { pfd ->
            val options = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            return BitmapFactory.decodeFileDescriptor(pfd.fileDescriptor, null, options)
        }
        return null
    }

    private fun acquireShortWakeLock(): PowerManager.WakeLock? = try {
        powerManager?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "AuraAOD:RenderUpdate")?.apply {
            setReferenceCounted(false)
            acquire(3000L)
        }
    } catch (_: Throwable) {
        null
    }

    private fun releaseWakeLock(wakeLock: PowerManager.WakeLock?) {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock.release()
            }
        } catch (_: Throwable) {
        }
    }
}
