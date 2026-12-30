package com.example.resolver.data.innertube

import com.example.resolver.data.innertube.model.AlbumItem
import com.example.resolver.data.innertube.model.AlbumRef
import com.example.resolver.data.innertube.model.ArtistItem
import com.example.resolver.data.innertube.model.ArtistRef
import com.example.resolver.data.innertube.model.MusicItem
import com.example.resolver.data.innertube.model.PlaylistItem
import com.example.resolver.data.innertube.model.Shelf
import com.example.resolver.data.innertube.model.Song
import kotlinx.serialization.json.JsonElement

internal object Parse {
    private val DURATION = Regex("""^\d{1,2}(:\d{2}){1,2}$""")
    private val TYPE_LABELS = setOf(
        "Song", "Video", "Episode", "Album", "Single", "EP",
        "Playlist", "Artist", "Profile", "Podcast"
    )
    private const val DOT = " • "

    fun thumbnail(thumbnails: JsonElement?, size: Int = 544): String? {
        val url = thumbnails?.arr?.lastOrNull()?.at("url")?.str ?: return null
        return upscale(url, size)
    }

    fun upscale(url: String, size: Int = 544): String = when {
        url.contains("googleusercontent.com") || url.contains("ggpht.com") ->
            url.replace(Regex("""=w\d+-h\d+.*$"""), "=w$size-h$size-l90-rj")
        url.contains("i.ytimg.com") ->
            Regex("""/vi(?:_webp)?/([^/]+)/""").find(url)?.groupValues?.get(1)
                ?.let { "https://i.ytimg.com/vi/$it/hq720.jpg" } ?: url.substringBefore("?")
        else -> url
    }

    fun artistsOrFromTitle(title: String, artists: List<ArtistRef>): List<ArtistRef> {
        val meaningful = artists.filter { a -> a.name.count { it.isLetterOrDigit() } >= 2 }
        if (meaningful.isNotEmpty()) return artists
        val named = TITLE_ARTIST.find(title)?.groupValues?.get(1)?.trim()
            ?.takeIf { it.count { c -> c.isLetterOrDigit() } >= 2 && it.length <= 60 }
            ?: return artists
        return named.split(Regex("""\s*(?:,|&|\bx\b|\bfeat\.|\bft\.)\s*""", RegexOption.IGNORE_CASE))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { ArtistRef(it) }
    }

    private val TITLE_ARTIST = Regex("""^\s*(.+?)\s+[-–—~|]\s+\S""")

    fun durationMs(text: String?): Long? {
        if (text == null || !DURATION.matches(text)) return null
        return text.split(':').fold(0L) { total, part -> total * 60 + part.toLong() } * 1000
    }

    private fun browseId(node: JsonElement?): String? =
        node?.at("navigationEndpoint", "browseEndpoint", "browseId")?.str

    private fun groups(runs: JsonElement?): List<List<JsonElement>> {
        val out: MutableList<MutableList<JsonElement>> = mutableListOf(mutableListOf())
        for (run in runs?.arr.orEmpty()) {
            if (run.at("text")?.str == DOT) {
                out.add(mutableListOf())
            } else {
                out.last().add(run)
            }
        }
        return out.filter { it.isNotEmpty() }
    }

    private fun groupText(group: List<JsonElement>) =
        group.joinToString("") { it.at("text")?.str.orEmpty() }

    private data class Byline(
        val artists: List<ArtistRef>,
        val album: AlbumRef?,
        val durationMs: Long?,
        val year: String?
    )

    private fun byline(runs: JsonElement?): Byline {
        var artists = emptyList<ArtistRef>()
        var album: AlbumRef? = null
        var duration: Long? = null
        var year: String? = null
        val rest = mutableListOf<List<JsonElement>>()
        for (group in groups(runs)) {
            val text = groupText(group).trim()
            val ids = group.mapNotNull { browseId(it) }
            when {
                ids.any { it.startsWith("UC") } -> artists = group.mapNotNull { run ->
                    val name = run.at("text")?.str?.trim()
                    if (name.isNullOrEmpty() || name == "&" || name == ",") null
                    else ArtistRef(name, browseId(run))
                }
                ids.any { it.startsWith("MPREb") } ->
                    album = AlbumRef(text, ids.first { it.startsWith("MPREb") })
                DURATION.matches(text) -> duration = durationMs(text)
                text.matches(Regex("""^\d{4}$""")) -> year = text
                text in TYPE_LABELS -> Unit
                text.endsWith(" views") || text.endsWith(" plays") -> Unit
                else -> rest += group
            }
        }
        if (artists.isEmpty()) {
            rest.firstOrNull()?.let { group ->
                artists = groupText(group).split(", ", " & ")
                    .map { ArtistRef(it.trim()) }
                    .filter { it.name.isNotEmpty() }
            }
        }
        return Byline(artists, album, duration, year)
    }

