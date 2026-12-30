package com.example.resolver.ui.player

import com.example.resolver.network.ResolverHttp
import com.example.resolver.player.Song
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request

data class LyricLine(
    val timeMs: Long,
    val text: String,
)

object LyricsRepository {

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchSyncedLyrics(song: Song): List<LyricLine> = withContext(Dispatchers.IO) {
        val cleanTitle = song.title
            .replace(Regex("\\([^)]*\\)|\\[[^]]*\\]"), " ")
            .replace(Regex("(?i)(official\\s*(video|audio|lyric(s)?)|mv|hd|4k)"), " ")
            .trim()
        val artist = song.artistLine.substringBefore("•").substringBefore("-").trim()

        val encodedTrack = URLEncoder.encode(cleanTitle.ifBlank { song.title }, "UTF-8")
        val encodedArtist = URLEncoder.encode(artist, "UTF-8")
        val url = "https://lrclib.net/api/get?track_name=$encodedTrack&artist_name=$encodedArtist"

        runCatching {
            val client = ResolverHttp.createClient()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "ResolverAudio/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val raw = resp.body?.string().orEmpty()
                val obj = json.parseToJsonElement(raw).jsonObject
                val synced = obj["syncedLyrics"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (synced.isNotBlank()) return@use parseLrc(synced)

                val plain = obj["plainLyrics"]?.jsonPrimitive?.contentOrNull.orEmpty()
                plain.lines()
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .mapIndexed { idx, line -> LyricLine(timeMs = idx * 4_000L, text = line) }
            }
        }.getOrDefault(emptyList())
    }

    private fun parseLrc(lrc: String): List<LyricLine> {
        val regex = Regex("\\[(\\d{2}):(\\d{2})(?:\\.(\\d{1,3}))?]\\s*(.*)")
        return lrc.lines()
            .mapNotNull { raw ->
                val m = regex.matchEntire(raw.trim()) ?: return@mapNotNull null
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3].padEnd(3, '0').take(3)
                val ms = fracRaw.toLongOrNull() ?: 0L
                val text = m.groupValues[4].trim()
                if (text.isEmpty()) null else LyricLine((min * 60_000L) + (sec * 1_000L) + ms, text)
            }
            .sortedBy { it.timeMs }
    }
}
