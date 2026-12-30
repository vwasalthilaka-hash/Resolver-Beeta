package com.example.resolver.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.ContentDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.FileDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.resolver.data.stream.StreamResolver
import com.example.resolver.network.ResolverHttp
import com.google.common.util.concurrent.ListenableFuture
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response

class ResolverController(
    private val context: Context,
    private val httpClient: OkHttpClient = ResolverHttp.createClient(),
    private val resolver: StreamResolver =
        StreamResolver(
            client = httpClient,
            ytPackageOnly = { false },
        ),
    private val onSearch: (suspend (String) -> List<Song>)? =
        { q -> searchYouTubeMusic(httpClient, q) },
) {

    private val queueStore = QueueStore(context)

    private val localPrefs =
        context.applicationContext.getSharedPreferences(
            "resolver_controller_data_v1",
            Context.MODE_PRIVATE,
        )

    private val autoMixEngine = AutoMixEngine(
        context = context,
        httpClient = httpClient,
        workerSuggestUrl = AutoMixEngine.DEFAULT_WORKER_SUGGEST_URL,
        searchProvider = onSearch ?: { q -> searchYouTubeMusic(httpClient, q) },
    )

    val personalSeed: Long
        get() = queueStore.personalSeed

    val playbackHistory = mutableStateListOf<Song>().apply {
        addAll(queueStore.getHistory().filterNot { isLocalUri(it.id) })
    }

    val userPlaylists = mutableStateListOf<ResolverPlaylist>().apply {
        addAll(queueStore.getPlaylists())
    }

    val madeForYouFresh = mutableStateListOf<Song>()
    val madeForYouShift = mutableStateListOf<Song>()
    val replayHistoryMix = mutableStateListOf<Song>()

    private val manualNextQueue = ArrayDeque<Song>()

    private var pendingHistoryRecord = false
    private var autoNextJob: Job? = null
    private var mixRefreshJob: Job? = null
    private var vibePrefetchJob: Job? = null

    var autoNextEnabled by mutableStateOf(true)
        private set

    var isFindingNextSong by mutableStateOf(false)
        private set

    var isRefreshingMixes by mutableStateOf(false)
        private set

    private var lastAutoNextSongId: String? = null
    private var currentPlaybackIsOffline by mutableStateOf(false)

    var playbackToken by mutableLongStateOf(0L)
        private set

    @Volatile
    private var lastPlaybackFailedSongId: String? = null

    @Volatile
    private var consecutiveResolveFailures = 0

    @Volatile
    private var isLoadingStream = false

    private val exceptionHandler = CoroutineExceptionHandler { _, throwable ->
        if (throwable is CancellationException) return@CoroutineExceptionHandler
        isLoading = false
        isLoadingStream = false
        isPlaying = false
        isFindingNextSong = false
        isRefreshingMixes = false
        statusText = "Error: ${throwable.message ?: throwable::class.simpleName}"
        runCatching {
            android.util.Log.e("resolver_player", "Unhandled coroutine error", throwable)
        }
    }

    private val scope = CoroutineScope(
        SupervisorJob() + Dispatchers.Main.immediate + exceptionHandler,
    )

    private var actionJob: Job? = null
    private var progressJob: Job? = null

    @Volatile
    var isReleased = false
        private set

    private data class StreamMeta(
        val via: String,
        val headers: Map<String, String>,
    )

    private data class MusicVibe(
        val language: String,
        val mood: String,
        val genre: String,
    ) {
        fun searchQuery(): String =
            listOf(language, mood, genre, "songs")
                .filter { it.isNotBlank() }
                .joinToString(" ")
    }

    private val streamMetaByHost = ConcurrentHashMap<String, StreamMeta>()
    private val lastResolvedUrlById = ConcurrentHashMap<String, String>()

    @Volatile
    private var lastVia: String = "unknown"

    @Volatile
    private var defaultHeaders = emptyMap<String, String>()

    @Volatile
    private var streamRetryCount = 0

    private val httpDataSourceFactory = DataSource.Factory {
        OkHttpStreamDataSource(httpClient) { uri ->
            val host = uri.host.orEmpty()
            streamMetaByHost[host]?.headers ?: defaultHeaders
        }
    }

    private val dataSourceFactory = DataSource.Factory {
        val httpDs = httpDataSourceFactory.createDataSource()
        object : BaseDataSource(true) {
            private var active: DataSource? = null
            private var currentUri: Uri? = null

            override fun open(dataSpec: DataSpec): Long {
                currentUri = dataSpec.uri
                val scheme = dataSpec.uri.scheme?.lowercase()
                val ds: DataSource = when (scheme) {
                    "content" -> ContentDataSource(context.applicationContext)
                    "file", null -> FileDataSource()
                    else -> httpDs
                }
                active = ds
                return ds.open(dataSpec)
            }

            override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

            override fun getUri(): Uri? = currentUri

            override fun close() {
                runCatching { active?.close() }
                active = null
            }
        }
    }

    private val fallbackPlayer: ExoPlayer =
        ExoPlayer.Builder(context.applicationContext)
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true,
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null

    private val activePlayer: Player
        get() = mediaController ?: fallbackPlayer

    val sessionPlayer: Player
        get() = activePlayer

    var isLoading by mutableStateOf(false)
        private set

    var statusText by mutableStateOf("Ready")
        private set

    var codecLabel by mutableStateOf("OPUS • 48 kHz")
        private set

    var isPlaying by mutableStateOf(false)
        private set

    var currentSong by mutableStateOf<Song?>(null)
        private set

    var positionMs by mutableStateOf(0L)
        private set

    var durationMs by mutableStateOf(0L)
        private set

    var shuffleEnabled by mutableStateOf(false)
        private set

    var repeatMode by mutableStateOf(Player.REPEAT_MODE_OFF)
        private set

    val queue = mutableStateListOf<Song>()
    val likedIds = mutableStateListOf<String>()
    val recentQueries = mutableStateListOf<String>()
    val searchResults = mutableStateListOf<Song>()
    val shelves = mutableStateListOf<Shelf>()

    private var attachedPlayer: Player? = null

    init {
        likedIds.addAll(
            localPrefs.getStringSet("liked_song_ids", emptySet())?.toList().orEmpty(),
        )
        recentQueries.addAll(
            localPrefs.getString("recent_queries", "").orEmpty()
                .split("\n")
                .filter { it.isNotBlank() }
                .take(20),
        )
        autoNextEnabled = localPrefs.getBoolean("auto_next_enabled", true)

        syncInstantHomeMixes()

        PlaybackService.onLikeToggled = { likedNow ->
            val songId = currentSong?.id
            if (!songId.isNullOrBlank()) {
                val alreadyLiked = likedIds.contains(songId)
                if (likedNow && !alreadyLiked) likedIds.add(songId)
                else if (!likedNow && alreadyLiked) likedIds.remove(songId)
                localPrefs.edit().putStringSet("liked_song_ids", likedIds.toSet()).apply()
            }
        }
        PlaybackService.onNextRequested = { playNext() }
        PlaybackService.onPreviousRequested = { playPrevious() }
    }

    private fun syncInstantHomeMixes() {
        val freshCached = autoMixEngine.getMix(AutoMixEngine.MIX_AI_FRESH)
        val shiftCached = autoMixEngine.getMix(AutoMixEngine.MIX_AI_SHIFT)
        val historyList = autoMixEngine.buildHistoryMix(playbackHistory.toList(), likedIds.toSet())

        madeForYouFresh.clear()
        madeForYouFresh.addAll(freshCached)

        madeForYouShift.clear()
        madeForYouShift.addAll(shiftCached)

        replayHistoryMix.clear()
        replayHistoryMix.addAll(historyList)
    }

    fun refreshHomeMixes(forceFresh: Boolean = false) {
        if (isReleased || isRefreshingMixes) return
        mixRefreshJob?.cancel()
        mixRefreshJob = scope.launch {
            isRefreshingMixes = true
            try {
                val historySnapshot = playbackHistory.toList()
                val likedSnapshot = likedIds.toSet()

                replayHistoryMix.clear()
                replayHistoryMix.addAll(autoMixEngine.buildHistoryMix(historySnapshot, likedSnapshot))

                val fresh = autoMixEngine.refreshAiPlaylist(
                    key = AutoMixEngine.MIX_AI_FRESH,
                    mode = "fresh_vibe",
                    history = historySnapshot,
                    likedIds = likedSnapshot,
                    forceFresh = forceFresh,
                ) { song ->
                    val vibe = detectVibe(song)
                    SeedSongPayload(song.title, song.artistLine, vibe.language, vibe.mood)
                }
                if (fresh.isNotEmpty()) {
                    madeForYouFresh.clear()
                    madeForYouFresh.addAll(fresh)
                }

                val shift = autoMixEngine.refreshAiPlaylist(
                    key = AutoMixEngine.MIX_AI_SHIFT,
                    mode = "mood_shift",
                    history = historySnapshot,
                    likedIds = likedSnapshot,
                    forceFresh = forceFresh,
                ) { song ->
                    val vibe = detectVibe(song)
                    SeedSongPayload(song.title, song.artistLine, vibe.language, vibe.mood)
                }
                if (shift.isNotEmpty()) {
                    madeForYouShift.clear()
                    madeForYouShift.addAll(shift)
                }
            } finally {
                isRefreshingMixes = false
            }
        }
    }

    fun playPlaylistAll(songs: List<Song>, shuffle: Boolean = false) {
        if (songs.isEmpty()) return
        val ordered = if (shuffle) songs.shuffled() else songs
        shuffleEnabled = shuffle
        runCatching { activePlayer.shuffleModeEnabled = shuffleEnabled }
        playSong(song = ordered.first(), playlist = ordered)
    }

    fun deleteSongFromMix(mixKey: String, songId: String) {
        if (songId.isBlank()) return
        when (mixKey) {
            AutoMixEngine.MIX_AI_FRESH -> {
                val updated = autoMixEngine.removeSongFromMix(mixKey, songId)
                madeForYouFresh.clear()
                madeForYouFresh.addAll(updated)
            }
            AutoMixEngine.MIX_AI_SHIFT -> {
                val updated = autoMixEngine.removeSongFromMix(mixKey, songId)
                madeForYouShift.clear()
                madeForYouShift.addAll(updated)
            }
            AutoMixEngine.MIX_HISTORY -> {
                replayHistoryMix.removeAll { it.id == songId }
            }
        }
    }

    private fun isImageFileName(name: String): Boolean {
        val lower = name.lowercase()
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp")
    }

    private fun isValidAudioFile(file: File): Boolean =
        file.exists() && file.isFile && file.length() > 10_000L &&
            !isImageFileName(file.name) && !file.name.endsWith(".tmp", true) && !file.name.endsWith(".part", true)

    private fun sanitizeFileKey(raw: String): String = raw.replace(Regex("[^A-Za-z0-9._-]"), "_")

    private fun findDownloadedAudioFile(songId: String): File? {
        val safe = sanitizeFileKey(songId)
        val dirs = listOfNotNull(
            File(context.filesDir, "downloads"),
            File(context.cacheDir, "downloads"),
            context.getExternalFilesDir(null)?.let { File(it, "downloads") },
        )
        val exts = listOf("m4a", "mp3", "opus", "ogg", "webm", "aac", "wav", "bin")
        val candidates = buildList {
            runCatching { OfflineDownloadManager.localFileFor(songId) }.getOrNull()?.let(::add)
            for (dir in dirs) {
                if (!dir.exists()) continue
                add(File(dir, songId))
                add(File(dir, safe))
                for (ext in exts) {
                    add(File(dir, "$songId.$ext"))
                    add(File(dir, "$safe.$ext"))
                }
            }
        }
        candidates.firstOrNull(::isValidAudioFile)?.let { return it }
        if (songId.isNotBlank()) {
            for (dir in dirs) {
                if (!dir.exists()) continue
                val match = dir.listFiles()?.firstOrNull { file ->
                    isValidAudioFile(file) &&
                        (file.name.startsWith(safe, ignoreCase = true) || file.name.contains(safe, ignoreCase = true))
                }
                if (match != null) return match
            }
        }
        return null
    }

    private fun isLocalUri(idOrUri: String): Boolean {
        val v = idOrUri.trim()
        return v.startsWith("content://") || v.startsWith("file://") || v.startsWith("/")
    }

    private fun resolveOfflineUri(song: Song): Uri? {
        val id = song.id.trim()
        if (id.startsWith("content://")) return Uri.parse(id)
        if (id.startsWith("file://")) {
            val file = File(Uri.parse(id).path.orEmpty())
            if (file.exists() && file.length() > 1024L && !isImageFileName(file.name)) return Uri.parse(id)
        }
        if (id.startsWith("/")) {
            val file = File(id)
            if (file.exists() && file.length() > 1024L && !isImageFileName(file.name)) return Uri.fromFile(file)
        }
        return findDownloadedAudioFile(id)?.let(Uri::fromFile)
    }

    private fun isOfflineSong(song: Song): Boolean = isLocalUri(song.id) || resolveOfflineUri(song) != null

    private fun recordHistoryIfOnline(song: Song) {
        if (isLocalUri(song.id) || isOfflineSong(song)) return
        queueStore.recordPlayed(song)
        playbackHistory.clear()
        playbackHistory.addAll(queueStore.getHistory().filterNot { isLocalUri(it.id) })
        replayHistoryMix.clear()
        replayHistoryMix.addAll(autoMixEngine.buildHistoryMix(playbackHistory.toList(), likedIds.toSet()))
        refreshHomeMixes(forceFresh = false)
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
            if (isReleased) return
            isPlaying = playing
            currentSong?.let { song ->
                if (playing) {
                    lastPlaybackFailedSongId = null
                    consecutiveResolveFailures = 0
                    if (!currentPlaybackIsOffline && !isLocalUri(song.id)) {
                        runCatching { resolver.playing(song.id) }
                        if (pendingHistoryRecord) {
                            recordHistoryIfOnline(song)
                            pendingHistoryRecord = false
                        }
                    } else {
                        pendingHistoryRecord = false
                    }
                }
            }
            if (playing) startProgressLoop() else stopProgressLoop()
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (isReleased) return
            when (playbackState) {
                Player.STATE_BUFFERING -> isLoading = true
                Player.STATE_READY -> {
                    isLoading = false
                    isLoadingStream = false
                    streamRetryCount = 0
                    durationMs = runCatching { activePlayer.duration.coerceAtLeast(0L) }.getOrDefault(0L)
                }
                Player.STATE_ENDED -> {
                    isLoading = false
                    isPlaying = false
                    if (isLoadingStream) return
                    if (currentSong?.id == lastPlaybackFailedSongId || consecutiveResolveFailures >= 2) {
                        statusText = "Stream failed — auto-skip paused"
                        return
                    }
                    playNext()
                }
                Player.STATE_IDLE -> isLoading = false
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (isReleased) return
            isLoading = false
            isLoadingStream = false
            isPlaying = false
            val song = currentSong
            if (currentPlaybackIsOffline) {
                statusText = "Offline playback error: ${error.message ?: error.errorCodeName}"
                return
            }
            val chain = generateSequence(error as Throwable?) { it.cause }.toList()
            val isDns = chain.any { it is UnknownHostException }
            val causeMsg = chain.lastOrNull()?.message ?: error.message.orEmpty()
            val isBot = causeMsg.contains("not a bot", ignoreCase = true) || error.errorCodeName.contains("BOT", ignoreCase = true)
            val isTransientCdn = !isBot && (
                causeMsg.contains("403", ignoreCase = true) ||
                    isDns ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED
                )
            if (song != null) {
                val resumePosition = runCatching { activePlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                runCatching { resolver.forget(song.id); resolver.invalidateWinner() }
                if (isTransientCdn && streamRetryCount < 1) {
                    streamRetryCount += 1
                    statusText = "Stream drop ($lastVia) — retry $streamRetryCount/1..."
                    scope.launch { playSongInternal(song = song, startPositionMs = resumePosition, forceFresh = true) }
                    return
                }
                lastPlaybackFailedSongId = song.id
                consecutiveResolveFailures += 1
            }
            statusText = if (isDns) "DNS/Network failed (www.youtube.com)" else "Player ${error.errorCodeName} [$lastVia]: $causeMsg"
        }
    }

    private fun attachListenerTo(target: Player) {
        if (attachedPlayer === target) return
        attachedPlayer?.let { prev -> runCatching { prev.removeListener(playerListener) } }
        runCatching { target.addListener(playerListener) }
        attachedPlayer = target
    }

    private fun bindPlaybackService() {
        if (isReleased || controllerFuture != null) return
        val appContext = context.applicationContext
        val component = ComponentName(appContext, PlaybackService::class.java)
        val token = runCatching { SessionToken(appContext, component) }.getOrElse { err ->
            android.util.Log.e("resolver_player", "SessionToken failed", err)
            statusText = "MediaSession unavailable; using local player"
            return
        }
        val future = MediaController.Builder(appContext, token).buildAsync()
        controllerFuture = future
        future.addListener(
            {
                if (isReleased) return@addListener
                val controller = runCatching { future.get() }.getOrNull() ?: return@addListener
                mediaController = controller
                attachListenerTo(controller)
                controller.shuffleModeEnabled = shuffleEnabled
                controller.repeatMode = repeatMode
                isPlaying = controller.isPlaying
                statusText = "Connected to PlaybackService"
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    fun connect() {
        if (isReleased) return
        attachListenerTo(activePlayer)
        bindPlaybackService()
        refreshHomeMixes(forceFresh = false)
        statusText = "Connected"
    }

    fun toggleLike(songId: String) {
        if (songId.isBlank()) return
        if (likedIds.contains(songId)) likedIds.remove(songId) else likedIds.add(songId)
        val snapshot = likedIds.toSet()
        scope.launch(Dispatchers.IO) {
            localPrefs.edit().putStringSet("liked_song_ids", snapshot).apply()
        }
    }

    fun toggleShuffle() {
        shuffleEnabled = !shuffleEnabled
        runCatching { activePlayer.shuffleModeEnabled = shuffleEnabled }
    }

    fun cycleRepeatMode() {
        repeatMode = when (repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        runCatching { activePlayer.repeatMode = repeatMode }
    }

    fun updateAutoNextEnabled(enabled: Boolean) {
        autoNextEnabled = enabled
        scope.launch(Dispatchers.IO) {
            localPrefs.edit().putBoolean("auto_next_enabled", enabled).apply()
        }
        if (!enabled) {
            autoNextJob?.cancel()
            vibePrefetchJob?.cancel()
            isFindingNextSong = false
        }
    }

    fun seekTo(ms: Long) {
        runCatching {
            val safePosition = ms.coerceAtLeast(0L)
            activePlayer.seekTo(safePosition)
            positionMs = safePosition
        }
    }

    fun enqueueNext(song: Song) {
        if (song.id.isBlank() || isOfflineSong(song)) return
        manualNextQueue.removeAll { it.id == song.id }
        manualNextQueue.addFirst(song)
        val currentIdx = currentSong?.let { c -> queue.indexOfFirst { it.id == c.id } } ?: -1
        queue.removeAll { it.id == song.id }
        queue.add((currentIdx + 1).coerceIn(0, queue.size), song)
    }

    fun enqueueEnd(song: Song) {
        if (song.id.isBlank() || isOfflineSong(song)) return
        if (queue.none { it.id == song.id }) queue.add(song)
    }

    fun clearQueue() {
        val current = currentSong
        manualNextQueue.clear()
        queue.clear()
        if (current != null && !isOfflineSong(current)) queue.add(current)
    }

    fun playNext() {
        if (isReleased) return
        if (consecutiveResolveFailures >= 2) {
            statusText = "Auto-skip stopped (stream resolver failed)"
            return
        }
        val current = currentSong
        if (current != null && positionMs < 15_000L && !currentPlaybackIsOffline) {
            autoMixEngine.markSkippedEarly(current.id)
        }
        val currentId = current?.id

        if (repeatMode == Player.REPEAT_MODE_ONE && current != null) {
            requestPlayback(current)
            return
        }

        val manualNext = manualNextQueue.firstOrNull { it.id != currentId && !autoMixEngine.isSkippedInSession(it.id) }
        if (manualNext != null) {
            manualNextQueue.remove(manualNext)
            requestPlayback(manualNext)
            return
        }

        if (current != null && !currentPlaybackIsOffline) {
            val pool = queue.filterNot { it.id == currentId }
            val rankedNext = autoMixEngine.rankByVibe(
                seed = current,
                candidates = pool,
                excludeIds = playbackHistory.take(8).map { it.id }.toSet(),
                likedIds = likedIds.toSet(),
            )
            val candidate = if (shuffleEnabled) rankedNext.take(6).randomOrNull() else rankedNext.firstOrNull()
            if (candidate != null) {
                requestPlayback(candidate)
                return
            }
            if (autoNextEnabled) {
                findAndPlayNextByVibe(current)
                return
            }
        }

        val fallback = queue.firstOrNull { it.id != currentId }
        if (fallback != null) {
            requestPlayback(fallback)
        }
    }

    fun playPrevious() {
        if (positionMs > 4_000L) {
            seekTo(0L)
            return
        }
        if (queue.isEmpty()) return
        val index = queue.indexOfFirst { it.id == currentSong?.id }
        val previousSong = if (index > 0) queue[index - 1] else queue.last()
        requestPlayback(previousSong)
    }

    private fun requestPlayback(song: Song) {
        if (isReleased || song.id.isBlank()) return
        bindPlaybackService()
        currentSong = song
        playbackToken += 1L
        positionMs = 0L
        durationMs = 0L
        isLoading = true
        isLoadingStream = true
        streamRetryCount = 0
        pendingHistoryRecord = !isOfflineSong(song)

        val previousJob = actionJob
        actionJob = scope.launch {
            previousJob?.cancel()
            playSongInternal(song = song, startPositionMs = 0L, forceFresh = false)
        }
    }

    private fun prefetchVibeRadio(seed: Song) {
        if (isReleased || isOfflineSong(seed) || !autoNextEnabled) return
        vibePrefetchJob?.cancel()
        vibePrefetchJob = scope.launch(Dispatchers.IO) {
            val seedId = seed.id
            val vibe = detectVibe(seed)
            val artistSeed = seed.artistLine
                .split("•")
                .firstOrNull()
                ?.replace("Song", "", ignoreCase = true)
                ?.replace(Regex("\\b\\d+(\\.\\d+)?[MK]?\\s*plays?\\b", RegexOption.IGNORE_CASE), "")
                ?.trim()
                .orEmpty()

            val queries = listOf(
                if (artistSeed.isNotBlank()) "$artistSeed ${vibe.language} song" else "",
                "${vibe.language} ${vibe.mood} ${vibe.genre} songs",
            ).filter { it.isNotBlank() }

            val provider = onSearch ?: { q: String -> searchYouTubeMusic(httpClient, q) }
            val fetched = queries.flatMap { q -> runCatching { provider(q) }.getOrDefault(emptyList()) }
                .filterNot { isLocalUri(it.id) || it.id == seedId || autoMixEngine.isSkippedInSession(it.id) }

            val ranked = autoMixEngine.rankByVibe(
                seed = seed,
                candidates = fetched,
                excludeIds = playbackHistory.take(12).map { it.id }.toSet(),
                likedIds = likedIds.toSet(),
            )

            withContext(Dispatchers.Main.immediate) {
                if (currentSong?.id != seedId) return@withContext
                val currentIdx = queue.indexOfFirst { it.id == seedId }.coerceAtLeast(0)
                val keptBefore = queue.take(currentIdx + 1)
                val keptManual = manualNextQueue.filter { m ->
                    autoMixEngine.rankByVibe(seed, listOf(m), emptySet(), likedIds.toSet()).isNotEmpty()
                }
                val nextTracks = (keptManual + ranked)
                    .distinctBy { it.id }
                    .filterNot { it.id == seedId }
                    .take(12)

                queue.clear()
                queue.addAll(keptBefore)
                queue.addAll(nextTracks)
            }
        }
    }

    private fun findAndPlayNextByVibe(current: Song) {
        if (isReleased || isFindingNextSong || isOfflineSong(current) || consecutiveResolveFailures >= 2) return
        autoNextJob?.cancel()
        autoNextJob = scope.launch {
            isFindingNextSong = true
            try {
                val vibe = detectVibe(current)
                statusText = "Finding your next ${vibe.mood} song..."
                val provider = onSearch ?: { q: String -> searchYouTubeMusic(httpClient, q) }
                val results = withContext(Dispatchers.IO) { provider(vibe.searchQuery()) }
                if (isReleased || consecutiveResolveFailures >= 2) return@launch

                val recentIds = playbackHistory.take(12).map { it.id }.toSet()
                val selected = autoMixEngine.rankByVibe(
                    seed = current,
                    candidates = results,
                    excludeIds = recentIds,
                    likedIds = likedIds.toSet(),
                ).firstOrNull()

                if (selected != null) {
                    lastAutoNextSongId = selected.id
                    if (queue.none { it.id == selected.id }) queue.add(selected)
                    statusText = "Your next ${vibe.language} ${vibe.mood} song"
                    pendingHistoryRecord = true
                    streamRetryCount = 0
                    isLoadingStream = true
                    playSongInternal(song = selected, startPositionMs = 0L, forceFresh = false)
                } else {
                    statusText = "Couldn't find a matching next song"
                }
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                consecutiveResolveFailures += 1
                statusText = "Smart next failed: ${t.message ?: t::class.simpleName}"
            } finally {
                isFindingNextSong = false
            }
        }
    }

    private fun detectVibe(song: Song): MusicVibe {
        val text = "${song.title} ${song.artistLine}".lowercase()
        val hasSinhalaScript = text.any { it in '\u0D80'..'\u0DFF' }
        val singlishMarkers = listOf(
            "hitha", "adare", "mathaka", "heena", "oya", "mage", "nathi",
            "mal", "sanda", "raya", "duk", "kavi", "pem", "oba", "mama",
            "noyanu", "thawama", "sulanga",
        )
        val hasSinglish = singlishMarkers.any { Regex("\\b$it\\b").containsMatchIn(text) }
        val language = when {
            hasSinhalaScript || hasSinglish -> "Sinhala"
            text.contains("tamil") -> "Tamil"
            else -> "English"
        }
        val mood = when {
            containsAny(text, "sad", "sorrow", "heartbreak", "broken", "cry", "lonely", "pain", "tears", "emotional", "duk", "adare nathi", "noyanu") -> "Sad"
            containsAny(text, "aggressive", "hardcore", "rage", "angry", "heavy", "intense", "beast mode") -> "Aggressive"
            containsAny(text, "romantic", "love", "lover", "wedding", "sweetheart", "adare", "premaya", "hitha", "heena", "mathaka") -> "Romantic"
            containsAny(text, "chill", "relax", "calm", "lofi", "lo-fi", "peaceful", "slow") -> "Chill"
            containsAny(text, "party", "dance", "energetic", "energy", "hype", "workout", "power") -> "Energetic"
            else -> "Similar vibe"
        }
        val genre = when {
            containsAny(text, "rap", "rapper", "hip hop", "hip-hop", "trap", "drill") -> "Rap"
            containsAny(text, "rock", "metal", "punk", "grunge") -> "Rock"
            containsAny(text, "acoustic", "unplugged", "guitar") -> "Acoustic"
            containsAny(text, "electronic", "edm", "techno", "house", "synthwave") -> "Electronic"
            containsAny(text, "classical", "orchestra", "piano") -> "Classical"
            containsAny(text, "pop", "singer", "official audio") -> "Pop"
            else -> "Music"
        }
        return MusicVibe(language, mood, genre)
    }

    private fun containsAny(text: String, vararg words: String): Boolean = words.any { text.contains(it, ignoreCase = true) }

    fun search(query: String) {
        if (isReleased) return
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return
        recentQueries.remove(trimmed)
        recentQueries.add(0, trimmed)
        while (recentQueries.size > 20) recentQueries.removeAt(recentQueries.lastIndex)
        val queriesJoined = recentQueries.joinToString("\n")
        scope.launch(Dispatchers.IO) {
            localPrefs.edit().putString("recent_queries", queriesJoined).apply()
        }
        val previousJob = actionJob
        actionJob = scope.launch {
            previousJob?.cancel()
            isLoading = true
            statusText = "Searching \"$trimmed\"..."
            try {
                val provider = onSearch ?: { q: String -> searchYouTubeMusic(httpClient, q) }
                val results = withContext(Dispatchers.IO) { provider(trimmed) }
                searchResults.clear()
                searchResults.addAll(results.distinctBy { it.id })
                statusText = if (results.isEmpty()) "No results for \"$trimmed\"" else "Results for \"$trimmed\" (${results.size})"
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                statusText = "Search failed: ${t.message ?: t::class.simpleName}"
            } finally {
                isLoading = false
            }
        }
    }

    fun playSong(song: Song, playlist: List<Song>? = null) {
        if (isReleased || song.id.isBlank()) return
        bindPlaybackService()
        if (currentSong?.id == song.id) {
            consecutiveResolveFailures = 0
            lastPlaybackFailedSongId = null
        }
        runCatching { resolver.forget(song.id) }
        currentSong = song
        playbackToken += 1L
        positionMs = 0L
        durationMs = 0L
        isLoading = true
        isLoadingStream = true
        val offline = isOfflineSong(song)
        currentPlaybackIsOffline = offline
        if (offline) {
            autoNextJob?.cancel()
            vibePrefetchJob?.cancel()
            isFindingNextSong = false
            val offlineList = playlist?.filter { isOfflineSong(it) }?.distinctBy { it.id }?.ifEmpty { listOf(song) } ?: listOf(song)
            queue.clear()
            queue.addAll(offlineList)
            requestPlayback(song)
            return
        }

        val candidatePool = buildList {
            addAll(playlist.orEmpty())
            addAll(searchResults)
            addAll(playbackHistory)
        }.filterNot { isOfflineSong(it) }

        val recentIds = playbackHistory.take(8).map { it.id }.toSet()
        val vibeRanked = autoMixEngine.rankByVibe(
            seed = song,
            candidates = candidatePool,
            excludeIds = recentIds,
            likedIds = likedIds.toSet(),
        )

        queue.clear()
        queue.add(song)
        queue.addAll(manualNextQueue.filterNot { it.id == song.id })
        queue.addAll(vibeRanked.filterNot { r -> queue.any { q -> q.id == r.id } }.take(18))

        prefetchVibeRadio(song)
        requestPlayback(song)
    }

    private fun artworkForSong(song: Song): String =
        song.artworkUrl?.takeIf { it.isNotBlank() } ?: "https://i.ytimg.com/vi/${song.id}/maxresdefault.jpg"

    private fun startMediaOnPlayer(
        song: Song,
        mediaItem: MediaItem,
        startPositionMs: Long,
        streamUrl: String? = null,
        headers: Map<String, String> = emptyMap(),
    ) {
        val svcStarted = if (streamUrl != null) {
            lastResolvedUrlById[song.id] = streamUrl
            runCatching {
                PlaybackService.playWithHeaders(
                    mediaId = mediaItem.mediaId,
                    streamUrl = streamUrl,
                    headers = headers,
                    title = song.title,
                    artist = song.artistLine,
                    artworkUrl = artworkForSong(song),
                    liked = likedIds.contains(song.id),
                )
                true
            }.getOrDefault(false)
        } else false

        if (svcStarted) return

        val target = activePlayer
        target.stop()
        target.clearMediaItems()
        target.setMediaItem(mediaItem, startPositionMs)
        target.prepare()
        target.playWhenReady = true
    }

    private suspend fun playSongInternal(song: Song, startPositionMs: Long, forceFresh: Boolean) {
        if (isReleased) return
        currentSong = song
        isLoading = true
        isLoadingStream = true

        val localUri = resolveOfflineUri(song)
        if (localUri != null) {
            currentPlaybackIsOffline = true
            lastVia = "offline-storage"
            codecLabel = "LOCAL • OFFLINE"
            statusText = "Playing offline: ${song.title}"
            val artUri = song.artworkUrl?.takeIf { it.isNotBlank() }?.let(Uri::parse)
            val metadata = MediaMetadata.Builder()
                .setTitle(song.title)
                .setArtist(song.artistLine.ifBlank { "Offline Storage" })
                .apply { if (artUri != null) setArtworkUri(artUri) }
                .build()
            val mediaItem = MediaItem.Builder().setUri(localUri).setMediaId(song.id).setMediaMetadata(metadata).build()
            runCatching { startMediaOnPlayer(song = song, mediaItem = mediaItem, startPositionMs = startPositionMs) }
                .onFailure { error ->
                    isLoading = false; isLoadingStream = false; isPlaying = false
                    statusText = "Offline init error: ${error.message ?: error::class.simpleName}"
                }
            return
        }

        currentPlaybackIsOffline = false
        statusText = if (forceFresh) "Re-resolving ${song.title}..." else "Resolving ${song.title}..."
        try {
            if (forceFresh) runCatching { resolver.forget(song.id); resolver.invalidateWinner() }
            val stream = withContext(Dispatchers.IO) { resolver.resolveBlocking(song.id) }
            if (isReleased) return
            if (stream.url.isBlank() || (!stream.url.startsWith("http://") && !stream.url.startsWith("https://"))) {
                throw IOException("Invalid stream URL returned by resolver")
            }
            val parsedUri = Uri.parse(stream.url)
            lastVia = stream.via
            defaultHeaders = stream.headers
            parsedUri.host?.let { host -> streamMetaByHost[host] = StreamMeta(via = stream.via, headers = stream.headers) }
            val codecName = when {
                stream.mimeType.contains("opus", ignoreCase = true) -> "OPUS"
                stream.mimeType.contains("mp4", ignoreCase = true) -> "AAC"
                else -> stream.mimeType.substringAfter('/').uppercase().ifBlank { "AUDIO" }
            }
            codecLabel = "$codecName • ${stream.bitrate.coerceAtLeast(48)} kbps • 48 kHz"
            val metadata = MediaMetadata.Builder()
                .setTitle(song.title)
                .setArtist(song.artistLine.ifBlank { "YouTube Music" })
                .setArtworkUri(Uri.parse(artworkForSong(song)))
                .build()
            val mediaItem = MediaItem.Builder().setUri(parsedUri).setMediaId(song.id).setMediaMetadata(metadata).build()
            runCatching {
                startMediaOnPlayer(song = song, mediaItem = mediaItem, startPositionMs = startPositionMs, streamUrl = stream.url, headers = stream.headers)
            }.onFailure { error ->
                isLoading = false; isLoadingStream = false; isPlaying = false
                statusText = "Player init error: ${error.message ?: error::class.simpleName}"
            }
            statusText = "Playing via ${stream.via} (${stream.bitrate} kbps)"
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            isLoading = false; isLoadingStream = false; isPlaying = false
            lastPlaybackFailedSongId = song.id
            consecutiveResolveFailures += 1
            if (consecutiveResolveFailures >= 2) { autoNextJob?.cancel(); isFindingNextSong = false }
            statusText = "Stream error: ${t.message ?: t::class.simpleName}"
        }
    }

    fun createUserPlaylist(name: String) { queueStore.createPlaylist(name)?.let { refreshUserPlaylists() } }
    fun addToUserPlaylist(playlistId: String, song: Song) { if (queueStore.addSongToPlaylist(playlistId, song)) refreshUserPlaylists() }
    fun removeFromUserPlaylist(playlistId: String, songId: String) { if (queueStore.removeSongFromPlaylist(playlistId, songId)) refreshUserPlaylists() }
    fun renameUserPlaylist(playlistId: String, newName: String) { if (queueStore.renamePlaylist(playlistId, newName)) refreshUserPlaylists() }
    fun deleteUserPlaylist(playlistId: String) { if (queueStore.deletePlaylist(playlistId)) refreshUserPlaylists() }
    private fun refreshUserPlaylists() { userPlaylists.clear(); userPlaylists.addAll(queueStore.getPlaylists()) }
    fun playUserPlaylist(playlistId: String) {
        val playlist = userPlaylists.firstOrNull { it.id == playlistId } ?: return
        val firstSong = playlist.songs.firstOrNull() ?: return
        playSong(song = firstSong, playlist = playlist.songs)
    }
    fun playItem(item: MusicItem, shelfItems: List<MusicItem>? = null) {
        val song = Song(item.id, item.title, item.subtitle, item.artworkUrl)
        val list = shelfItems?.map { Song(it.id, it.title, it.subtitle, it.artworkUrl) }
        playSong(song, playlist = list)
    }

    fun togglePlayPause() {
        if (isReleased) return
        val target = activePlayer
        val state = runCatching { target.playbackState }.getOrDefault(Player.STATE_IDLE)
        if (state == Player.STATE_IDLE && currentSong != null) {
            consecutiveResolveFailures = 0; lastPlaybackFailedSongId = null; playSong(currentSong!!); return
        }
        runCatching {
            if (target.isPlaying) target.pause() else { target.playWhenReady = true; target.play() }
        }
    }

    private fun startProgressLoop() {
        progressJob?.cancel()
        progressJob = scope.launch {
            while (!isReleased) {
                positionMs = runCatching { activePlayer.currentPosition.coerceAtLeast(0L) }.getOrDefault(0L)
                val duration = runCatching { activePlayer.duration }.getOrDefault(0L)
                if (duration > 0L) durationMs = duration
                delay(500L)
            }
        }
    }

    private fun stopProgressLoop() { progressJob?.cancel(); progressJob = null }

    fun release() {
        if (isReleased) return
        isReleased = true
        stopProgressLoop(); actionJob?.cancel(); autoNextJob?.cancel(); mixRefreshJob?.cancel(); vibePrefetchJob?.cancel()
        PlaybackService.onLikeToggled = null
        PlaybackService.onNextRequested = null
        PlaybackService.onPreviousRequested = null
        attachedPlayer?.let { prev -> runCatching { prev.removeListener(playerListener) } }
        attachedPlayer = null
        controllerFuture?.let { future -> runCatching { MediaController.releaseFuture(future) } }
        controllerFuture = null; mediaController = null
        runCatching { fallbackPlayer.release() }
        scope.cancel()
    }

    private class OkHttpStreamDataSource(
        private val client: OkHttpClient,
        private val headersForUri: (Uri) -> Map<String, String>,
    ) : BaseDataSource(true) {
        private var currentUri: Uri? = null
        private var response: Response? = null
        private var stream: InputStream? = null
        private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
        private var opened = false

        override fun open(dataSpec: DataSpec): Long {
            closeQuietly(); transferInitializing(dataSpec)
            val uri = dataSpec.uri; currentUri = uri
            val start = dataSpec.position
            val rangeHeader = if (dataSpec.length != C.LENGTH_UNSET.toLong() && dataSpec.length > 0L) "bytes=$start-${start + dataSpec.length - 1}" else "bytes=$start-"
            val extraHeaders = headersForUri(uri)
            val hasPresetRange = uri.getQueryParameter("range") != null
            fun buildRequest(includeRange: Boolean): Request {
                val builder = Request.Builder().url(uri.toString())
                if (includeRange && !hasPresetRange) builder.header("Range", rangeHeader)
                for (entry in extraHeaders.entries) builder.header(entry.key, entry.value)
                if (extraHeaders.keys.none { it.equals("User-Agent", ignoreCase = true) }) builder.header("User-Agent", StreamResolver.USER_AGENT)
                return builder.build()
            }
            var resp = try { client.newCall(buildRequest(includeRange = !hasPresetRange)).execute() } catch (e: IOException) { throw IOException("Network open failed: ${e.message}", e) }
            if (resp.code == 403 && !hasPresetRange) {
                resp.close()
                resp = try { client.newCall(buildRequest(includeRange = false)).execute() } catch (e: IOException) { throw IOException("Network retry failed: ${e.message}", e) }
            }
            if (!resp.isSuccessful) { val code = resp.code; val host = resp.request.url.host; resp.close(); throw IOException("HTTP $code from stream CDN ($host)") }
            val body = resp.body ?: run { resp.close(); throw IOException("Empty stream body") }
            response = resp; stream = body.byteStream()
            bytesRemaining = if (resp.code == 206 && dataSpec.length != C.LENGTH_UNSET.toLong() && dataSpec.length > 0L) dataSpec.length else body.contentLength().takeIf { it > 0L } ?: C.LENGTH_UNSET.toLong()
            opened = true; transferStarted(dataSpec)
            return if (bytesRemaining == C.LENGTH_UNSET.toLong()) C.LENGTH_UNSET.toLong() else bytesRemaining
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
            val input = stream ?: return C.RESULT_END_OF_INPUT
            val toRead = if (bytesRemaining != C.LENGTH_UNSET.toLong()) minOf(length.toLong(), bytesRemaining).toInt() else length
            val read = try { input.read(buffer, offset, toRead) } catch (e: IOException) { throw IOException("Stream read failed: ${e.message}", e) }
            if (read == -1) { bytesRemaining = 0L; return C.RESULT_END_OF_INPUT }
            if (bytesRemaining != C.LENGTH_UNSET.toLong()) bytesRemaining = (bytesRemaining - read).coerceAtLeast(0L)
            bytesTransferred(read); return read
        }

        override fun getUri(): Uri? = currentUri
        override fun close() { closeQuietly(); if (opened) { opened = false; transferEnded() } }
        private fun closeQuietly() { try { stream?.close() } catch (_: IOException) {} finally { stream = null }; try { response?.close() } catch (_: Exception) {} finally { response = null } }
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        private val JSON_MEDIA_TYPE = "application/json".toMediaType()
        fun searchYouTubeMusic(client: OkHttpClient, query: String): List<Song> {
            val payload = buildJsonObject {
                putJsonObject("context") { putJsonObject("client") { put("clientName", "WEB_REMIX"); put("clientVersion", "1.20260707.12.00"); put("hl", "en"); put("gl", "US") } }
                put("query", query)
            }
            val request = Request.Builder().url("https://music.youtube.com/youtubei/v1/search?prettyPrint=false")
                .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                .header("Origin", "https://music.youtube.com").header("Referer", "https://music.youtube.com/")
                .header("X-YouTube-Client-Name", "67").header("X-YouTube-Client-Version", "1.20260707.12.00")
                .header("User-Agent", StreamResolver.USER_AGENT).build()
            val raw = client.newCall(request).execute().use { if (!it.isSuccessful) throw IOException("Search HTTP ${it.code}"); it.body?.string().orEmpty() }
            if (raw.isBlank()) return emptyList()
            val root = json.parseToJsonElement(raw).jsonObject
            val songs = LinkedHashMap<String, Song>()
            collectSongs(root, songs)
            return songs.values.toList()
        }
        private fun collectSongs(element: JsonElement, out: LinkedHashMap<String, Song>) {
            when (element) {
                is JsonObject -> {
                    val renderer = element["musicResponsiveListItemRenderer"]?.jsonObject
                    if (renderer != null) {
                        val videoId = extractVideoId(renderer)
                        if (!videoId.isNullOrBlank() && !out.containsKey(videoId)) {
                            val flexColumns = renderer["flexColumns"]?.jsonArray.orEmpty()
                            val title = flexColumns.getOrNull(0)?.let(::extractRunsText).orEmpty().ifBlank { videoId }
                            val subtitle = flexColumns.drop(1).mapNotNull(::extractRunsText).filter { it.isNotBlank() }.joinToString(" • ")
                            val thumb = element["thumbnail"]?.jsonObject ?: renderer["thumbnail"]?.jsonObject
                            val artwork = extractThumbUrl(thumb) ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
                            out[videoId] = Song(videoId, title, subtitle, artwork)
                        }
                    }
                    element.values.forEach { collectSongs(it, out) }
                }
                is JsonArray -> element.forEach { collectSongs(it, out) }
                else -> Unit
            }
        }
        private fun extractThumbUrl(thumbObj: JsonObject?): String? {
            val thumbnails = thumbObj?.get("musicThumbnailRenderer")?.jsonObject?.get("thumbnail")?.jsonObject?.get("thumbnails")?.jsonArray ?: thumbObj?.get("thumbnails")?.jsonArray ?: return null
            return thumbnails.lastOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
        }
        private fun extractVideoId(renderer: JsonObject): String? {
            renderer["playlistItemData"]?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull?.let { if (it.isNotBlank()) return it }
            return renderer["navigationEndpoint"]?.jsonObject?.get("watchEndpoint")?.jsonObject?.get("videoId")?.jsonPrimitive?.contentOrNull
        }
        private fun extractRunsText(columnElement: JsonElement): String? {
            val column = columnElement.jsonObject["musicResponsiveListItemFlexColumnRenderer"]?.jsonObject ?: return null
            val runs = column["text"]?.jsonObject?.get("runs")?.jsonArray ?: return null
            val text = runs.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }.joinToString("").trim()
            return text.ifEmpty { null }
        }
    }
}