    private fun pageType(node: JsonElement?): String? = node?.at(
        "navigationEndpoint", "browseEndpoint", "browseEndpointContextSupportedConfigs",
        "browseEndpointContextMusicConfig", "pageType"
    )?.str

    private fun itemForBrowse(
        id: String,
        title: String,
        subtitleRuns: JsonElement?,
        thumb: String?,
        pageType: String?
    ): MusicItem? {
        val subtitle = subtitleRuns?.text
        return when {
            id.startsWith("MPREb") || pageType == "MUSIC_PAGE_TYPE_ALBUM" -> {
                val line = byline(subtitleRuns)
                AlbumItem(
                    id = id,
                    title = title,
                    artists = line.artists,
                    year = line.year,
                    thumbnail = thumb,
                    isSingle = subtitle?.startsWith("Single") == true
                )
            }
            id.startsWith("UC") || pageType == "MUSIC_PAGE_TYPE_ARTIST" || pageType == "MUSIC_PAGE_TYPE_USER_CHANNEL" ->
                ArtistItem(id, title, subtitle, thumb)
            id.startsWith("VL") || pageType == "MUSIC_PAGE_TYPE_PLAYLIST" ->
                PlaylistItem(id.removePrefix("VL"), title, subtitle, thumb)
            else -> null
        }
    }

    fun responsiveItem(node: JsonElement?): MusicItem? {
        val r = node?.at("musicResponsiveListItemRenderer") ?: return null
        val flex = r.at("flexColumns")?.arr ?: return null
        val col0 = flex.getOrNull(0)?.at("musicResponsiveListItemFlexColumnRenderer", "text")
        val title = col0?.text ?: return null
        val runs1 = flex.getOrNull(1)?.at("musicResponsiveListItemFlexColumnRenderer", "text", "runs")
        val rest = flex.drop(2).map {
            byline(it.at("musicResponsiveListItemFlexColumnRenderer", "text", "runs"))
        }
        val thumb = thumbnail(r.at("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails"))
        val videoId = r.at("playlistItemData", "videoId")?.str
            ?: col0?.at("runs", 0, "navigationEndpoint", "watchEndpoint", "videoId")?.str
            ?: r.at(
                "overlay", "musicItemThumbnailOverlayRenderer", "content",
                "musicPlayButtonRenderer", "playNavigationEndpoint", "watchEndpoint", "videoId"
            )?.str
        if (videoId != null) {
            val line = byline(runs1)
            val fixed = r.at("fixedColumns", 0, "musicResponsiveListItemFixedColumnRenderer", "text")?.text
            val videoType = col0?.at(
                "runs", 0, "navigationEndpoint", "watchEndpoint",
                "watchEndpointMusicSupportedConfigs", "watchEndpointMusicConfig", "musicVideoType"
            )?.str
            return Song(
                id = videoId,
                title = title,
                artists = artistsOrFromTitle(title, line.artists),
                album = line.album ?: rest.firstNotNullOfOrNull { it.album },
                durationMs = line.durationMs ?: rest.firstNotNullOfOrNull { it.durationMs } ?: durationMs(fixed),
                thumbnail = thumb,
                isVideo = videoType != null && videoType != "MUSIC_VIDEO_TYPE_ATV",
                explicit = r.find("badges")?.toString()?.contains("MUSIC_EXPLICIT_BADGE") == true
            )
        }
        val id = browseId(r) ?: return null
        return itemForBrowse(id, title, runs1, thumb, pageType(r))
    }

