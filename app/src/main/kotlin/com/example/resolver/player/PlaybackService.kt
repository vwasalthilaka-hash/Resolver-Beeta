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
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * PCM stereo orbit processor.
 * Pan is calculated on the audio-rendering thread, not on Compose's UI thread.
 * Media3 audio processors are used for PCM only; encoded passthrough/offload bypasses this.
 */
@UnstableApi
private class Orbit8DAudioProcessor : BaseAudioProcessor() {
    @Volatile var enabled: Boolean = false
    @Volatile var speedHz: Float = 0.22f
    @Volatile var depth: Float = 1f

    private var phase = 0.0
    private var channels = 0
    private var encoding = C.ENCODING_INVALID
    private var sampleRate = 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        channels = inputAudioFormat.channelCount
        encoding = inputAudioFormat.encoding
        sampleRate = inputAudioFormat.sampleRate
        return if (
            channels == 2 &&
            (encoding == C.ENCODING_PCM_16BIT || encoding == C.ENCODING_PCM_FLOAT)
        ) inputAudioFormat else AudioProcessor.AudioFormat.NOT_SET
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val bytesPerSample = when (encoding) {
            C.ENCODING_PCM_16BIT -> 2
            C.ENCODING_PCM_FLOAT -> 4
            else -> {
                inputBuffer.position(inputBuffer.limit())
                return
            }
        }
        val frameBytes = bytesPerSample * 2
        val usableBytes = inputBuffer.remaining() - (inputBuffer.remaining() % frameBytes)
        if (usableBytes <= 0) return

        val output = replaceOutputBuffer(usableBytes).order(ByteOrder.nativeOrder())
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val frames = usableBytes / frameBytes

        for (i in 0 until frames) {
            val active = enabled
            val pan = if (active) {
                (sin(phase) * depth.coerceIn(0f, 1f)).toFloat()
            } else 0f

            // Constant-centre balance: the opposite channel fades smoothly, centre stays unchanged.
            val leftGain = if (pan > 0f) cos(pan * (PI.toFloat() / 2f)) else 1f
            val rightGain = if (pan < 0f) cos(-pan * (PI.toFloat() / 2f)) else 1f

            if (encoding == C.ENCODING_PCM_16BIT) {
                val left = input.short.toFloat()
                val right = input.short.toFloat()
                output.putShort((left * leftGain).toInt().coerceIn(-32768, 32767).toShort())
                output.putShort((right * rightGain).toInt().coerceIn(-32768, 32767).toShort())
            } else {
                val left = input.float
                val right = input.float
                output.putFloat((left * leftGain).coerceIn(-1f, 1f))
                output.putFloat((right * rightGain).coerceIn(-1f, 1f))
            }

            if (active && sampleRate > 0) {
                phase += (2.0 * PI * speedHz.coerceIn(0.05f, 0.8f) / sampleRate)
                if (phase >= 2.0 * PI) phase -= 2.0 * PI
            }
        }
        output.flip()
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        phase = 0.0
    }

    override fun onReset() {
        phase = 0.0
        channels = 0
        encoding = C.ENCODING_INVALID
        sampleRate = 0
    }
}

