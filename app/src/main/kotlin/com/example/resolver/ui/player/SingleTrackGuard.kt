
package com.example.resolver.player

enum class SourceMode {
    YT_MUSIC_ONLY,
    YOUTUBE_STRICT
}

object SingleTrackGuard {

    @Volatile
    var activeSourceMode: SourceMode = SourceMode.YOUTUBE_STRICT

    private val blockedWords = listOf(
        "podcast", "podcasts",
        "episode", "episodes",
        "interview", "talk show",
        "radio show", "news update",
        "full album", "album compilation",
        "playlist", "mixtape", "compilation",
        "megamix", "dj mix", "continuous mix",
        "nonstop", "non-stop",
        "hour mix", "full movie",
        "documentary", "audiobook",
        "audio book", "live stream",
        "livestream", "reaction", "commentary"
    )

    fun cleanQuery(
        query: String,
        mode: SourceMode = activeSourceMode
    ): String {
        return query
            .replace(
                Regex(
                    "(?i)\\b(full album|playlist|mixtape|podcast|episode)\\b"
                ),
                " "
            )
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun isAllowed(
        song: Song,
        mode: SourceMode = activeSourceMode
    ): Boolean {
        val title = song.title.trim()
        val artist = song.artistLine.trim()

        if (title.length < 2) return false

        val combined = "$title $artist".lowercase()

        if (blockedWords.any { combined.contains(it) }) {
            return false
        }

        if (Regex(
                "(?i)\\b(episode|podcast|interview|audiobook|documentary)\\b"
            ).containsMatchIn(title)
        ) {
            return false
        }

        return true
    }

    fun sanitizeList(
        results: List<Song>,
        mode: SourceMode = activeSourceMode
    ): List<Song> {
        val seenIds = HashSet<String>()
        val seenTitles = HashSet<String>()

        return results.filter { song ->
            if (!isAllowed(song, mode)) {
                return@filter false
            }

            val id = song.id.trim().lowercase()
            val titleArtist =
                "${song.title.trim()}_${song.artistLine.trim()}"
                    .lowercase()

            if (id.isNotBlank() && !seenIds.add(id)) {
                return@filter false
            }

            if (!seenTitles.add(titleArtist)) {
                return@filter false
            }

            true
        }
    }
}