    fun twoRowItem(node: JsonElement?): MusicItem? {
        val r = node?.at("musicTwoRowItemRenderer") ?: return null
        val title = r.at("title")?.text ?: return null
        val subtitle = r.at("subtitle", "runs")
        val thumb = thumbnail(r.at("thumbnailRenderer", "musicThumbnailRenderer", "thumbnail", "thumbnails"))
        val videoId = r.at("navigationEndpoint", "watchEndpoint", "videoId")?.str
        if (videoId != null) {
            val line = byline(subtitle)
            val videoType = r.at(
                "navigationEndpoint", "watchEndpoint", "watchEndpointMusicSupportedConfigs",
                "watchEndpointMusicConfig", "musicVideoType"
            )?.str
            return Song(
                id = videoId,
                title = title,
                artists = artistsOrFromTitle(title, line.artists),
                album = line.album,
                durationMs = line.durationMs,
                thumbnail = thumb,
                isVideo = videoType != null && videoType != "MUSIC_VIDEO_TYPE_ATV"
            )
        }
        val id = browseId(r) ?: return null
        return itemForBrowse(id, title, subtitle, thumb, pageType(r))
    }

    fun queueItem(node: JsonElement?): Song? {
        val r = node?.at("playlistPanelVideoRenderer")
            ?: node?.at("playlistPanelVideoWrapperRenderer", "primaryRenderer", "playlistPanelVideoRenderer")
            ?: return null
        val id = r.at("videoId")?.str ?: return null
        val line = byline(r.at("longBylineText", "runs"))
        val title = r.at("title")?.text ?: return null
        return Song(
            id = id,
            title = title,
            artists = artistsOrFromTitle(title, line.artists),
            album = line.album,
            durationMs = durationMs(r.at("lengthText")?.text),
            thumbnail = thumbnail(r.at("thumbnail", "thumbnails"))
        )
    }

    fun item(node: JsonElement?): MusicItem? = responsiveItem(node) ?: twoRowItem(node)

    fun shelf(node: JsonElement?): Shelf? {
        node?.at("musicCarouselShelfRenderer")?.let { s ->
            val header = s.at("header", "musicCarouselShelfBasicHeaderRenderer")
            val title = header?.at("title")?.text ?: return null
            val items = s.at("contents")?.arr.orEmpty().mapNotNull { item(it) }
            return if (items.isEmpty()) null else Shelf(title, items, header.at("strapline")?.text)
        }
        node?.at("musicShelfRenderer")?.let { s ->
            val items = s.at("contents")?.arr.orEmpty().mapNotNull { item(it) }
            return if (items.isEmpty()) null else Shelf(s.at("title")?.text.orEmpty(), items)
        }
        node?.at("gridRenderer")?.let { s ->
            val items = s.at("items")?.arr.orEmpty().mapNotNull { item(it) }
            val title = s.at("header", "gridHeaderRenderer", "title")?.text.orEmpty()
            return if (items.isEmpty()) null else Shelf(title, items)
        }
        return null
    }

    fun cardShelfItem(node: JsonElement?): MusicItem? {
        val r = node?.at("musicCardShelfRenderer") ?: return null
        val titleRun = r.at("title", "runs", 0)
        val title = titleRun?.at("text")?.str ?: return null
        val thumb = thumbnail(r.at("thumbnail", "musicThumbnailRenderer", "thumbnail", "thumbnails"))
        val videoId = titleRun.at("navigationEndpoint", "watchEndpoint", "videoId")?.str
        if (videoId != null) {
            val line = byline(r.at("subtitle", "runs"))
            return Song(videoId, title, artistsOrFromTitle(title, line.artists), line.album, line.durationMs, thumb)
        }
        val id = titleRun.at("navigationEndpoint", "browseEndpoint", "browseId")?.str ?: return null
        return itemForBrowse(id, title, r.at("subtitle", "runs"), thumb, pageType(titleRun))
    }

    fun continuationToken(node: JsonElement?): String? =
        node?.at("continuations", 0, "nextContinuationData", "continuation")?.str
            ?: node?.at("contents")?.arr?.lastOrNull()
                ?.at("continuationItemRenderer", "continuationEndpoint", "continuationCommand", "token")?.str
}
