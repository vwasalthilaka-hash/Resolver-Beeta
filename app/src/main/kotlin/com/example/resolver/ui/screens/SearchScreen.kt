package com.example.resolver.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.QueuePlayNext
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.example.resolver.LocalResolverDarkMode
import com.example.resolver.player.OfflineDownloadManager
import com.example.resolver.player.ResolverController
import com.example.resolver.player.Song
import com.example.resolver.ui.components.CoverArt
import kotlinx.coroutines.delay

private val SearchSurface = Color(0xFF111722)
private val SearchElevated = Color(0xFF161F2E)
private val SearchBorder = Color(0xFF293545)
private val SearchAccent = Color(0xFF65DFFF)
private val SearchText = Color(0xFFF6F8FC)
private val SearchMuted = Color(0xFF8995A8)

private val SuggestionPool = listOf(
    "Sinhala New Songs", "Yohani", "Dhanith Sri", "BNS", "Sanuka",
    "Kasun Kalhara", "Nadeemal Perera", "Umaria", "English Pop",
    "Tamil Melodies", "Romantic Songs", "Late Night Chill", "Indie Acoustic", "Cinema Scores"
)

private val blockedTrackTerms = listOf(
    "cover version", "cover song", "covered by", "karaoke", "remix", "re-mix",
    "slowed", "speed up", "sped up", "nightcore", "8d audio", "8d music",
    "bass boosted", "instrumental version", "instrumental only", "full album",
    "full playlist", "nonstop mix", "non stop mix", "mega mix", "mashup",
    "medley", "reaction video", "tutorial", "fan made", "fanmade",
    "tribute version", "acoustic cover", "lofi remix", "lo-fi remix"
)

