package com.aura.aod.render

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.LinkedHashMap

/**
 * Opt-in static lyric lookup using lrclib.net (same source as the React concept).
 * Fetched AT MOST once per track change and cached in memory so minute ticks make
 * zero network requests while the device is dozing.
 */
object LyricsFetcher {
    private const val MAX_CACHE_ENTRIES = 24
    private const val CONNECT_TIMEOUT_MS = 2500
    private const val READ_TIMEOUT_MS = 3000

    private val lrcLineRegex = Regex("""\[(\d{1,2}):(\d{2})(?:\.(\d{1,3}))?]""")

    private val cache = object : LinkedHashMap<String, List<LyricLine>>(MAX_CACHE_ENTRIES, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<LyricLine>>?): Boolean =
            size > MAX_CACHE_ENTRIES
    }

    fun getOrFetchSyncedLyrics(artist: String, title: String): List<LyricLine> {
        val cleanArtist = artist.trim()
        val cleanTitle = title.trim()
        if (cleanArtist.isEmpty() || cleanTitle.isEmpty() || cleanTitle == "Unknown Track") {
            return emptyList()
        }

        val cacheKey = "${cleanArtist.lowercase()}|${cleanTitle.lowercase()}"
        synchronized(cache) {
            cache[cacheKey]?.let { return it }
        }

        val fetched = fetchFromLrclib(cleanArtist, cleanTitle)
        synchronized(cache) {
            cache[cacheKey] = fetched
        }
        return fetched
    }

    private fun fetchFromLrclib(artist: String, title: String): List<LyricLine> {
        var connection: HttpURLConnection? = null
        return try {
            val encArtist = URLEncoder.encode(artist, "UTF-8")
            val encTitle = URLEncoder.encode(title, "UTF-8")
            val url = URL("https://lrclib.net/api/get?artist_name=$encArtist&track_name=$encTitle")
            connection = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("User-Agent", "AuraAOD-Android/0.1")
            }
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                return emptyList()
            }
            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)
            val synced = json.optString("syncedLyrics", "")
            if (synced.isBlank()) emptyList() else parseLrc(synced)
        } catch (_: Throwable) {
            emptyList()
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Throwable) {
            }
        }
    }

    fun parseLrc(lrc: String): List<LyricLine> {
        val result = ArrayList<LyricLine>()
        for (rawLine in lrc.lineSequence()) {
            val match = lrcLineRegex.find(rawLine) ?: continue
            val minutes = match.groupValues[1].toLongOrNull() ?: continue
            val seconds = match.groupValues[2].toLongOrNull() ?: continue
            val fracRaw = match.groupValues.getOrNull(3).orEmpty()
            val millis = when (fracRaw.length) {
                0 -> 0L
                1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                else -> fracRaw.take(3).toLongOrNull() ?: 0L
            }
            val text = rawLine.replace(lrcLineRegex, "").trim()
            if (text.isNotEmpty()) {
                result.add(LyricLine(timeMs = (minutes * 60_000L) + (seconds * 1_000L) + millis, text = text))
            }
        }
        return result.sortedBy { it.timeMs }
    }
}
