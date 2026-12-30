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
        val limited = songs.distinctBy { it.id }.take(25)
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
            .filterNot { it.id in sessionSkippedIds }
            .distinctBy { it.id }
            .take(20)
    }

    fun rankByVibe(
        seed: Song,
        candidates: List<Song>,
        excludeIds: Set<String>,
        likedIds: Set<String>,
    ): List<Song> {
        val seedTokens = extractVibeTokens(seed)
        val baseFiltered = candidates
            .filter { s ->
                s.id.isNotBlank() &&
                    s.id != seed.id &&
                    s.id !in excludeIds &&
                    s.id !in sessionSkippedIds &&
                    !isLocalLike(s.id)
            }
            .distinctBy { it.id }

        val sameLang = baseFiltered.filter { extractVibeTokens(it).lang == seedTokens.lang }
        val pool = sameLang.ifEmpty { baseFiltered }

        return pool.sortedByDescending { candidate ->
            var score = 0
            val cTokens = extractVibeTokens(candidate)
            if (cTokens.lang == seedTokens.lang) score += 20
            if (cTokens.mood == seedTokens.mood) score += 8
            if (cTokens.genre == seedTokens.genre) score += 6
            score += cTokens.keywords.intersect(seedTokens.keywords).size * 3
            if (candidate.id in likedIds) score += 2
            score
        }
    }

    private data class VibeTokens(
        val lang: String,
        val mood: String,
        val genre: String,
        val keywords: Set<String>,
    )

    private fun extractVibeTokens(song: Song): VibeTokens {
        val text = "${song.title} ${song.artistLine}".lowercase()
        val hasSinhalaScript = text.any { it in '\u0D80'..'\u0DFF' }
        val singlishMarkers = listOf(
            "hitha", "adare", "mathaka", "heena", "oya", "mage", "nathi",
            "mal", "sanda", "raya", "duk", "kavi", "pem", "oba", "mama",
            "api", "rata", "lanka", "sinhala", "noyanu", "thawama", "sulanga",
        )
        val hasSinglish = singlishMarkers.any { Regex("\\b$it\\b").containsMatchIn(text) }
        val lang = when {
            hasSinhalaScript || hasSinglish -> "si"
            text.contains("tamil") || Regex("\\b(kadhal|nee|en|penne)\\b").containsMatchIn(text) -> "ta"
            else -> "en"
        }
        val mood = when {
            listOf("sad", "heartbreak", "cry", "lonely", "duk", "noyanu", "nathi", "broken").any { it in text } -> "sad"
            listOf("romantic", "love", "adare", "premaya", "heena", "mathaka", "hitha").any { it in text } -> "romantic"
            listOf("chill", "lofi", "lo-fi", "relax", "calm", "acoustic").any { it in text } -> "chill"
            listOf("party", "dance", "funk", "phonk", "hype", "bass", "drift").any { it in text } -> "hype"
            else -> "general"
        }
        val genre = when {
            listOf("rap", "hip hop", "hip-hop", "trap", "costa", "smokio").any { it in text } -> "rap"
            listOf("pirith", "bana", "gatha", "ධර්ම", "පිරිත්").any { it in text } -> "dharma"
            listOf("funk", "phonk", "montage").any { it in text } -> "funk"
            listOf("rock", "metal").any { it in text } -> "rock"
            else -> "pop"
        }
        val keywords = text.split(Regex("[^\\p{L}\\p{N}]+"))
            .filter { it.length >= 3 }
            .toSet()
        return VibeTokens(lang, mood, genre, keywords)
    }

    private fun isLocalLike(id: String): Boolean {
        val v = id.trim()
        return v.startsWith("content://") ||
            v.startsWith("file://") ||
            v.startsWith("/") ||
            Uri.parse(v).scheme == "file"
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
        updated.ifEmpty { existing }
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
