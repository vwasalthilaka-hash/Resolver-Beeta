package com.example.resolver.player

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class UserPlaylist(
    val id: String,
    val name: String,
    val songs: List<Song>,
)

object PlaylistStore {
    private const val PREFS = "resolver_playlists"
    private const val KEY = "playlists_json"
    private var appContext: Context? = null

    val playlists = mutableStateListOf<UserPlaylist>()

    fun init(context: Context) {
        appContext = context.applicationContext
        reload()
    }

    fun reload() {
        val raw = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.getString(KEY, null) ?: return
        runCatching {
            val arr = JSONArray(raw)
            playlists.clear()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val sArr = obj.optJSONArray("songs") ?: JSONArray()
                val songs = buildList {
                    for (j in 0 until sArr.length()) {
                        val sObj = sArr.optJSONObject(j) ?: continue
                        add(
                            Song(
                                id = sObj.optString("id"),
                                title = sObj.optString("title"),
                                artistLine = sObj.optString("artistLine"),
                                artworkUrl = sObj.optString("artworkUrl").ifBlank { null },
                            ),
                        )
                    }
                }
                playlists.add(UserPlaylist(obj.optString("id"), obj.optString("name"), songs))
            }
        }
    }

    fun createPlaylist(name: String, initialSongs: List<Song>): UserPlaylist {
        val pl = UserPlaylist(
            id = UUID.randomUUID().toString().take(8),
            name = name.trim().ifBlank { "My Playlist" },
            songs = initialSongs.distinctBy { it.id },
        )
        playlists.add(0, pl)
        persist()
        return pl
    }

    fun addSongToPlaylist(playlistId: String, song: Song) {
        val idx = playlists.indexOfFirst { it.id == playlistId }
        if (idx < 0) return
        val current = playlists[idx]
        if (current.songs.any { it.id == song.id }) return
        playlists[idx] = current.copy(songs = current.songs + song)
        persist()
    }

    fun moveSong(playlistId: String, fromIndex: Int, toIndex: Int) {
        val idx = playlists.indexOfFirst { it.id == playlistId }
        if (idx < 0) return
        val list = playlists[idx].songs.toMutableList()
        if (fromIndex !in list.indices || toIndex !in list.indices) return
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        playlists[idx] = playlists[idx].copy(songs = list)
        persist()
    }

    private fun persist() {
        val prefs = appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE) ?: return
        val arr = JSONArray()
        playlists.forEach { pl ->
            val sArr = JSONArray()
            pl.songs.forEach { s ->
                sArr.put(
                    JSONObject()
                        .put("id", s.id)
                        .put("title", s.title)
                        .put("artistLine", s.artistLine)
                        .put("artworkUrl", s.artworkUrl.orEmpty()),
                )
            }
            arr.put(JSONObject().put("id", pl.id).put("name", pl.name).put("songs", sArr))
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }
}
