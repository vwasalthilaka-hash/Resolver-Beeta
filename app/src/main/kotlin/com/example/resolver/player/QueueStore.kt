package com.example.resolver.player

import android.content.Context
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

data class ResolverPlaylist(
    val id: String,
    val name: String,
    val songs: List<Song> = emptyList(),
)

class QueueStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        "resolver_queue_store_v1",
        Context.MODE_PRIVATE,
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    val personalSeed: Long
        get() {
            val existing = prefs.getLong("personal_seed", 0L)
            if (existing != 0L) return existing
            val generated = System.currentTimeMillis() xor 0x5F3759DFL
            prefs.edit().putLong("personal_seed", generated).apply()
            return generated
        }

    private fun isLocalOrOfflineId(id: String): Boolean {
        val v = id.trim()
        return v.isBlank() ||
            v.startsWith("content://") ||
            v.startsWith("file://") ||
            v.startsWith("/") ||
            v.startsWith("local_") ||
            v.startsWith("offline_")
    }

    private fun songToJson(song: Song): JsonObject = buildJsonObject {
        put("id", song.id)
        put("title", song.title)
        put("artistLine", song.artistLine)
        if (song.artworkUrl != null) {
            put("artworkUrl", song.artworkUrl)
        }
    }

    private fun songFromJson(element: JsonElement): Song? {
        val obj = element as? JsonObject ?: return null
        val id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
        if (id.isBlank()) return null
        return Song(
            id = id,
            title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            artistLine = obj["artistLine"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            artworkUrl = obj["artworkUrl"]?.jsonPrimitive?.contentOrNull,
        )
    }

    private fun readRawHistory(): MutableList<Song> {
        val raw = prefs.getString("history_json", "[]").orEmpty()
        return runCatching {
            val arr = json.parseToJsonElement(raw) as? JsonArray ?: return@runCatching mutableListOf()
            arr.mapNotNull(::songFromJson).toMutableList()
        }.getOrElse { mutableListOf() }
    }

    private fun writeRawHistory(items: List<Song>) {
        val payload = buildJsonArray {
            items.forEach { add(songToJson(it)) }
        }
        prefs.edit().putString("history_json", json.encodeToString(payload)).apply()
    }

    fun getHistory(): List<Song> {
        val cleaned = readRawHistory()
            .filterNot { isLocalOrOfflineId(it.id) }
            .distinctBy { it.id }
            .take(50)
        writeRawHistory(cleaned)
        return cleaned
    }

    fun recordPlayed(song: Song) {
        if (isLocalOrOfflineId(song.id)) return
        val current = readRawHistory()
            .filterNot { isLocalOrOfflineId(it.id) || it.id == song.id }
            .toMutableList()
        current.add(0, song)
        writeRawHistory(current.take(50))
    }

    fun removeFromHistory(songId: String) {
        val current = readRawHistory().filterNot { it.id == songId }
        writeRawHistory(current)
    }

    private fun readRawPlaylists(): MutableList<ResolverPlaylist> {
        val raw = prefs.getString("playlists_json", "[]").orEmpty()
        return runCatching {
            val arr = json.parseToJsonElement(raw) as? JsonArray ?: return@runCatching mutableListOf()
            arr.mapNotNull { elem ->
                val obj = elem as? JsonObject ?: return@mapNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                if (id.isBlank()) return@mapNotNull null
                val songs = (obj["songs"] as? JsonArray)?.mapNotNull(::songFromJson).orEmpty()
                ResolverPlaylist(id = id, name = name, songs = songs)
            }.toMutableList()
        }.getOrElse { mutableListOf() }
    }

    private fun writeRawPlaylists(items: List<ResolverPlaylist>) {
        val payload = buildJsonArray {
            items.forEach { pl ->
                add(
                    buildJsonObject {
                        put("id", pl.id)
                        put("name", pl.name)
                        put(
                            "songs",
                            buildJsonArray {
                                pl.songs.forEach { add(songToJson(it)) }
                            },
                        )
                    },
                )
            }
        }
        prefs.edit().putString("playlists_json", json.encodeToString(payload)).apply()
    }

    fun getPlaylists(): List<ResolverPlaylist> = readRawPlaylists()

    fun createPlaylist(name: String): ResolverPlaylist? {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return null
        val list = readRawPlaylists()
        val created = ResolverPlaylist(
            id = "pl_${System.currentTimeMillis()}",
            name = trimmed,
            songs = emptyList(),
        )
        list.add(0, created)
        writeRawPlaylists(list)
        return created
    }

    fun addSongToPlaylist(playlistId: String, song: Song): Boolean {
        val list = readRawPlaylists()
        val idx = list.indexOfFirst { it.id == playlistId }
        if (idx < 0) return false
        val target = list[idx]
        if (target.songs.any { it.id == song.id }) return true
        list[idx] = target.copy(songs = target.songs + song)
        writeRawPlaylists(list)
        return true
    }

    fun removeSongFromPlaylist(playlistId: String, songId: String): Boolean {
        val list = readRawPlaylists()
        val idx = list.indexOfFirst { it.id == playlistId }
        if (idx < 0) return false
        val target = list[idx]
        list[idx] = target.copy(songs = target.songs.filterNot { it.id == songId })
        writeRawPlaylists(list)
        return true
    }

    fun renamePlaylist(playlistId: String, newName: String): Boolean {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return false
        val list = readRawPlaylists()
        val idx = list.indexOfFirst { it.id == playlistId }
        if (idx < 0) return false
        list[idx] = list[idx].copy(name = trimmed)
        writeRawPlaylists(list)
        return true
    }

    fun deletePlaylist(playlistId: String): Boolean {
        val list = readRawPlaylists()
        val removed = list.removeAll { it.id == playlistId }
        if (removed) writeRawPlaylists(list)
        return removed
    }
}
