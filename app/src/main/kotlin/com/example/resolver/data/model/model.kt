package com.example.resolver.data.innertube.model

sealed interface MusicItem {
    val id: String
    val title: String
    val thumbnail: String?
}

data class ArtistRef(val name: String, val id: String? = null)

data class AlbumRef(val title: String, val id: String)

data class Song(
    override val id: String,
    override val title: String,
    val artists: List<ArtistRef> = emptyList(),
    val album: AlbumRef? = null,
    val durationMs: Long? = null,
    override val thumbnail: String? = null,
    val isVideo: Boolean = false,
    val explicit: Boolean = false,
    val localUri: String? = null,
) : MusicItem {
    val artistLine: String get() = artists.joinToString(", ") { it.name }
    val isLocalFile: Boolean get() = id.startsWith(LOCAL_PREFIX)

    companion object {
        const val LOCAL_PREFIX = "local:"
    }
}

data class AlbumItem(
    override val id: String,
    override val title: String,
    val artists: List<ArtistRef> = emptyList(),
    val year: String? = null,
    override val thumbnail: String? = null,
    val isSingle: Boolean = false,
) : MusicItem {
    val artistLine: String get() = artists.joinToString(", ") { it.name }
}

data class ArtistItem(
    override val id: String,
    override val title: String,
    val subtitle: String? = null,
    override val thumbnail: String? = null,
) : MusicItem

data class PlaylistItem(
    override val id: String,
    override val title: String,
    val subtitle: String? = null,
    override val thumbnail: String? = null,
) : MusicItem

data class Shelf(
    val title: String,
    val items: List<MusicItem>,
    val subtitle: String? = null,
)

data class AlbumPage(
    val album: AlbumItem,
    val songs: List<Song>,
    val description: String? = null,
    val otherVersions: List<AlbumItem> = emptyList(),
)

data class ArtistPage(
    val artist: ArtistItem,
    val description: String? = null,
    val subscribers: String? = null,
    val shelves: List<Shelf> = emptyList(),
    val radioId: String? = null,
)

data class PlaylistPage(
    val playlist: PlaylistItem,
    val songs: List<Song>,
    val author: String? = null,
    val count: String? = null,
)

data class SearchPage(
    val top: MusicItem? = null,
    val shelves: List<Shelf> = emptyList(),
)

data class NextPage(
    val songs: List<Song>,
    val lyricsBrowseId: String? = null,
    val relatedBrowseId: String? = null,
    val tuners: List<Tuner> = emptyList(),
)

data class Tuner(val label: String, val playlistId: String, val params: String?)

data class Suggestions(val texts: List<String> = emptyList(), val items: List<MusicItem> = emptyList())

enum class SearchFilter(val params: String?) {
    All(null),
    Songs("EgWKAQIIAWoMEA4QChADEAQQCRAF"),
    Videos("EgWKAQIQAWoMEA4QChADEAQQCRAF"),
    Albums("EgWKAQIYAWoMEA4QChADEAQQCRAF"),
    Artists("EgWKAQIgAWoMEA4QChADEAQQCRAF"),
    Playlists("EgeKAQQoAEABagwQDhAKEAMQBBAJEAU="),
}

data class Category(val title: String, val browseId: String, val params: String?, val color: Long? = null)

data class ExplorePage(val shortcuts: List<Category>, val moods: List<Category>, val shelves: List<Shelf>)
