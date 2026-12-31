package com.example.resolver.player

import android.content.Context
import android.net.Uri
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

@Serializable
data class SeedSongPayload(
    val title: String,
    val artist: String,
    val language: String,
    val mood: String,
)

@Serializable
private data class SuggestRequestPayload(
    val seeds: List<SeedSongPayload>,
    val count: Int,
    val mode: String,
    val excludeIds: List<String>,
    val bustCache: Boolean = false,
)

@Serializable
private data class SuggestionItem(
    val query: String,
    val reason: String = "AI match",
    val moodTag: String = "vibe",
)

@Serializable
private data class SuggestResponsePayload(
    val suggestions: List<SuggestionItem> = emptyList(),
)

@Serializable
private data class StoredSongEntry(
    val id: String,
    val title: String,
    val artistLine: String,
    val artworkUrl: String? = null,
)

class AutoMixEngine(
    context: Context,
    private val httpClient: OkHttpClient,
    private val workerSuggestUrl: String = DEFAULT_WORKER_SUGGEST_URL,
    private val searchProvider: suspend (String) -> List<Song>,
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("resolver_automix_v2", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }

    private val anonInstallHash: String by lazy {
        val salt = prefs.getString("salt", null) ?: UUID.randomUUID().toString().also {
            prefs.edit().putString("salt", it).apply()
        }
        val bytes = MessageDigest.getInstance("SHA-256")
            .digest("${appContext.packageName}:$salt".toByteArray())
        bytes.joinToString("") { "%02x".format(it) }.take(16)
    }

    private val sessionSkippedIds = LinkedHashSet<String>()

    fun isSkippedInSession(songId: String): Boolean = songId in sessionSkippedIds

    fun markSkippedEarly(songId: String) {
        if (songId.isNotBlank()) sessionSkippedIds.add(songId)
    }

    fun getMixIds(key: String): List<String> {
        val raw = prefs.getString("mix_ids_$key", null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return raw.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.distinct().toList()
    }

    fun getMix(key: String): List<Song> {
        val raw = prefs.getString("mix_songs_$key", null).orEmpty()
        if (raw.isBlank()) return emptyList()
        return runCatching {
            json.decodeFromString<List<StoredSongEntry>>(raw).map {
                Song(
                    id = it.id,
                    title = it.title,
                    artistLine = it.artistLine,
                    artworkUrl = it.artworkUrl,
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveMix(key: String, songs: List<Song>) {
        val limited = songs
            .filterNot(::isMixOrCompilation)
            .distinctBy { it.id }
            .take(25)
        val ids = limited.joinToString("\n") { it.id }
        val encoded = json.encodeToString(
            limited.map { StoredSongEntry(it.id, it.title, it.artistLine, it.artworkUrl) },
        )
        prefs.edit()
            .putString("mix_ids_$key", ids)
            .putString("mix_songs_$key", encoded)
            .apply()
    }

    fun removeSongFromMix(key: String, songId: String): List<Song> {
        val updated = getMix(key).filterNot { it.id == songId }
        saveMix(key, updated)
        return updated
    }

    fun buildHistoryMix(history: List<Song>, likedIds: Set<String>): List<Song> {
        val likedFirst = history.filter { it.id in likedIds }
        val rest = history.filterNot { it.id in likedIds }
        return (likedFirst + rest)
            .filterNot { it.id in sessionSkippedIds || isMixOrCompilation(it) }
            .distinctBy { it.id }
            .take(20)
    }

    fun rankByVibe(
        seed: Song,
        candidates: List<Song>,
        excludeIds: Set<String>,
        likedIds: Set<String>,
    ): List<Song> {
        val seedIsSinhala = isSinhalaTrack(seed)
        val filtered = candidates
            .filter { s ->
                s.id.isNotBlank() &&
                    s.id != seed.id &&
                    s.id !in excludeIds &&
                    s.id !in sessionSkippedIds &&
                    !isLocalLike(s.id) &&
                    !isMixOrCompilation(s)
            }
            .distinctBy { it.id }

        val langPool = if (seedIsSinhala) {
            filtered.filter(::isSinhalaTrack).ifEmpty { filtered.filterNot(::isExplicitlyEnglishMix) }
        } else {
            filtered
        }

        val likedFirst = langPool.filter { it.id in likedIds }
        val others = langPool.filterNot { it.id in likedIds }
        return likedFirst + others
    }

    suspend fun fetchNextVibeQueue(
        seed: Song,
        excludeIds: Set<String> = emptySet(),
        limit: Int = 15,
        bustCache: Boolean = true,
    ): List<Song> = withContext(Dispatchers.IO) {
        val seedIsSinhala = isSinhalaTrack(seed)
        val seedPayload = SeedSongPayload(
            title = seed.title,
            artist = seed.artistLine.ifBlank { "Unknown" },
            language = if (seedIsSinhala) "si" else "auto",
            mood = "auto",
        )
        val blocked = (excludeIds + sessionSkippedIds + seed.id).distinct().take(40)
        val suggestions = fetchSuggestionsFromWorker(
            seeds = listOf(seedPayload),
            mode = "strict_vibe",
            excludeIds = blocked,
            bustCache = bustCache,
        )

        val collected = LinkedHashMap<String, Song>()

        for (item in suggestions) {
            val found = runCatching { searchProvider(item.query) }.getOrDefault(emptyList())
            val pool = if (seedIsSinhala) {
                found.filter(::isSinhalaTrack)
            } else {
                found
            }
            val match = pool.firstOrNull {
                it.id.isNotBlank() &&
                    it.id !in blocked &&
                    !isLocalLike(it.id) &&
                    !isMixOrCompilation(it) &&
                    !collected.containsKey(it.id)
            }
            if (match != null) collected[match.id] = match
            if (collected.size >= limit) break
        }

        if (collected.size < limit && seedIsSinhala) {
            val artistSeed = seed.artistLine.split("•", ",", "&").firstOrNull()?.trim().orEmpty()
            val fallbackQueries = listOfNotNull(
                artistSeed.takeIf { it.isNotBlank() }?.let { "$it Sinhala song" },
                "Sinhala songs audio",
            )
            for (q in fallbackQueries) {
                val found = runCatching { searchProvider(q) }.getOrDefault(emptyList())
                for (song in found) {
                    if (collected.size >= limit) break
                    if (
                        song.id.isNotBlank() &&
                        song.id !in blocked &&
                        !isLocalLike(song.id) &&
                        !isMixOrCompilation(song) &&
                        isSinhalaTrack(song)
                    ) {
                        collected.putIfAbsent(song.id, song)
                    }
                }
                if (collected.size >= limit) break
            }
        }

        collected.values.toList()
    }

    suspend fun refreshAiPlaylist(
        key: String,
        mode: String,
        history: List<Song>,
        likedIds: Set<String>,
        forceFresh: Boolean = false,
        seedBuilder: (Song) -> SeedSongPayload,
    ): List<Song> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val lastKey = "last_refresh_$key"
        val lastRefresh = prefs.getLong(lastKey, 0L)
        val existing = getMix(key).filterNot { it.id in sessionSkippedIds || isMixOrCompilation(it) }

        val seedSongs = (history.filter { it.id in likedIds } + history)
            .filterNot(::isMixOrCompilation)
            .distinctBy { it.id }
            .take(5)
        val seeds = seedSongs.map(seedBuilder)

        if (seeds.isEmpty()) return@withContext existing

        val sinhalaSeeds = seedSongs.count(::isSinhalaTrack)
        val lockSinhala = sinhalaSeeds > 0 && sinhalaSeeds * 2 >= seedSongs.size

        if (!forceFresh && existing.isNotEmpty() && now - lastRefresh < 20 * 60_000L) {
            return@withContext existing
        }

        val historyIds = history.map { it.id }.toSet()
        val excludeIds = (historyIds + sessionSkippedIds + existing.map { it.id }).distinct().take(40)
        val suggestions = fetchSuggestionsFromWorker(
            seeds = seeds,
            mode = mode,
            excludeIds = excludeIds,
            bustCache = forceFresh,
        )

        val collected = LinkedHashMap<String, Song>()
        for (item in suggestions.take(12)) {
            val found = runCatching { searchProvider(item.query) }.getOrDefault(emptyList())
            val pool = if (lockSinhala) found.filter(::isSinhalaTrack) else found
            val match = pool.firstOrNull {
                it.id.isNotBlank() &&
                    it.id !in historyIds &&
                    it.id !in sessionSkippedIds &&
                    !isLocalLike(it.id) &&
                    !isMixOrCompilation(it) &&
                    !collected.containsKey(it.id)
            }
            if (match != null) collected[match.id] = match
            if (collected.size >= 16) break
        }

        for (song in existing) {
            if (collected.size >= 20) break
            if (lockSinhala && !isSinhalaTrack(song)) continue
            if (song.id !in historyIds && song.id !in sessionSkippedIds && !isMixOrCompilation(song)) {
                collected.putIfAbsent(song.id, song)
            }
        }

        val updated = collected.values.toList()
        if (updated.isNotEmpty()) {
            saveMix(key, updated)
            prefs.edit().putLong(lastKey, now).apply()
        }
        updated.ifEmpty { existing }
    }

    private fun isSinhalaTrack(song: Song): Boolean {
        val text = "${song.title} ${song.artistLine}".lowercase()
        if (text.any { it in '\u0D80'..'\u0DFF' }) return true
        val markers = listOf(
            "sinhala", "sri lanka", "srilanka", "uvindu", "charitha", "attalage",
            "costa", "smokio", "kasun", "kalhara", "yohani", "dhyan", "mihiran",
            "ravi jay", "drill team", "hamuwela", "hitha", "adare", "mathaka",
        )
        return markers.any { it in text }
    }

    private fun isExplicitlyEnglishMix(song: Song): Boolean {
        val text = "${song.title} ${song.artistLine}".lowercase()
        return text.contains("english") || text.contains("top trending engl")
    }

    private fun isMixOrCompilation(song: Song): Boolean {
        val text = "${song.title} ${song.artistLine}".lowercase()
        val blockedPhrases = listOf(
            "playlist", "compilation", "nonstop", "non-stop", "jukebox",
            "hour mix", "1 hour", "2 hours", "3 hours", "chill & enjoy",
            "top trending", "mega mix", "best of ", "full album",
        )
        return blockedPhrases.any { it in text }
    }

    private fun isLocalLike(id: String): Boolean {
        val v = id.trim()
        return v.startsWith("content://") ||
            v.startsWith("file://") ||
            v.startsWith("/") ||
            Uri.parse(v).scheme == "file"
    }

    private fun fetchSuggestionsFromWorker(
        seeds: List<SeedSongPayload>,
        mode: String,
        excludeIds: List<String>,
        bustCache: Boolean,
    ): List<SuggestionItem> {
        if (workerSuggestUrl.isBlank()) return emptyList()
        val payload = json.encodeToString(
            SuggestRequestPayload(
                seeds = seeds,
                count = 12,
                mode = mode,
                excludeIds = excludeIds,
                bustCache = bustCache,
            ),
        )
        val request = Request.Builder()
            .url(workerSuggestUrl)
            .header("X-Resolver-Install", anonInstallHash)
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val raw = resp.body?.string().orEmpty()
                json.decodeFromString<SuggestResponsePayload>(raw).suggestions
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        const val DEFAULT_WORKER_SUGGEST_URL =
            "https://resolver-automix.vwasalthilaka.workers.dev/suggest"
        const val MIX_AI_FRESH = "ai_fresh_vibe"
        const val MIX_AI_SHIFT = "ai_mood_shift"
        const val MIX_HISTORY = "replay_history"
    }
}
