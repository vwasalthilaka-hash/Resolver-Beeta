package com.example.resolver.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import java.io.ByteArrayOutputStream
import java.lang.ref.WeakReference
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.min

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {

    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private var currentMediaId: String = ""
    private var currentStreamUrl: String = ""
    private var currentTitle: String = "Resolver"
    private var currentArtist: String = ""
    private var currentArtworkUrl: String? = null
    private var isLiked: Boolean = false
    private var isDisliked: Boolean = false

    private val artworkCache = ConcurrentHashMap<String, ByteArray>()

    override fun onCreate() {
        super.onCreate()

        loadDislikedIds(applicationContext)
        loadLikedIds(applicationContext)

        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
       .setChannelName(com.example.resolver.R.string.app_name)
            .build()
        setMediaNotificationProvider(notificationProvider)

        val httpDataSourceFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Resolver/1.0 (Android)")
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)

        val dataSourceFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(dataSourceFactory)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val exoPlayer = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                PlaybackService.audioSessionId =
                    audioSessionId.takeIf { it != C.AUDIO_SESSION_ID_UNSET } ?: 0
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                Log.i(
                    TAG,
                    "Playback state=$playbackState, isPlaying=${exoPlayer.isPlaying}, playWhenReady=${exoPlayer.playWhenReady}",
                )
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(
                    TAG,
                    "ExoPlayer error code=${error.errorCode} (${error.errorCodeName}): ${error.message}",
                    error,
                )
            }
        })

        player = exoPlayer
        audioSessionId = exoPlayer.audioSessionId.takeIf { it != C.AUDIO_SESSION_ID_UNSET } ?: 0
        currentPlayerRef = WeakReference(exoPlayer)
        serviceInstanceRef = WeakReference(this)

        val sessionActivityIntent = packageManager
            .getLaunchIntentForPackage(packageName)
            ?.let { launchIntent ->
                PendingIntent.getActivity(
                    this,
                    0,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }

        mediaSession = MediaSession.Builder(this, exoPlayer)
            .setCallback(SessionCallback())
            .setCustomLayout(buildCustomLayout())
            .apply {
                if (sessionActivityIntent != null) {
                    setSessionActivity(sessionActivityIntent)
                }
            }
            .build()
    }

    private fun buildCustomLayout(): List<CommandButton> {
        val likeButton = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setDisplayName(if (isLiked) "Liked" else "Like")
            .setIconResId(
                if (isLiked) android.R.drawable.btn_star_big_on
                else android.R.drawable.btn_star_big_off,
            )
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY))
            .build()

        val previousButton = CommandButton.Builder(CommandButton.ICON_PREVIOUS)
            .setDisplayName("Previous")
            .setSessionCommand(SessionCommand(ACTION_PREVIOUS_TRACK, Bundle.EMPTY))
            .build()

        val nextButton = CommandButton.Builder(CommandButton.ICON_NEXT)
            .setDisplayName("Next")
            .setSessionCommand(SessionCommand(ACTION_NEXT_TRACK, Bundle.EMPTY))
            .build()

        val ignoreButton = CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setDisplayName("Ignore")
            .setIconResId(android.R.drawable.ic_menu_close_clear_cancel)
            .setSessionCommand(SessionCommand(ACTION_DISLIKE, Bundle.EMPTY))
            .build()

        // Play/Pause is handled natively by ExoPlayer in Media3's transport controls.
        return listOf(likeButton, previousButton, nextButton, ignoreButton)
    }

    private fun refreshSessionLayout() {
        val session = mediaSession ?: return
        runCatching { session.setCustomLayout(buildCustomLayout()) }
    }

    private fun buildMetadata(artworkBytes: ByteArray?, artworkUri: Uri?): MediaMetadata {
        val builder = MediaMetadata.Builder()
            .setTitle(currentTitle)
            .setArtist(currentArtist.ifBlank { "Resolver" })

        if (artworkBytes != null) {
            builder.setArtworkData(artworkBytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        } else if (artworkUri != null) {
            builder.setArtworkUri(artworkUri)
        }
        return builder.build()
    }

    private fun applyArtworkToCurrentMediaItem(mediaId: String, bytes: ByteArray) {
        if (mediaId != currentMediaId) return
        val exoPlayer = player ?: return
        if (exoPlayer.mediaItemCount == 0 || currentStreamUrl.isBlank()) return

        val updatedItem = MediaItem.Builder()
            .setMediaId(currentMediaId)
            .setUri(Uri.parse(currentStreamUrl))
            .setMediaMetadata(buildMetadata(artworkBytes = bytes, artworkUri = null))
            .build()

        runCatching {
            val pos = exoPlayer.currentPosition
            val idx = exoPlayer.currentMediaItemIndex.coerceAtLeast(0)
            exoPlayer.replaceMediaItem(idx, updatedItem)
            if (pos > 0L) exoPlayer.seekTo(idx, pos)
        }
        refreshSessionLayout()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        audioSessionId = 0
        serviceInstanceRef = null
        currentPlayerRef = null
        artworkCache.clear()
        mediaSession?.run {
            release()
            mediaSession = null
        }
        player?.run {
            release()
            player = null
        }
        super.onDestroy()
    }

    private inner class SessionCallback : MediaSession.Callback {

        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val playerCommands = Player.Commands.Builder()
                .addAll(
                    Player.COMMAND_PLAY_PAUSE,
                    Player.COMMAND_PREPARE,
                    Player.COMMAND_STOP,
                    Player.COMMAND_SEEK_TO_PREVIOUS,
                    Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                    Player.COMMAND_SEEK_TO_NEXT,
                    Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                    Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM,
                    Player.COMMAND_SET_SHUFFLE_MODE,
                    Player.COMMAND_SET_REPEAT_MODE,
                    Player.COMMAND_SET_MEDIA_ITEM,
                    Player.COMMAND_CHANGE_MEDIA_ITEMS,
                    Player.COMMAND_GET_CURRENT_MEDIA_ITEM,
                    Player.COMMAND_GET_TIMELINE,
                    Player.COMMAND_GET_METADATA,
                )
                .build()

            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_PREVIOUS_TRACK, Bundle.EMPTY))
                .add(SessionCommand(ACTION_NEXT_TRACK, Bundle.EMPTY))
                .add(SessionCommand(ACTION_DISLIKE, Bundle.EMPTY))
                .build()

            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailablePlayerCommands(playerCommands)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onPlayerCommandRequest(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            playerCommand: Int,
        ): Int {
            when (playerCommand) {
                Player.COMMAND_SEEK_TO_NEXT,
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> {
                    mainHandler.post { onNextRequested?.invoke() }
                    return SessionResult.RESULT_SUCCESS
                }
                Player.COMMAND_SEEK_TO_PREVIOUS,
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> {
                    mainHandler.post { onPreviousRequested?.invoke() }
                    return SessionResult.RESULT_SUCCESS
                }
            }
            return super.onPlayerCommandRequest(session, controller, playerCommand)
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_TOGGLE_LIKE -> {
                    val mediaId = currentMediaId
                    isLiked = !isLiked
                    if (isLiked) isDisliked = false
                    if (mediaId.isNotBlank()) {
                        setLiked(applicationContext, mediaId, isLiked)
                    }
                    refreshSessionLayout()
                    mainHandler.post {
                        onLikeToggled?.invoke(isLiked)
                        if (isLiked && mediaId.isNotBlank()) {
                            onLikeSeedRequested?.invoke(mediaId, currentTitle, currentArtist)
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                ACTION_PREVIOUS_TRACK -> {
                    mainHandler.post {
                        if (onPreviousRequested != null) {
                            onPreviousRequested?.invoke()
                        } else {
                            player?.seekToPreviousMediaItem()
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                ACTION_NEXT_TRACK -> {
                    mainHandler.post {
                        if (onNextRequested != null) {
                            onNextRequested?.invoke()
                        } else {
                            player?.seekToNextMediaItem()
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                ACTION_DISLIKE -> {
                    val mediaId = currentMediaId
                    isDisliked = true
                    isLiked = false
                    if (mediaId.isNotBlank()) {
                        markDisliked(applicationContext, mediaId)
                        setLiked(applicationContext, mediaId, false)
                    }
                    refreshSessionLayout()
                    mainHandler.post {
                        if (mediaId.isNotBlank()) {
                            onSongDisliked?.invoke(mediaId)
                        }
                        if (onNextRequested != null) {
                            onNextRequested?.invoke()
                        } else {
                            player?.seekToNextMediaItem()
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
            return Futures.immediateFailedFuture(
                UnsupportedOperationException("No saved resumption state"),
            )
        }
    }

    private fun bestArtworkCandidates(rawUrl: String?, mediaId: String): List<String> {
        val list = mutableListOf<String>()
        if (!rawUrl.isNullOrBlank()) {
            list += rawUrl
        }
        if (mediaId.isNotBlank() && !mediaId.startsWith("/") && !mediaId.startsWith("content://")) {
            list += "https://i.ytimg.com/vi/$mediaId/maxresdefault.jpg"
            list += "https://i.ytimg.com/vi/$mediaId/hqdefault.jpg"
            list += "https://i.ytimg.com/vi/$mediaId/sddefault.jpg"
        }
        return list.distinct()
    }

    private fun cropSquareClean(source: Bitmap): Bitmap {
        val side = min(source.width, source.height)
        val x = ((source.width - side) / 2).coerceAtLeast(0)
        val y = ((source.height - side) / 2).coerceAtLeast(0)
        val cropped = Bitmap.createBitmap(source, x, y, side, side)
        if (cropped !== source) {
            source.recycle()
        }
        return cropped
    }

    private fun fetchCleanArtworkBytes(candidates: List<String>): ByteArray? {
        for (url in candidates) {
            artworkCache[url]?.let { return it }
            val decoded = runCatching {
                val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 8_000
                    readTimeout = 10_000
                    setRequestProperty("User-Agent", "Resolver/1.0 (Android)")
                }
                conn.inputStream.use { stream ->
                    val opts = BitmapFactory.Options().apply {
                        inSampleSize = 1
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    val bmp = BitmapFactory.decodeStream(stream, null, opts)
                    if (bmp != null && bmp.width >= 240 && bmp.height >= 240) {
                        val square = cropSquareClean(bmp)
                        val out = ByteArrayOutputStream()
                        square.compress(Bitmap.CompressFormat.JPEG, 95, out)
                        square.recycle()
                        out.toByteArray()
                    } else {
                        bmp?.recycle()
                        null
                    }
                }
            }.getOrNull()
            if (decoded != null) {
                artworkCache[url] = decoded
                return decoded
            }
        }
        return null
    }

    private fun playStreamInternal(
        mediaId: String,
        streamUrl: String,
        headers: Map<String, String>,
        title: String,
        artist: String,
        artworkUrl: String?,
        liked: Boolean,
    ) {
        val exoPlayer = player ?: run {
            Log.w(TAG, "playWithHeaders ignored: ExoPlayer is null")
            return
        }

        if (isDisliked(mediaId)) {
            Log.i(TAG, "Skipping disliked track $mediaId")
            mainHandler.post { onNextRequested?.invoke() }
            return
        }

        if (
            streamUrl.isBlank() ||
            (!streamUrl.startsWith("http://") && !streamUrl.startsWith("https://"))
        ) {
            Log.e(TAG, "Invalid stream URL for $mediaId: $streamUrl")
            return
        }

        currentMediaId = mediaId
        currentStreamUrl = streamUrl
        currentTitle = title.ifBlank { "Resolver" }
        currentArtist = artist
        currentArtworkUrl = artworkUrl
        isLiked = liked || isLiked(mediaId)
        isDisliked = false
        exoPlayer.repeatMode = Player.REPEAT_MODE_OFF

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(headers["User-Agent"] ?: "Resolver/1.0 (Android)")
            .setDefaultRequestProperties(headers)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)

        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)
        val mediaSourceFactory = DefaultMediaSourceFactory(this)
            .setDataSourceFactory(dataSourceFactory)

        val candidates = bestArtworkCandidates(artworkUrl, mediaId)
        val cachedBytes = candidates.firstNotNullOfOrNull { artworkCache[it] }
        val fallbackUri = candidates.firstOrNull()?.let(Uri::parse)

        val mediaItem = MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(Uri.parse(streamUrl))
            .setMediaMetadata(buildMetadata(artworkBytes = cachedBytes, artworkUri = fallbackUri))
            .build()

        val mediaSource = mediaSourceFactory.createMediaSource(mediaItem)

        exoPlayer.stop()
        exoPlayer.clearMediaItems()
        exoPlayer.setMediaSource(mediaSource)
        exoPlayer.prepare()
        exoPlayer.playWhenReady = true

        refreshSessionLayout()

        if (cachedBytes == null && candidates.isNotEmpty()) {
            val targetId = mediaId
            Thread {
                val fetched = fetchCleanArtworkBytes(candidates)
                if (fetched != null) {
                    mainHandler.post { applyArtworkToCurrentMediaItem(targetId, fetched) }
                }
            }.start()
        }
    }

    companion object {
        private const val TAG = "ResolverPlayback"
        private const val PREFS_NAME = "resolver_playback_prefs"
        private const val KEY_DISLIKED_IDS = "disliked_media_ids"
        private const val KEY_LIKED_IDS = "liked_media_ids"

        const val ACTION_TOGGLE_LIKE = "com.example.resolver.action.TOGGLE_LIKE"
        const val ACTION_PREVIOUS_TRACK = "com.example.resolver.action.PREVIOUS_TRACK"
        const val ACTION_DISLIKE = "com.example.resolver.action.DISLIKE"
        const val ACTION_NEXT_TRACK = "com.example.resolver.action.NEXT_TRACK"

        private val dislikedIds = ConcurrentHashMap.newKeySet<String>()
        private val likedIds = ConcurrentHashMap.newKeySet<String>()

        @Volatile
        var audioSessionId: Int = 0
            private set

        @Volatile
        var onLikeToggled: ((Boolean) -> Unit)? = null

        @Volatile
        var onLikeSeedRequested: ((mediaId: String, title: String, artist: String) -> Unit)? = null

        @Volatile
        var onSongDisliked: ((mediaId: String) -> Unit)? = null

        @Volatile
        var onNextRequested: (() -> Unit)? = null

        @Volatile
        var onPreviousRequested: (() -> Unit)? = null

        @Volatile
        private var serviceInstanceRef: WeakReference<PlaybackService>? = null

        @Volatile
        private var currentPlayerRef: WeakReference<ExoPlayer>? = null

        fun loadDislikedIds(context: Context) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val saved = prefs.getStringSet(KEY_DISLIKED_IDS, emptySet()).orEmpty()
            dislikedIds.addAll(saved)
        }

        fun loadLikedIds(context: Context) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val saved = prefs.getStringSet(KEY_LIKED_IDS, emptySet()).orEmpty()
            likedIds.addAll(saved)
        }

        fun isLiked(mediaId: String): Boolean = mediaId.isNotBlank() && mediaId in likedIds

        fun setLiked(context: Context, mediaId: String, liked: Boolean) {
            if (mediaId.isBlank()) return
            if (liked) likedIds.add(mediaId) else likedIds.remove(mediaId)
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putStringSet(KEY_LIKED_IDS, likedIds.toSet()).apply()
        }

        fun isDisliked(mediaId: String): Boolean = mediaId.isNotBlank() && mediaId in dislikedIds

        fun getDislikedIds(): Set<String> = dislikedIds.toSet()

        fun markDisliked(context: Context, mediaId: String) {
            if (mediaId.isBlank()) return
            dislikedIds.add(mediaId)
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putStringSet(KEY_DISLIKED_IDS, dislikedIds.toSet()).apply()
        }

        fun playWithHeaders(
            mediaId: String,
            streamUrl: String,
            headers: Map<String, String> = emptyMap(),
            title: String = "Resolver",
            artist: String = "",
            artworkUrl: String? = null,
            liked: Boolean = false,
        ) {
            val service = serviceInstanceRef?.get()
            if (service == null) {
                Log.w(TAG, "playWithHeaders failed: PlaybackService not active yet")
                return
            }

            if (isDisliked(mediaId)) {
                Log.i(TAG, "playWithHeaders blocked disliked track $mediaId")
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    onNextRequested?.invoke()
                } else {
                    service.mainHandler.post { onNextRequested?.invoke() }
                }
                return
            }

            val runBlock = {
                service.playStreamInternal(
                    mediaId = mediaId,
                    streamUrl = streamUrl,
                    headers = headers,
                    title = title,
                    artist = artist,
                    artworkUrl = artworkUrl,
                    liked = liked,
                )
            }

            if (Looper.myLooper() == Looper.getMainLooper()) {
                runBlock()
            } else {
                service.mainHandler.post(runBlock)
            }
        }
    }
}
