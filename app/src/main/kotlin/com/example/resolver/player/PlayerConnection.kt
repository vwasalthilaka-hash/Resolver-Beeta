package com.example.resolver.player

import android.content.Context
import com.example.resolver.data.stream.StreamResolver
import com.example.resolver.network.ResolverHttp

object ResolverControllerProvider {

    @Volatile
    private var instance: ResolverController? = null

    fun getOrCreate(context: Context): ResolverController {
        val current = instance
        if (current != null && !current.isReleased) return current

        return synchronized(this) {
            val existing = instance
            if (existing != null && !existing.isReleased) {
                existing
            } else {
                val appContext = context.applicationContext
                val client = ResolverHttp.createClient()
                val resolver = StreamResolver(
                    client = client,
                    ytPackageOnly = { false },
                )
                ResolverController(
                    context = appContext,
                    httpClient = client,
                    resolver = resolver,
                ).also { instance = it }
            }
        }
    }

    fun release() {
        synchronized(this) {
            instance?.release()
            instance = null
        }
    }
}

class PlayerConnection(
    private val context: Context,
) {
    val controller: ResolverController
        get() = ResolverControllerProvider.getOrCreate(context)

    fun connect() {
        controller.connect()
    }

    fun playSong(song: Song, playlist: List<Song>? = null) {
        controller.playSong(song, playlist)
    }

    fun togglePlayPause() {
        controller.togglePlayPause()
    }

    fun playNext() {
        controller.playNext()
    }

    fun playPrevious() {
        controller.playPrevious()
    }

    fun seekTo(ms: Long) {
        controller.seekTo(ms)
    }

    fun release() {
        ResolverControllerProvider.release()
    }
}