private fun isOriginalTrackCandidate(title: String, artist: String): Boolean {
    val value = "$title $artist".lowercase().replace("_", " ").replace("-", " ").replace(Regex("\\s+"), " ").trim()
    return blockedTrackTerms.none { value.contains(it) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    controller: ResolverController,
    query: String,
    onQueryChange: (String) -> Unit,
    onNavigateHome: () -> Unit,
    autoExpandOnEnter: Boolean = false
) {
    val darkTheme = LocalResolverDarkMode.current
    val screenBg = if (darkTheme) Color.Transparent else Color(0xFFF3F5F8)
    val dockBg = if (darkTheme) Color(0xFF07090F) else Color(0xFFF3F5F8)

    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    val density = LocalDensity.current

    var isExpanded by rememberSaveable { mutableStateOf(autoExpandOnEnter) }
    var hasSearched by remember { mutableStateOf(false) }
    var openMenuSongId by remember { mutableStateOf<String?>(null) }

    val isImeVisible = WindowInsets.isImeVisible
    val imeHeightDp = with(density) { WindowInsets.ime.getBottom(this).toDp() }

    LaunchedEffect(isImeVisible) {
        if (!isImeVisible && query.isBlank()) {
            isExpanded = false
        }
    }

    var refreshTick by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(query.isBlank()) {
        if (query.isBlank()) {
            refreshTick++
            while (true) {
                delay(25_000L)
                refreshTick++
            }
        }
    }

    var historyClearedLocally by remember { mutableStateOf(false) }
    val recent = remember(controller.recentQueries, historyClearedLocally) {
        if (historyClearedLocally) emptyList()
        else controller.recentQueries.map { it.trim() }.filter { it.length >= 3 }.distinct().take(5)
    }

    val activeSuggestions = remember(refreshTick, query, recent) {
        val clean = query.trim().lowercase()
        val recentLower = recent.map { it.lowercase() }.toSet()
        if (clean.length >= 2) {
            SuggestionPool.filter { it.lowercase().contains(clean) && it.lowercase() != clean }.take(4)
        } else {
            SuggestionPool.filterNot { it.lowercase() in recentLower }.shuffled().take(6)
        }
    }

    LaunchedEffect(query) {
        val clean = query.trim()
        if (clean.length >= 2) {
            historyClearedLocally = false
            delay(380L)
            hasSearched = true
            controller.search(clean)
        } else {
            hasSearched = false
        }
    }

    val results = controller.searchResults.distinctBy { it.id }.filter { isOriginalTrackCandidate(it.title, it.artistLine) }
    val likedSet = controller.likedIds.toSet()
    val expanded = isExpanded || query.isNotEmpty() || isImeVisible

    val barHeight by animateDpAsState(targetValue = if (expanded) 56.dp else 48.dp, animationSpec = tween(180, easing = FastOutSlowInEasing), label = "searchBarHeight")
    val barCorner by animateDpAsState(targetValue = if (expanded) 20.dp else 999.dp, animationSpec = tween(180, easing = FastOutSlowInEasing), label = "searchBarCorner")
    val dockClearance = 104.dp + imeHeightDp

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(screenBg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
                if (query.isBlank()) {
                    isExpanded = false
                    keyboard?.hide()
                }
            }
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 18.dp, bottom = dockClearance),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text("DISCOVER SOMETHING NEW", color = SearchAccent, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
                    Text("Search", color = if (darkTheme) SearchText else Color(0xFF181B22), fontSize = 34.sp, fontWeight = FontWeight.Black, letterSpacing = (-1.2).sp)
                    Text("Tap Search below to expand. Tap Home to return.", color = SearchMuted, fontSize = 12.sp)
                }
            }

            if (query.trim().length >= 2 && activeSuggestions.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SearchSectionTitle("QUICK MATCHES")
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            activeSuggestions.take(2).forEach { chip ->
                                Surface(
                                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(999.dp)).clickable {
                                        onQueryChange(chip); hasSearched = true; controller.search(chip); keyboard?.hide(); isExpanded = false
                                    },
                                    shape = RoundedCornerShape(999.dp),
                                    color = SearchElevated,
                                    border = BorderStroke(1.dp, SearchBorder)
                                ) {
                                    Text(text = chip, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp), color = SearchText, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }

            if (query.isBlank() && recent.isNotEmpty()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SearchSectionTitle("RECENT SEARCHES")
                            Text(
                                text = "CLEAR ALL",
                                color = SearchAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { historyClearedLocally = true }.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                        Surface(shape = RoundedCornerShape(20.dp), color = SearchSurface, border = BorderStroke(1.dp, SearchBorder)) {
                            Column {
                                recent.forEachIndexed { index, recentQuery ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().clickable {
                                            onQueryChange(recentQuery); hasSearched = true; controller.search(recentQuery); keyboard?.hide(); isExpanded = false
                                        }.padding(horizontal = 14.dp, vertical = 12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("↻", color = SearchAccent, fontSize = 16.sp)
                                        Spacer(Modifier.width(12.dp))
                                        Text(text = recentQuery, color = SearchText, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                    }
                                    if (index < recent.lastIndex) HorizontalDivider(color = SearchBorder.copy(alpha = 0.5f), thickness = 0.6.dp)
                                }
                            }
                        }
                    }
                }
            }

            if (query.isBlank()) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            SearchSectionTitle("SUGGESTED FOR YOU")
                            Text(
                                text = "REFRESH",
                                color = SearchAccent,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { refreshTick++ }.padding(horizontal = 6.dp, vertical = 4.dp)
                            )
                        }
                        activeSuggestions.chunked(2).forEach { line ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                line.forEach { suggestion ->
                                    Surface(
                                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).clickable {
                                            onQueryChange(suggestion); hasSearched = true; controller.search(suggestion); keyboard?.hide(); isExpanded = false
                                        },
                                        shape = RoundedCornerShape(18.dp),
                                        color = SearchSurface,
                                        border = BorderStroke(1.dp, SearchBorder)
                                    ) {
                                        Text(text = suggestion, modifier = Modifier.padding(horizontal = 13.dp, vertical = 12.dp), color = SearchText, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                                if (line.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            if (query.isNotBlank()) {
                item {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text("MATCHING TRACKS", color = if (darkTheme) SearchText else Color(0xFF181B22), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text("Original track candidates", color = SearchMuted, fontSize = 10.sp)
                        }
                        if (controller.isLoading) CircularProgressIndicator(modifier = Modifier.size(20.dp), color = SearchAccent, strokeWidth = 2.dp)
                    }
                }
            }

            if (query.trim().length >= 2 && results.isNotEmpty()) {
                items(items = results, key = { it.id }) { song ->
                    val isLiked = song.id in likedSet
                    val progress = OfflineDownloadManager.progressMap[song.id]
                    val menuOpen = openMenuSongId == song.id

                    SearchResultRow(
                        song = song,
                        isActive = controller.currentSong?.id == song.id,
                        isLiked = isLiked,
                        downloadProgress = progress,
                        menuExpanded = menuOpen,
                        onMenuToggle = { openMenuSongId = if (menuOpen) null else song.id },
                        onDismissMenu = { openMenuSongId = null },
                        onClick = {
                            openMenuSongId = null
                            keyboard?.hide()
                            isExpanded = false
                            controller.playSong(song, playlist = results)
                        },
                        onLike = {
                            controller.toggleLike(song.id)
                            openMenuSongId = null
                        },
                        onPlayNext = {
                            controller.enqueueNext(song)
                            openMenuSongId = null
                        },
                        onAddToQueue = {
                            controller.enqueueEnd(song)
                            openMenuSongId = null
                        },
                        onDownload = {
                            OfflineDownloadManager.enqueue(song)
                            openMenuSongId = null
                        }
                    )
                }
            }

            if (controller.isLoading && results.isEmpty()) {
                item {
                    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CircularProgressIndicator(color = SearchAccent, strokeWidth = 2.dp)
                        Text("Finding your music...", color = SearchMuted, fontSize = 11.sp)
                    }
                }
            }

            if (query.trim().length >= 2 && !controller.isLoading && hasSearched && results.isEmpty()) {
                item {
                    Surface(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), color = SearchSurface, border = BorderStroke(1.dp, SearchBorder)) {
                        Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("No matching tracks", color = SearchText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text("Try another song title or artist name. Covers and alternate versions are filtered out.", color = SearchMuted, fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .zIndex(5f)
                .background(dockBg)
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = SearchSurface,
                border = BorderStroke(1.dp, SearchBorder),
                shadowElevation = 14.dp
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(48.dp).clip(CircleShape).clickable {
                            isExpanded = false; keyboard?.hide(); onNavigateHome()
                        },
                        shape = CircleShape,
                        color = SearchElevated,
                        border = BorderStroke(1.dp, SearchBorder)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(imageVector = Icons.Rounded.Home, contentDescription = "Home", tint = SearchAccent, modifier = Modifier.size(21.dp))
                        }
                    }

                    Surface(
                        modifier = Modifier.weight(1f).height(barHeight).clip(RoundedCornerShape(barCorner)).clickable {
                            isExpanded = true; focusRequester.requestFocus(); keyboard?.show()
                        },
                        shape = RoundedCornerShape(barCorner),
                        color = SearchElevated,
                        border = BorderStroke(width = if (expanded) 1.5.dp else 1.dp, color = if (expanded) SearchAccent else SearchBorder)
                    ) {
                        Row(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(imageVector = Icons.Rounded.Search, contentDescription = null, tint = SearchAccent, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(10.dp))
                            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                if (query.isEmpty()) {
                                    Text(
                                        text = if (expanded) "Search songs, artists..." else "Search tracks",
                                        color = SearchMuted,
                                        fontSize = if (expanded) 15.sp else 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = query,
                                    onValueChange = onQueryChange,
                                    singleLine = true,
                                    textStyle = TextStyle(color = SearchText, fontSize = if (expanded) 16.sp else 14.sp, fontWeight = FontWeight.Medium),
                                    cursorBrush = SolidColor(SearchAccent),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                    keyboardActions = KeyboardActions(onSearch = {
                                        if (query.isNotBlank()) {
                                            hasSearched = true; controller.search(query.trim()); keyboard?.hide(); isExpanded = false
                                        }
                                    }),
                                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).onFocusChanged { if (it.isFocused) isExpanded = true }
                                )
                            }
                            AnimatedVisibility(visible = query.isNotEmpty(), enter = fadeIn(), exit = fadeOut()) {
                                Text(
                                    text = "Clear",
                                    color = SearchAccent,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable {
                                        onQueryChange(""); hasSearched = false; isExpanded = false; keyboard?.hide()
                                    }.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    song: Song,
    isActive: Boolean,
    isLiked: Boolean,
    downloadProgress: Float?,
    menuExpanded: Boolean,
    onMenuToggle: () -> Unit,
    onDismissMenu: () -> Unit,
    onClick: () -> Unit,
    onLike: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownload: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = if (isActive) SearchElevated else SearchSurface,
        border = BorderStroke(1.dp, if (isActive) SearchAccent.copy(alpha = 0.55f) else SearchBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CoverArt(
                videoId = song.id,
                artworkUrl = song.artworkUrl,
                contentDescription = song.title,
                modifier = Modifier.size(48.dp),
                radius = 12.dp
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = song.title,
                    color = if (isActive) SearchAccent else SearchText,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = song.artistLine.ifBlank { "Resolver" },
                    color = SearchMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box {
                IconButton(
                    onClick = onMenuToggle,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = "More options",
                        tint = SearchMuted,
                        modifier = Modifier.size(20.dp)
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = onDismissMenu,
                    containerColor = Color(0xFF182030)
                ) {
                    DropdownMenuItem(
                        text = { Text(if (isLiked) "Unlike" else "Like", color = SearchText) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                contentDescription = null,
                                tint = if (isLiked) Color(0xFFFF6B8B) else SearchAccent
                            )
                        },
                        onClick = onLike
                    )
                    DropdownMenuItem(
                        text = { Text("Play Next", color = SearchText) },
                        leadingIcon = {
                            Icon(Icons.Rounded.QueuePlayNext, contentDescription = null, tint = SearchAccent)
                        },
                        onClick = onPlayNext
                    )
                    DropdownMenuItem(
                        text = { Text("Add to Queue", color = SearchText) },
                        leadingIcon = {
                            Icon(Icons.Rounded.PlaylistAdd, contentDescription = null, tint = SearchAccent)
                        },
                        onClick = onAddToQueue
                    )
                    DropdownMenuItem(
                        text = {
                            val label = when {
                                downloadProgress != null && downloadProgress in 0f..0.999f ->
                                    "Downloading ${(downloadProgress * 100f).toInt()}%"
                                downloadProgress != null && downloadProgress >= 1f ->
                                    "Downloaded"
                                else -> "Download Offline"
                            }
                            Text(label, color = SearchText)
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Download, contentDescription = null, tint = SearchAccent)
                        },
                        onClick = onDownload
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchSectionTitle(title: String) {
    val darkTheme = LocalResolverDarkMode.current
    Text(title, color = if (darkTheme) SearchText else Color(0xFF181B22), fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.9.sp)
}
