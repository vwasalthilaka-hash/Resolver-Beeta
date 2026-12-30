
package com.example.resolver.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.resolver.player.OfflineDownloadManager
import com.example.resolver.player.ResolverController
import com.example.resolver.player.Song
import com.example.resolver.ui.components.TrackRow
import com.example.resolver.ui.components.GlassTrackMenuSheet
import kotlinx.coroutines.delay

private val SearchBg = Color(0xFF07090F)
private val SearchSurface = Color(0xFF111722)
private val SearchBorder = Color(0xFF293545)
private val SearchAccent = Color(0xFF65DFFF)
private val SearchText = Color(0xFFF6F8FC)
private val SearchMuted = Color(0xFF8995A8)

private val SearchSuggestions = listOf(
    "Sinhala New Songs",
    "Yohani",
    "Dhanith Sri",
    "BNS",
    "Sanuka",
    "English Pop",
    "Tamil Melodies",
    "Romantic Songs"
)

private val blockedTrackTerms = listOf(
    "cover version",
    "cover song",
    "covered by",
    "karaoke",
    "remix",
    "re-mix",
    "slowed",
    "speed up",
    "sped up",
    "nightcore",
    "8d audio",
    "8d music",
    "bass boosted",
    "instrumental version",
    "instrumental only",
    "full album",
    "full playlist",
    "nonstop mix",
    "non stop mix",
    "mega mix",
    "mashup",
    "medley",
    "reaction video",
    "tutorial",
    "fan made",
    "fanmade",
    "tribute version",
    "acoustic cover",
    "lofi remix",
    "lo-fi remix"
)

private fun isOriginalTrackCandidate(
    title: String,
    artist: String
): Boolean {
    val value = "$title $artist"
        .lowercase()
        .replace("_", " ")
        .replace("-", " ")
        .replace(Regex("\\s+"), " ")
        .trim()

    return blockedTrackTerms.none { term ->
        value.contains(term)
    }
}

