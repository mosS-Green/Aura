package com.aura.aod.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.content.pm.PackageManager
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.os.Binder
import android.os.Build
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.os.Process
import com.aura.aod.data.AuraPreferencesRepo
import com.aura.aod.render.AuraBitmapRenderer
import com.aura.aod.render.AuraRenderRequest
import com.aura.aod.render.LyricsFetcher
import com.aura.aod.render.PaletteExtractor
import com.aura.aod.shared.AuraConfigContract as C
import com.aura.aod.shared.AuraLog
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream

/**
 * Security-hardened ContentProvider used solely by com.android.systemui (and our own app)
 * to render static Aura AOD PNG bitmaps on track change and minute tick.
 *
 * Caller authorization enforces:
 *   1. Own app UID (Process.myUid()), OR
 *   2. com.android.systemui holding signature|privileged permission MEDIA_CONTENT_CONTROL
 *      or STATUS_BAR_SERVICE.
 */
class AuraContentProvider : ContentProvider() {

    private val renderLock = Any()

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        if (!isAuthorizedCaller()) {
            val uid = Binder.getCallingUid()
            AuraLog.w("Rejected unauthorized provider call($method) from uid=$uid")
            return Bundle().apply {
                putBoolean(C.RESULT_OK, false)
                putString(C.RESULT_ERROR, "unauthorized_caller")
            }
        }