@OptIn(UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null
    internal val mainHandler = Handler(Looper.getMainLooper())

    private var currentMediaId = ""
    private var currentStreamUrl = ""
    private var currentTitle = "Resolver"
    private var currentArtist = ""
    private var isLiked = false
    private var isDisliked = false
    private var endHandledForMediaId = ""
    private val artworkCache = ConcurrentHashMap<String, ByteArray>()
    private lateinit var orbitProcessor: Orbit8DAudioProcessor

    override fun onCreate() {
        super.onCreate()
        loadDislikedIds(applicationContext)
        loadLikedIds(applicationContext)

        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelName(com.example.resolver.R.string.app_name)
                .build()
        )

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Resolver/1.0 (Android)")
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)
        val sourceFactory = DefaultMediaSourceFactory(
            DefaultDataSource.Factory(this, httpFactory)
        )

        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        orbitProcessor = Orbit8DAudioProcessor()
        orbitProcessor.enabled = saved8DEnabled
        orbitProcessor.speedHz = saved8DSpeed
        processorRef = WeakReference(orbitProcessor)

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioOutputPlaybackParams: Boolean
            ): androidx.media3.exoplayer.audio.AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(enableFloatOutput)
                    .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                    .setAudioProcessors(arrayOf(orbitProcessor))
                    .build()
            }
        }

        val exo = ExoPlayer.Builder(this, renderersFactory)
            .setMediaSourceFactory(sourceFactory)
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()

        exo.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                this@PlaybackService.let {
                    Companion.audioSessionId =
                        audioSessionId.takeIf { id -> id != C.AUDIO_SESSION_ID_UNSET } ?: 0
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                Log.i(TAG, "Playback state=$playbackState, playing=${exo.isPlaying}")
                if (playbackState == Player.STATE_ENDED && currentMediaId.isNotBlank()) {
                    if (endHandledForMediaId != currentMediaId) {
                        endHandledForMediaId = currentMediaId
                        mainHandler.post { onNextRequested?.invoke() }
                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e(TAG, "ExoPlayer error ${error.errorCodeName}: ${error.message}", error)
                mainHandler.postDelayed({
                    if (currentMediaId.isNotBlank() && endHandledForMediaId != currentMediaId) {
                        endHandledForMediaId = currentMediaId
                        onNextRequested?.invoke()
                    }
                }, 400L)
            }
        })

        player = exo
        audioSessionId = exo.audioSessionId.takeIf { it != C.AUDIO_SESSION_ID_UNSET } ?: 0
        currentPlayerRef = WeakReference(exo)
        serviceInstanceRef = WeakReference(this)

        val activityIntent = packageManager.getLaunchIntentForPackage(packageName)?.let {
            PendingIntent.getActivity(
                this, 0, it,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        mediaSession = MediaSession.Builder(this, exo)
            .setCallback(SessionCallback())
            .setCustomLayout(buildCustomLayout())
            .apply { if (activityIntent != null) setSessionActivity(activityIntent) }
            .build()
    }

    private fun buildCustomLayout(): List<CommandButton> = listOf(
        CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setDisplayName(if (isLiked) "Liked" else "Like")
            .setIconResId(if (isLiked) android.R.drawable.btn_star_big_on else android.R.drawable.btn_star_big_off)
            .setSessionCommand(SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY)).build(),
        CommandButton.Builder(CommandButton.ICON_PREVIOUS)
            .setDisplayName("Previous")
            .setSessionCommand(SessionCommand(ACTION_PREVIOUS_TRACK, Bundle.EMPTY)).build(),
        CommandButton.Builder(CommandButton.ICON_NEXT)
            .setDisplayName("Next")
            .setSessionCommand(SessionCommand(ACTION_NEXT_TRACK, Bundle.EMPTY)).build(),
        CommandButton.Builder(CommandButton.ICON_UNDEFINED)
            .setDisplayName("Ignore")
            .setIconResId(android.R.drawable.ic_menu_close_clear_cancel)
            .setSessionCommand(SessionCommand(ACTION_DISLIKE, Bundle.EMPTY)).build()
    )

    private fun refreshSessionLayout() {
        mediaSession?.let { session -> runCatching { session.setCustomLayout(buildCustomLayout()) } }
    }

    private fun buildMetadata(bytes: ByteArray?, uri: Uri?): MediaMetadata {
        val b = MediaMetadata.Builder()
            .setTitle(currentTitle)
            .setArtist(currentArtist.ifBlank { "Resolver" })
        if (bytes != null) b.setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER)
        else if (uri != null) b.setArtworkUri(uri)
        return b.build()
    }

    private fun applyArtwork(mediaId: String, bytes: ByteArray) {
        if (mediaId != currentMediaId) return
        val exo = player ?: return
        if (exo.mediaItemCount == 0 || currentStreamUrl.isBlank()) return
        val item = MediaItem.Builder()
            .setMediaId(currentMediaId)
            .setUri(Uri.parse(currentStreamUrl))
            .setMediaMetadata(buildMetadata(bytes, null))
            .build()
        runCatching {
            val pos = exo.currentPosition
            val index = exo.currentMediaItemIndex.coerceAtLeast(0)
            exo.replaceMediaItem(index, item)
            if (pos > 0) exo.seekTo(index, pos)
        }
        refreshSessionLayout()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) stopSelf()
    }

    override fun onDestroy() {
        audioSessionId = 0
        serviceInstanceRef = null
        currentPlayerRef = null
        artworkCache.clear()
        mediaSession?.release()
        mediaSession = null
        player?.release()
        player = null
        super.onDestroy()
    }

    private inner class SessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val commands = Player.Commands.Builder().addAll(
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
                Player.COMMAND_GET_METADATA
            ).build()
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS
                .buildUpon()
                .add(SessionCommand(ACTION_TOGGLE_LIKE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_PREVIOUS_TRACK, Bundle.EMPTY))
                .add(SessionCommand(ACTION_NEXT_TRACK, Bundle.EMPTY))
                .add(SessionCommand(ACTION_DISLIKE, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailablePlayerCommands(commands)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onPlayerCommandRequest(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            playerCommand: Int
        ): Int {
            when (playerCommand) {
                Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> {
                    mainHandler.post { onNextRequested?.invoke() }
                    return SessionResult.RESULT_SUCCESS
                }
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> {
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
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_TOGGLE_LIKE -> {
                    val id = currentMediaId
                    isLiked = !isLiked
                    if (isLiked) isDisliked = false
                    if (id.isNotBlank()) setLiked(applicationContext, id, isLiked)
                    refreshSessionLayout()
                    mainHandler.post {
                        onLikeToggled?.invoke(isLiked)
                        if (isLiked && id.isNotBlank()) onLikeSeedRequested?.invoke(id, currentTitle, currentArtist)
                    }
                }
                ACTION_PREVIOUS_TRACK -> mainHandler.post {
                    if (onPreviousRequested != null) onPreviousRequested?.invoke()
                    else player?.seekToPreviousMediaItem()
                }
                ACTION_NEXT_TRACK -> mainHandler.post {
                    if (onNextRequested != null) onNextRequested?.invoke()
                    else player?.seekToNextMediaItem()
                }
                ACTION_DISLIKE -> {
                    val id = currentMediaId
                    isDisliked = true
                    isLiked = false
                    if (id.isNotBlank()) {
                        markDisliked(applicationContext, id)
                        setLiked(applicationContext, id, false)
                    }
                    refreshSessionLayout()
                    mainHandler.post {
                        if (id.isNotBlank()) onSongDisliked?.invoke(id)
                        if (onNextRequested != null) onNextRequested?.invoke()
                        else player?.seekToNextMediaItem()
                    }
                }
                else -> return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
            Futures.immediateFailedFuture(UnsupportedOperationException("No saved resumption state"))
    }

    private fun artworkCandidates(raw: String?, id: String): List<String> = buildList {
        if (!raw.isNullOrBlank()) add(raw)
        if (id.isNotBlank() && !id.startsWith("/") && !id.startsWith("content://")) {
            add("https://i.ytimg.com/vi/$id/maxresdefault.jpg")
            add("https://i.ytimg.com/vi/$id/hqdefault.jpg")
            add("https://i.ytimg.com/vi/$id/sddefault.jpg")
        }
    }.distinct()

    private fun fetchArtwork(candidates: List<String>): ByteArray? {
        for (url in candidates) {
            artworkCache[url]?.let { return it }
            val bytes = runCatching {
                val connection = URL(url).openConnection() as HttpURLConnection
                connection.connectTimeout = 8_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("User-Agent", "Resolver/1.0 (Android)")
                connection.inputStream.use { stream ->
                    val bmp = BitmapFactory.decodeStream(stream) ?: return@use null
                    if (bmp.width < 240 || bmp.height < 240) {
                        bmp.recycle()
                        return@use null
                    }
                    val side = min(bmp.width, bmp.height)
                    val square = Bitmap.createBitmap(
                        bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side
                    )
                    if (square !== bmp) bmp.recycle()
                    val out = ByteArrayOutputStream()
                    square.compress(Bitmap.CompressFormat.JPEG, 92, out)
                    square.recycle()
                    out.toByteArray()
                }.also { connection.disconnect() }
            }.getOrNull()
            if (bytes != null) {
                artworkCache[url] = bytes
                return bytes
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
        liked: Boolean
    ) {
        val exo = player ?: return
        if (isDisliked(mediaId)) {
            mainHandler.post { onNextRequested?.invoke() }
            return
        }
        if (streamUrl.isBlank() ||
            (!streamUrl.startsWith("http://") && !streamUrl.startsWith("https://"))
        ) {
            Log.e(TAG, "Invalid stream URL for $mediaId")
            mainHandler.post { onNextRequested?.invoke() }
            return
        }

        currentMediaId = mediaId
        endHandledForMediaId = ""
        currentStreamUrl = streamUrl
        currentTitle = title.ifBlank { "Resolver" }
        currentArtist = artist
        isLiked = liked || isLiked(mediaId)
        isDisliked = false
        exo.repeatMode = Player.REPEAT_MODE_OFF

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent(headers["User-Agent"] ?: "Resolver/1.0 (Android)")
            .setDefaultRequestProperties(headers)
            .setConnectTimeoutMs(15_000)
            .setReadTimeoutMs(15_000)
            .setAllowCrossProtocolRedirects(true)
        val mediaFactory = DefaultMediaSourceFactory(
            DefaultDataSource.Factory(this, httpFactory)
        )
        val candidates = artworkCandidates(artworkUrl, mediaId)
        val cached = candidates.firstNotNullOfOrNull { artworkCache[it] }
        val fallback = candidates.firstOrNull()?.let(Uri::parse)
        val item = MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(Uri.parse(streamUrl))
            .setMediaMetadata(buildMetadata(cached, fallback))
            .build()

        exo.stop()
        exo.clearMediaItems()
        exo.setMediaSource(mediaFactory.createMediaSource(item))
        exo.prepare()
        exo.playWhenReady = true
        refreshSessionLayout()

        if (cached == null && candidates.isNotEmpty()) {
            Thread {
                val image = fetchArtwork(candidates)
                if (image != null) mainHandler.post { applyArtwork(mediaId, image) }
            }.start()
        }
    }

    companion object {
        private const val TAG = "ResolverPlayback"
        private const val PREFS_NAME = "resolver_playback_prefs"
        private const val KEY_DISLIKED_IDS = "disliked_media_ids"
        private const val KEY_LIKED_IDS = "liked_media_ids"
        private const val KEY_8D_ENABLED = "resolver_8d_enabled"
        private const val KEY_8D_SPEED = "resolver_8d_speed"

        const val ACTION_TOGGLE_LIKE = "com.example.resolver.action.TOGGLE_LIKE"
        const val ACTION_PREVIOUS_TRACK = "com.example.resolver.action.PREVIOUS_TRACK"
        const val ACTION_DISLIKE = "com.example.resolver.action.DISLIKE"
        const val ACTION_NEXT_TRACK = "com.example.resolver.action.NEXT_TRACK"

        private val dislikedIds = ConcurrentHashMap.newKeySet<String>()
        private val likedIds = ConcurrentHashMap.newKeySet<String>()

        @Volatile var audioSessionId: Int = 0
            private set
        @Volatile var onLikeToggled: ((Boolean) -> Unit)? = null
        @Volatile var onLikeSeedRequested: ((String, String, String) -> Unit)? = null
        @Volatile var onSongDisliked: ((String) -> Unit)? = null
        @Volatile var onNextRequested: (() -> Unit)? = null
        @Volatile var onPreviousRequested: (() -> Unit)? = null

        @Volatile private var serviceInstanceRef: WeakReference<PlaybackService>? = null
        @Volatile private var currentPlayerRef: WeakReference<ExoPlayer>? = null
        @Volatile private var processorRef: WeakReference<Orbit8DAudioProcessor>? = null
        @Volatile private var saved8DEnabled = false
        @Volatile private var saved8DSpeed = 0.22f

        fun setPlaybackSpeed(speed: Float) {
            val safe = speed.coerceIn(0.70f, 1.25f)
            val apply = {
                currentPlayerRef?.get()?.let { p ->
                    runCatching { p.playbackParameters = PlaybackParameters(safe, 1f) }
                }
            }
            val service = serviceInstanceRef?.get()
            if (service == null || Looper.myLooper() == Looper.getMainLooper()) apply()
            else service.mainHandler.post { apply() }
        }

        fun set8DEnabled(enabled: Boolean) {
            saved8DEnabled = enabled
            processorRef?.get()?.enabled = enabled
        }

        fun set8DSpeed(speed: Float) {
            saved8DSpeed = speed.coerceIn(0.05f, 0.8f)
            processorRef?.get()?.speedHz = saved8DSpeed
        }

        fun is8DEnabled(): Boolean = processorRef?.get()?.enabled ?: saved8DEnabled

        fun loadDislikedIds(context: Context) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            dislikedIds.addAll(prefs.getStringSet(KEY_DISLIKED_IDS, emptySet()).orEmpty())
        }

        fun loadLikedIds(context: Context) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            likedIds.addAll(prefs.getStringSet(KEY_LIKED_IDS, emptySet()).orEmpty())
        }

        fun isLiked(mediaId: String): Boolean = mediaId.isNotBlank() && mediaId in likedIds
        fun isDisliked(mediaId: String): Boolean = mediaId.isNotBlank() && mediaId in dislikedIds
        fun getDislikedIds(): Set<String> = dislikedIds.toSet()

        fun setLiked(context: Context, mediaId: String, liked: Boolean) {
            if (mediaId.isBlank()) return
            if (liked) likedIds.add(mediaId) else likedIds.remove(mediaId)
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY_LIKED_IDS, likedIds.toSet()).apply()
        }

        fun markDisliked(context: Context, mediaId: String) {
            if (mediaId.isBlank()) return
            dislikedIds.add(mediaId)
            context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit().putStringSet(KEY_DISLIKED_IDS, dislikedIds.toSet()).apply()
        }

        fun playWithHeaders(
            mediaId: String,
            streamUrl: String,
            headers: Map<String, String> = emptyMap(),
            title: String = "Resolver",
            artist: String = "",
            artworkUrl: String? = null,
            liked: Boolean = false
        ) {
            val service = serviceInstanceRef?.get() ?: run {
                Log.w(TAG, "PlaybackService not active")
                return
            }
            if (isDisliked(mediaId)) {
                val skip = { onNextRequested?.invoke() }
                if (Looper.myLooper() == Looper.getMainLooper()) skip()
                else service.mainHandler.post { skip() }
                return
            }
            val action = {
                service.playStreamInternal(mediaId, streamUrl, headers, title, artist, artworkUrl, liked)
            }
            if (Looper.myLooper() == Looper.getMainLooper()) action()
            else service.mainHandler.post { action() }
        }
    }

    init {
        // Set in onCreate after processor construction; kept here only for lifecycle clarity.
    }
}