@Composable
fun SearchScreen(
    controller: ResolverController,
    query: String,
    onQueryChange: (String) -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current

    var hasSearched by remember {
        mutableStateOf(false)
    }

    var menuSong by remember {
        mutableStateOf<Song?>(null)
    }

    // SEARCH SUGGESTIONS / LIVE SEARCH

    LaunchedEffect(query) {
        val clean = query.trim()

        if (clean.length >= 2) {
            delay(420L)
            hasSearched = true
            controller.search(clean)
        } else {
            hasSearched = false
        }
    }

    // FILTERED RESULTS

    val results = controller.searchResults
        .distinctBy { it.id }
        .filter { song ->
            isOriginalTrackCandidate(
                song.title,
                song.artistLine
            )
        }

    val recent = controller.recentQueries
        .distinct()
        .take(8)

    // MAIN SCREEN

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SearchBg)
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 23.dp,
                bottom = 175.dp
            ),
            verticalArrangement = Arrangement.spacedBy(19.dp)
        ) {

            // HEADER

            item {
                Column(
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "DISCOVER SOMETHING NEW",
                        color = SearchAccent,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp
                    )

                    Text(
                        "Search",
                        color = SearchText,
                        fontSize = 35.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-1.2).sp
                    )

                    Text(
                        "Find the music that feels like you.",
                        color = SearchMuted,
                        fontSize = 12.sp
                    )
                }
            }

            // SEARCH FIELD

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(19.dp),
                    placeholder = {
                        Text(
                            "Songs, artists...",
                            color = SearchMuted,
                            fontSize = 13.sp
                        )
                    },
                    leadingIcon = {
                        Text(
                            "⌕",
                            color = SearchAccent,
                            fontSize = 27.sp
                        )
                    },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    onQueryChange("")
                                    hasSearched = false
                                    keyboard?.hide()
                                }
                            ) {
                                Text(
                                    "Clear",
                                    color = SearchAccent
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(
                        imeAction = ImeAction.Search
                    ),
                    keyboardActions = KeyboardActions(
                        onSearch = {
                            if (query.isNotBlank()) {
                                hasSearched = true
                                controller.search(query.trim())
                                keyboard?.hide()
                            }
                        }
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = SearchText,
                        unfocusedTextColor = SearchText,
                        cursorColor = SearchAccent,
                        focusedBorderColor = SearchAccent,
                        unfocusedBorderColor = SearchBorder,
                        focusedContainerColor = SearchSurface,
                        unfocusedContainerColor = SearchSurface,
                        disabledContainerColor = SearchSurface,
                        errorContainerColor = SearchSurface,
                        focusedLeadingIconColor = SearchAccent,
                        unfocusedLeadingIconColor = SearchMuted,
                        focusedTrailingIconColor = SearchAccent,
                        unfocusedTrailingIconColor = SearchMuted
                    )
                )
            }

            // RECENT SEARCHES

            if (query.isBlank() && recent.isNotEmpty()) {
                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(11.dp)
                    ) {
                        SearchSectionTitle("RECENT SEARCHES")

                        recent.forEach { recentQuery ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SearchSurface)
                                    .clickable {
                                        onQueryChange(recentQuery)
                                        hasSearched = true
                                    }
                                    .padding(
                                        horizontal = 14.dp,
                                        vertical = 12.dp
                                    ),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "↻",
                                    color = SearchAccent,
                                    fontSize = 18.sp
                                )

                                Spacer(Modifier.width(12.dp))

                                Text(
                                    recentQuery,
                                    color = SearchText,
                                    fontSize = 12.sp
                                )
                            }
                        }
                    }
                }
            }

            // SUGGESTIONS

            if (query.isBlank()) {
                item {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(13.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SearchSectionTitle("SUGGESTED SEARCHES")

                            Text(
                                "EXPLORE",
                                color = SearchAccent,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp
                            )
                        }

                        SearchSuggestions.chunked(2).forEach { line ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                line.forEach { suggestion ->
                                    Surface(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable {
                                                onQueryChange(suggestion)
                                                hasSearched = true
                                            },
                                        shape = RoundedCornerShape(14.dp),
                                        color = SearchSurface,
                                        border = BorderStroke(
                                            1.dp,
                                            SearchBorder
                                        )
                                    ) {
                                        Text(
                                            suggestion,
                                            modifier = Modifier.padding(13.dp),
                                            color = SearchText,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }

                                if (line.size == 1) {
                                    Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // RESULTS HEADER

            if (query.isNotBlank()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                "MATCHING TRACKS",
                                color = SearchText,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                "Original track candidates",
                                color = SearchMuted,
                                fontSize = 10.sp
                            )
                        }

                        if (controller.isLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = SearchAccent,
                                strokeWidth = 2.dp
                            )
                        }
                    }
                }
            }

            // SONG RESULTS

            if (query.length >= 2 && results.isNotEmpty()) {
                items(
                    items = results,
                    key = { it.id }
                ) { song ->

                    TrackRow(
                        song = song,
                        isActive =
                            controller.currentSong?.id == song.id,
                        onClick = {
                            keyboard?.hide()

                            controller.playSong(
                                song,
                                playlist = results
                            )
                        },
                        onMoreClick = {
                            // Open full track menu.
                            menuSong = song
                        }
                    )
                }
            }

            // LOADING

            if (controller.isLoading && results.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 15.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(
                            color = SearchAccent,
                            strokeWidth = 2.dp
                        )

                        Text(
                            "Finding your music...",
                            color = SearchMuted,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // EMPTY RESULTS

            if (
                query.length >= 2 &&
                !controller.isLoading &&
                hasSearched &&
                results.isEmpty()
            ) {
                item {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(22.dp),
                        color = SearchSurface,
                        border = BorderStroke(1.dp, SearchBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            verticalArrangement = Arrangement.spacedBy(9.dp)
                        ) {
                            Text(
                                "No matching tracks",
                                color = SearchText,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )

                            Text(
                                "Try another song title or artist name. Covers and alternate versions are filtered out.",
                                color = SearchMuted,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            item {
                Spacer(Modifier.height(10.dp))
            }
        }
    }

    // TRACK MENU SHEET

    menuSong?.let { song ->
        GlassTrackMenuSheet(
            song = song,
            controller = controller,
            downloadProgress =
                OfflineDownloadManager.progressMap[song.id],
            onDismiss = {
                menuSong = null
            }
        )
    }
}

@Composable
private fun SearchSectionTitle(
    title: String
) {
    Text(
        title,
        color = SearchText,
        fontSize = 13.sp,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.8.sp
    )
}
