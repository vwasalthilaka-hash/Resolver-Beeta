package com.example.resolver.player

import android.content.Context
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
        val bytes = MessageDigest.getInstance("SHA-256").digest("${appContext.packageName}:$salt".toByteArray())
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
        // Song class doesn't have a kotlinx.serialization serializer in this build,
        // so we avoid crashing on decodeFromString<List<Song>>.
        return emptyList()
    }

    fun saveMix(key: String, songs: List<Song>) {
        val ids = songs.distinctBy { it.id }.take(25).joinToString("\n") { it.id }
        prefs.edit().putString("mix_ids_$key", ids).apply()
    }

    fun removeSongFromMix(key: String, songId: String): List<Song> {
        val currentIds = getMixIds(key).filterNot { it == songId }
        prefs.edit().putString("mix_ids_$key", currentIds.joinToString("\n")).apply()
        return emptyList()
    }

    fun buildHistoryMix(history: List<Song>, likedIds: Set<String>): List<Song> {
        val likedFirst = history.filter { it.id in likedIds }
        val rest = history.filterNot { it.id in likedIds }
        return (likedFirst + rest)
            .filterNot { it.id in sessionSkippedIds }
            .distinctBy { it.id }
            .take(20)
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
        val existing = getMix(key).filterNot { it.id in sessionSkippedIds }

        val seeds = (history.filter { it.id in likedIds } + history)
            .distinctBy { it.id }
            .take(5)
            .map(seedBuilder)

        if (seeds.isEmpty()) return@withContext existing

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
        for (item in suggestions.take(8)) {
            val found = runCatching { searchProvider(item.query) }.getOrDefault(emptyList())
            val match = found.firstOrNull {
                it.id.isNotBlank() &&
                    it.id !in historyIds &&
                    it.id !in sessionSkippedIds &&
                    !collected.containsKey(it.id)
            }
            if (match != null) collected[match.id] = match
            if (collected.size >= 16) break
        }

        for (song in existing) {
            if (collected.size >= 20) break
            if (song.id !in historyIds && song.id !in sessionSkippedIds) {
                collected.putIfAbsent(song.id, song)
            }
        }

        val updated = collected.values.toList()
        if (updated.isNotEmpty()) {
            saveMix(key, updated)
            prefs.edit().putLong(lastKey, now).apply()
        }
        updated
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
                count = 10,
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
