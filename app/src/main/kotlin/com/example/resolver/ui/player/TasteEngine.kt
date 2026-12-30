
package com.example.resolver.player

import android.content.Context
import kotlin.random.Random

data class MadeForYouMix(
    val id: String,
    val title: String,
    val subtitle: String,
    val query: String,
    val tag: String,
    val accentHex: Long,
    val previewArtworks: List<String> = emptyList()
)

data class TasteSnapshot(
    val dominantLanguage: String,
    val topGenres: List<String>,
    val topArtists: List<String>,
    val mixes: List<MadeForYouMix>,
    val freshQueries: List<String>
)

class TasteEngine(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("resolver_taste_v3", Context.MODE_PRIVATE)

    /*
     * One persistent random seed per installation.
     * Different installations get different discovery experiences.
     */
    private val personalSeed: Long = run {
        val saved = prefs.getLong("personal_seed", 0L)

        if (saved != 0L) {
            saved
        } else {
            val generated = Random.nextLong(1L, Long.MAX_VALUE)

            prefs.edit()
                .putLong("personal_seed", generated)
                .apply()

            generated
        }
    }

    private val sinhalaQueries = listOf(
        "Sinhala acoustic songs",
        "Sinhala romantic songs",
        "Sinhala old hits",
        "Sinhala sad songs",
        "Sinhala chill songs",
        "Sinhala unplugged songs",
        "Sinhala pop songs",
        "Sinhala love songs",
        "Sinhala melody songs",
        "Sinhala soft music"
    )

    private val englishQueries = listOf(
        "English chill songs",
        "English pop hits",
        "English acoustic songs",
        "English sad songs",
        "English romantic songs",
        "English alternative music",
        "English R&B songs",
        "English soft rock",
        "English indie songs",
        "English relaxing music"
    )

    private val tamilQueries = listOf(
        "Tamil melody songs",
        "Tamil romantic songs",
        "Tamil chill songs",
        "Tamil sad songs",
        "Tamil acoustic songs",
        "Tamil hits"
    )

    private val accents = listOf(
        0xFFFFC66D,
        0xFF9B8CFF,
        0xFF5BC8B7,
        0xFFFF7F9C,
        0xFF69A9FF,
        0xFFC5A6FF
    )

    /*
     * This method is deliberately read-only.
     * It does not record plays or modify listening history.
     */
    fun buildSnapshot(
        history: List<Song>,
        discoveryPool: List<Song> = emptyList()
    ): TasteSnapshot {

        val uniqueHistory = history
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }
            .take(100)

        val allSongs = (uniqueHistory + discoveryPool)
            .filter { it.id.isNotBlank() }
            .distinctBy { it.id }

        val language = detectDominantLanguage(uniqueHistory)

        val random = Random(
            personalSeed xor
                uniqueHistory.size.toLong().shl(8) xor
                uniqueHistory.take(5).sumOf {
                    it.id.hashCode().toLong()
                }
        )

        val queryPool = when (language) {
            "Sinhala" -> sinhalaQueries
            "Tamil" -> tamilQueries
            else -> englishQueries
        }

        val shuffledQueries = queryPool
            .shuffled(random)
            .take(6)

        val previewPool = allSongs
            .mapNotNull { it.artworkUrl }
            .filter { it.isNotBlank() }
            .distinct()
        
        val mixes = listOf(
            MadeForYouMix(
                id = "personal_${personalSeed}_1",
                title = "Made For You",
                subtitle = "$language • Personal selection • Single tracks",
                query = shuffledQueries[0],
                tag = "PERSONAL MIX",
                accentHex = accents[0],
                previewArtworks = previewPool.take(4)
            ),
            MadeForYouMix(
                id = "discovery_${personalSeed}_2",
                title = "Your Discovery",
                subtitle = "Fresh sounds picked for your taste",
                query = shuffledQueries[1],
                tag = "DISCOVER",
                accentHex = accents[1],
                previewArtworks = previewPool.drop(1).take(4)
            ),
            MadeForYouMix(
                id = "mood_${personalSeed}_3",
                title = "Midnight Mood",
                subtitle = "Relaxed sounds for your moment",
                query = if (language == "Sinhala") {
                    "Sinhala chill acoustic songs"
                } else {
                    "$language chill acoustic songs"
                },
                tag = "MOOD MIX",
                accentHex = accents[2],
                previewArtworks = previewPool.drop(2).take(4)
            ),
            MadeForYouMix(
                id = "favorites_${personalSeed}_4",
                title = "Your Sound",
                subtitle = "Music inspired by your listening",
                query = shuffledQueries[2],
                tag = "YOUR TASTE",
                accentHex = accents[3],
                previewArtworks = previewPool.drop(3).take(4)
            )
        )

        return TasteSnapshot(
            dominantLanguage = language,
            topGenres = emptyList(),
            topArtists = uniqueHistory
                .map { it.artistLine }
                .filter { it.isNotBlank() }
                .distinct()
                .take(5),
            mixes = mixes,
            freshQueries = shuffledQueries
        )
    }

    private fun detectDominantLanguage(
        history: List<Song>
    ): String {

        if (history.isEmpty()) {
            return when (
                Random(personalSeed).nextInt(3)
            ) {
                0 -> "Sinhala"
                1 -> "English"
                else -> "Tamil"
            }
        }

        var sinhala = 0
        var tamil = 0
        var english = 0

        history.forEach { song ->
            val text = "${song.title} ${song.artistLine}"

            when {
                text.any { it in '\u0D80'..'\u0DFF' } -> sinhala++
                text.any { it in '\u0B80'..'\u0BFF' } -> tamil++
                else -> english++
            }
        }

        return when {
            sinhala >= tamil && sinhala >= english -> "Sinhala"
            tamil >= english -> "Tamil"
            else -> "English"
        }
    }
}