        return when (method) {
            C.METHOD_PING -> Bundle().apply {
                putBoolean(C.RESULT_OK, true)
                putString("version", "0.2.0")
            }
            C.METHOD_FETCH_LYRICS -> handleFetchLyrics(extras)
            C.METHOD_RENDER -> handleRender(extras)
            else -> Bundle().apply {
                putBoolean(C.RESULT_OK, false)
                putString(C.RESULT_ERROR, "unknown_method:$method")
            }
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (!isAuthorizedCaller()) {
            throw SecurityException("Unauthorized caller for AuraContentProvider")
        }
        if (uri.lastPathSegment != C.RENDERED_IMAGE_PATH) {
            throw FileNotFoundException("Unknown URI path: $uri")
        }
        val file = renderedImageFile()
        if (!file.exists()) {
            throw FileNotFoundException("No rendered AOD bitmap cached yet")
        }
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    private fun handleFetchLyrics(extras: Bundle?): Bundle {
        if (extras == null) {
            return Bundle().apply {
                putBoolean(C.RESULT_OK, false)
                putString(C.RESULT_ERROR, "missing_extras")
            }
        }
        val ctx = context ?: return Bundle().apply {
            putBoolean(C.RESULT_OK, false)
            putString(C.RESULT_ERROR, "no_context")
        }
        return try {
            val prefsRepo = AuraPreferencesRepo.get(ctx)
            val options = prefsRepo.currentRenderOptions()
            val isSecure = extras.getBoolean(C.EXTRA_LOCKSCREEN_SECURE, false)
            val allowPrivate = extras.getBoolean(C.EXTRA_ALLOW_PRIVATE, true)
            val redacted = options.hideOnSensitive && isSecure && !allowPrivate
            if (redacted || !options.showLyrics || options.minimalMode) {
                return Bundle().apply {
                    putBoolean(C.RESULT_OK, true)
                    putBoolean(C.RESULT_REDACTED, redacted)
                    putLongArray(C.RESULT_LYRIC_TIMES, LongArray(0))
                    putStringArray(C.RESULT_LYRIC_TEXTS, emptyArray())
                }
            }
            val artist = extras.getString(C.EXTRA_ARTIST, "").orEmpty()
            val title = extras.getString(C.EXTRA_TITLE, "").orEmpty()
            val lyrics = LyricsFetcher.getOrFetchSyncedLyrics(artist, title)
            Bundle().apply {
                putBoolean(C.RESULT_OK, true)
                putBoolean(C.RESULT_REDACTED, false)
                putLongArray(C.RESULT_LYRIC_TIMES, LongArray(lyrics.size) { lyrics[it].timeMs })
                putStringArray(C.RESULT_LYRIC_TEXTS, Array(lyrics.size) { lyrics[it].text })
            }
        } catch (t: Throwable) {
            AuraLog.w("AuraContentProvider fetch_lyrics failed", t)
            Bundle().apply {
                putBoolean(C.RESULT_OK, false)
                putString(C.RESULT_ERROR, t.message ?: "lyrics_exception")
            }
        }
    }

    private fun handleRender(extras: Bundle?): Bundle {
        if (extras == null) {
            return Bundle().apply {
                putBoolean(C.RESULT_OK, false)
                putString(C.RESULT_ERROR, "missing_extras")
            }
        }
        val ctx = context ?: return Bundle().apply {
            putBoolean(C.RESULT_OK, false)
            putString(C.RESULT_ERROR, "no_context")
        }

        return try {
            val prefsRepo = AuraPreferencesRepo.get(ctx)
            val options = prefsRepo.currentRenderOptions()

            val title = extras.getString(C.EXTRA_TITLE, "Now Playing").orEmpty()
            val artist = extras.getString(C.EXTRA_ARTIST, "").orEmpty()
            val pkg = extras.getString(C.EXTRA_PACKAGE, "").orEmpty()
            val durationMs = extras.getLong(C.EXTRA_DURATION_MS, 0L)
            val positionMs = extras.getLong(C.EXTRA_POSITION_MS, 0L)
            val isPlaying = extras.getBoolean(C.EXTRA_IS_PLAYING, false)
            val width = extras.getInt(C.EXTRA_WIDTH, 720)
            val height = extras.getInt(C.EXTRA_HEIGHT, 1600)
            val burnInX = extras.getInt(C.EXTRA_BURN_IN_X, 0)
            val burnInY = extras.getInt(C.EXTRA_BURN_IN_Y, 0)
            val isSecure = extras.getBoolean(C.EXTRA_LOCKSCREEN_SECURE, false)
            val allowPrivate = extras.getBoolean(C.EXTRA_ALLOW_PRIVATE, true)

            // Respect lockscreen hide-sensitive-content setting
            val redacted = options.hideOnSensitive && isSecure && !allowPrivate

            val artThumb: Bitmap? = readBitmapParcelable(extras, C.EXTRA_ALBUM_ART_THUMB)
            val auraColors = PaletteExtractor.extractThreeColors(artThumb)
            val lyrics = if (!redacted && options.showLyrics && !options.minimalMode) {
                LyricsFetcher.getOrFetchSyncedLyrics(artist, title)
            } else {
                emptyList()
            }

            val request = AuraRenderRequest(
                title = title,
                artist = artist,
                packageName = pkg,
                durationMs = durationMs,
                positionMs = positionMs,
                isPlaying = isPlaying,
                width = width,
                height = height,
                burnInX = burnInX,
                burnInY = burnInY,
                redacted = redacted,
                auraColors = auraColors,
                lyrics = lyrics,
                options = options
            )

            val rendered = AuraBitmapRenderer.render(request)
            val outFile = renderedImageFile()
            synchronized(renderLock) {
                val tempFile = File(ctx.cacheDir, "${C.RENDERED_IMAGE_PATH}.tmp")
                FileOutputStream(tempFile).use { stream ->
                    rendered.compress(Bitmap.CompressFormat.PNG, 90, stream)
                    stream.flush()
                }
                rendered.recycle()
                if (!tempFile.renameTo(outFile)) {
                    tempFile.copyTo(outFile, overwrite = true)
                    tempFile.delete()
                }
            }

            Bundle().apply {
                putBoolean(C.RESULT_OK, true)
                putBoolean(C.RESULT_REDACTED, redacted)
                putLong(C.RESULT_IMAGE_TIMESTAMP, System.currentTimeMillis())
            }
        } catch (t: Throwable) {
            AuraLog.e("AuraContentProvider render failed", t)
            Bundle().apply {
                putBoolean(C.RESULT_OK, false)
                putString(C.RESULT_ERROR, t.message ?: "render_exception")
            }
        }
    }

    private fun renderedImageFile(): File {
        val dir = checkNotNull(context?.cacheDir)
        return File(dir, C.RENDERED_IMAGE_PATH)
    }

    private fun isAuthorizedCaller(): Boolean {
        val callingUid = Binder.getCallingUid()
        if (callingUid == Process.myUid()) return true
        val ctx = context ?: return false
        val packages = ctx.packageManager.getPackagesForUid(callingUid) ?: return false
        val isSystemUi = packages.contains(C.TARGET_SYSTEMUI_PACKAGE)
        if (!isSystemUi) return false

        val hasMediaControl =
            ctx.checkCallingPermission("android.permission.MEDIA_CONTENT_CONTROL") == PackageManager.PERMISSION_GRANTED
        val hasStatusBar =
            ctx.checkCallingPermission("android.permission.STATUS_BAR_SERVICE") == PackageManager.PERMISSION_GRANTED
        return hasMediaControl || hasStatusBar
    }

    @Suppress("DEPRECATION")
    private fun readBitmapParcelable(bundle: Bundle, key: String): Bitmap? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            bundle.getParcelable(key, Bitmap::class.java)
        } else {
            bundle.getParcelable(key)
        }
    } catch (_: Throwable) {
        null
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? =
        if (uri.lastPathSegment == C.RENDERED_IMAGE_PATH) "image/png" else null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = 0
}
