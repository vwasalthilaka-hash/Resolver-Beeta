package com.example.resolver.player

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import com.example.resolver.data.stream.StreamResolver
import com.example.resolver.network.ResolverHttp
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import okhttp3.Request

object OfflineDownloadManager {

    private lateinit var appContext: Context
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<String, Job>()

    // 0f..1f while downloading
    val progressMap = mutableStateMapOf<String, Float>()
    val statusMap = mutableStateMapOf<String, String>()
    val errorMap = mutableStateMapOf<String, String>()
    val downloadedSongs = mutableStateMapOf<String, Song>()

    private val prefs by lazy {
        appContext.getSharedPreferences("resolver_downloads_meta_v1", Context.MODE_PRIVATE)
    }

    private val downloadsDir: File by lazy {
        File(appContext.filesDir, "downloads").apply { mkdirs() }
    }

    fun init(context: Context) {
        appContext = context.applicationContext
        downloadsDir.mkdirs()
        restoreCompletedMeta()
    }

    private fun sanitizeKey(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_")

    fun localFileFor(songId: String): File? {
        if (!::appContext.isInitialized) return null
        val safe = sanitizeKey(songId)
        val candidates = listOf("m4a", "opus", "webm", "mp3", "ogg", "aac")
            .map { ext -> File(downloadsDir, "$safe.$ext") }
        return candidates.firstOrNull { it.exists() && it.length() > 10_000L }
    }

    fun isDownloaded(songId: String): Boolean = localFileFor(songId) != null

    fun listDownloadedSongs(): List<Song> =
        downloadedSongs.values.filter { isDownloaded(it.id) }

    fun enqueue(
        song: Song,
        artworkUrl: String? = song.artworkUrl,
        scope: CoroutineScope = managerScope,
    ): Job {
        val existing = activeJobs[song.id]
        if (existing?.isActive == true) return existing

        statusMap[song.id] = "queued"
        errorMap.remove(song.id)

        val job = scope.launch {
            try {
                downloadSong(song = song, artworkUrl = artworkUrl)
            } finally {
                activeJobs.remove(song.id)
            }
        }
        activeJobs[song.id] = job
        return job
    }

    private fun restoreCompletedMeta() {
        val raw = runCatching { prefs.getString("songs_list_json", "[]").orEmpty() }.getOrDefault("[]")
        val parsed = runCatching {
            val arr = json.parseToJsonElement(raw) as? JsonArray ?: return@runCatching emptyList()
            arr.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (id.isBlank()) return@mapNotNull null
                Song(
                    id = id,
                    title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    artistLine = obj["artistLine"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                    artworkUrl = obj["artworkUrl"]?.jsonPrimitive?.contentOrNull,
                )
            }
        }.getOrDefault(emptyList())

        downloadedSongs.clear()
        parsed.filter { isDownloaded(it.id) }.forEach { song ->
            downloadedSongs[song.id] = song
            statusMap[song.id] = "completed"
        }
    }

    private fun persistSongsMeta() {
        val payload = buildJsonArray {
            downloadedSongs.values.forEach { song ->
                add(
                    buildJsonObject {
                        put("id", song.id)
                        put("title", song.title)
                        put("artistLine", song.artistLine)
                        if (song.artworkUrl != null) put("artworkUrl", song.artworkUrl)
                    },
                )
            }
        }
        prefs.edit().putString("songs_list_json", json.encodeToString(payload)).apply()
    }

    suspend fun downloadSong(
        song: Song,
        artworkUrl: String? = song.artworkUrl,
    ): Result<File> = withContext(Dispatchers.IO) {
        if (!::appContext.isInitialized) {
            return@withContext Result.failure(IllegalStateException("OfflineDownloadManager not initialized"))
        }
        if (song.id.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Blank song id"))
        }

        val safe = sanitizeKey(song.id)
        progressMap[song.id] = 0.01f
        statusMap[song.id] = "downloading"
        errorMap.remove(song.id)

        try {
            val client = ResolverHttp.createClient()
            val resolver = StreamResolver(client = client, ytPackageOnly = { false })
            val resolved = resolver.resolveBlocking(song.id)

            val ext = when {
                resolved.mimeType.contains("opus", true) -> "opus"
                resolved.mimeType.contains("webm", true) -> "webm"
                resolved.mimeType.contains("mpeg", true) || resolved.mimeType.contains("mp3", true) -> "mp3"
                resolved.mimeType.contains("ogg", true) -> "ogg"
                else -> "m4a"
            }

            val finalFile = File(downloadsDir, "$safe.$ext")
            val partFile = File(downloadsDir, "$safe.$ext.part")
            if (partFile.exists()) partFile.delete()

            val reqBuilder = Request.Builder()
                .url(resolved.url)
                .header("User-Agent", StreamResolver.USER_AGENT)
            resolved.headers.forEach { (k, v) -> reqBuilder.header(k, v) }

            client.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) throw IOException("Download HTTP ${resp.code}")
                val body = resp.body ?: throw IOException("Empty download body")
                val total = body.contentLength()

                body.byteStream().use { input ->
                    FileOutputStream(partFile).use { output ->
                        val buffer = ByteArray(16 * 1024)
                        var readTotal = 0L
                        var lastFraction = 0.01f

                        while (true) {
                            val n = input.read(buffer)
                            if (n <= 0) break
                            output.write(buffer, 0, n)
                            readTotal += n

                            val frac = if (total > 0L) {
                                (readTotal.toFloat() / total.toFloat()).coerceIn(0.01f, 0.99f)
                            } else {
                                (lastFraction + 0.02f).coerceAtMost(0.95f)
                            }
                            if (frac - lastFraction >= 0.01f) {
                                lastFraction = frac
                                progressMap[song.id] = frac
                            }
                        }
                        output.flush()
                    }
                }
            }

            if (!partFile.exists() || partFile.length() < 10_000L) {
                partFile.delete()
                throw IOException("Downloaded audio too small or incomplete")
            }

            if (finalFile.exists()) finalFile.delete()
            if (!partFile.renameTo(finalFile)) {
                partFile.copyTo(finalFile, overwrite = true)
                partFile.delete()
            }

            val savedSong = song.copy(artworkUrl = artworkUrl ?: song.artworkUrl)
            downloadedSongs[song.id] = savedSong
            persistSongsMeta()
            progressMap.remove(song.id)
            statusMap[song.id] = "completed"
            Result.success(finalFile)
        } catch (t: Throwable) {
            progressMap.remove(song.id)
            statusMap[song.id] = "failed"
            errorMap[song.id] = t.message ?: t::class.simpleName.orEmpty()
            Result.failure(t)
        }
    }
}
