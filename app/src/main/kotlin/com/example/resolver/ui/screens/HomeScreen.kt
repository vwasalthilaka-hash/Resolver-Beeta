package com.example.resolver.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.resolver.player.AutoMixEngine
import com.example.resolver.player.OfflineDownloadManager
import com.example.resolver.player.PlaybackService
import com.example.resolver.player.ResolverController
import com.example.resolver.player.Song
import com.example.resolver.ui.components.CoverArt

private fun isLocalTrackId(id: String): Boolean {
    val v = id.trim()
    return v.isBlank() ||
        v.startsWith("content://") ||
        v.startsWith("file://") ||
        v.startsWith("/") ||
        v.startsWith("local_") ||
        v.startsWith("offline_")
}

private fun isSongOnlyTrack(song: Song): Boolean {
    val line = song.artistLine.lowercase()
    val title = song.title.lowercase()
    val looksLikeVideo = line.startsWith("video") || line.contains("• video")
    val looksLikeMixOrPlaylist =
        title.contains("playlist") ||
            title.contains("compilation") ||
            title.contains("nonstop") ||
            title.contains("jukebox") ||
            title.contains("hour mix") ||
            title.contains("1 hour") ||
            title.contains("2 hours") ||
            line.contains("playlist")
    return !looksLikeVideo && !looksLikeMixOrPlaylist
}

private fun cleanArtistSubtitle(raw: String): String {
    if (raw.isBlank()) return "Resolver"
    return raw
        .split("•")
        .map { it.trim() }
        .filterNot { part ->
            val l = part.lowercase()
            l == "video" ||
                l == "song" ||
                l.endsWith("views") ||
                l.endsWith("view") ||
                Regex("^\\d+:\\d{2}(:\\d{2})?$").matches(l)
        }
        .joinToString(" • ")
        .ifBlank { "Resolver" }
}

@Composable
private fun PremiumHomeBackdrop(
    modifier: Modifier = Modifier,
) {
    var touchPosition by remember { mutableStateOf(Offset(-1000f, -1000f)) }
    var touchIntensity by remember { mutableFloatStateOf(0f) }
    var colorStep by remember { mutableIntStateOf(0) }

    val animatedPosition by animateOffsetAsState(
        targetValue = touchPosition,
        animationSpec = spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessLow),
        label = "ambientPosition",
    )
    val animatedIntensity by animateFloatAsState(
        targetValue = touchIntensity,
        animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
        label = "ambientIntensity",
    )
    val bleedRadius by animateFloatAsState(
        targetValue = if (touchIntensity > 0f) 920f else 340f,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "bleedRadius",
    )

    val (targetPrimary, targetSecondary) = when (colorStep % 4) {
        0 -> Color(0xFF22D3EE) to Color(0xFF8B5CF6)
        1 -> Color(0xFFF43F5E) to Color(0xFFF59E0B)
        2 -> Color(0xFF10B981) to Color(0xFF06B6D4)
        else -> Color(0xFFA855F7) to Color(0xFF3B82F6)
    }

    val primaryColor by animateColorAsState(
        targetValue = targetPrimary,
        animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing),
        label = "primaryBleedColor",
    )
    val secondaryColor by animateColorAsState(
        targetValue = targetSecondary,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "secondaryBleedColor",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF08090B))
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { offset ->
                        touchPosition = offset
                        colorStep += 1
                        touchIntensity = 1f
                        tryAwaitRelease()
                        touchIntensity = 0f
                    },
                )
            }
            .drawWithCache {
                val baseBrush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF111317), Color(0xFF090A0D), Color(0xFF050608)),
                )
                val upperBrush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.055f),
                        Color(0xFFB9BBC2).copy(alpha = 0.018f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.12f),
                    radius = size.width * 1.1f,
                )
                val secondaryBrush = Brush.radialGradient(
                    colors = listOf(Color.White.copy(alpha = 0.018f), Color.Transparent),
                    center = Offset(size.width * 0.85f, size.height * 0.72f),
                    radius = size.width * 0.85f,
                )

                onDrawBehind {
                    drawRect(baseBrush)
                    drawRect(upperBrush)

                    if (animatedIntensity > 0.005f) {
                        drawRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    primaryColor.copy(alpha = 0.34f * animatedIntensity),
                                    secondaryColor.copy(alpha = 0.18f * animatedIntensity),
                                    Color.Transparent,
                                ),
                                center = animatedPosition,
                                radius = bleedRadius,
                            ),
                        )
                        drawCircle(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    primaryColor.copy(alpha = 0.24f * animatedIntensity),
                                    Color.Transparent,
                                ),
                                center = animatedPosition,
                                radius = bleedRadius * 0.62f,
                            ),
                            radius = bleedRadius * 0.62f,
                            center = animatedPosition,
                            style = Stroke(width = 48f * animatedIntensity),
                        )
                    }
                    drawRect(secondaryBrush)
                }
            },
    )
}

@Composable
fun HomeScreen(
    controller: ResolverController,
    onOpenSearch: () -> Unit,
    onOpenMix: (title: String, tracks: List<Song>) -> Unit,
) {
    var dismissedHistoryIds by remember { mutableStateOf(setOf<String>()) }
    var playlistTargetSong by remember { mutableStateOf<Song?>(null) }
    var newPlaylistName by remember { mutableStateOf("") }

    val likedSet = controller.likedIds.toSet()

    val freshAiTracks = remember(controller.madeForYouFresh.toList()) {
        controller.madeForYouFresh
            .filterNot { isLocalTrackId(it.id) || PlaybackService.isDisliked(it.id) }
            .filter(::isSongOnlyTrack)
            .distinctBy { it.id }
    }

    val shiftAiTracks = remember(controller.madeForYouShift.toList()) {
        controller.madeForYouShift
            .filterNot { isLocalTrackId(it.id) || PlaybackService.isDisliked(it.id) }
            .filter(::isSongOnlyTrack)
            .distinctBy { it.id }
    }

    val replayHistoryTracks = remember(
        controller.replayHistoryMix.toList(),
        controller.playbackHistory.toList(),
        dismissedHistoryIds,
    ) {
        val base = controller.replayHistoryMix.ifEmpty { controller.playbackHistory }
        base
            .filterNot {
                isLocalTrackId(it.id) ||
                    it.id in dismissedHistoryIds ||
                    PlaybackService.isDisliked(it.id)
            }
            .filter(::isSongOnlyTrack)
            .distinctBy { it.id }
            .take(12)
    }

    if (playlistTargetSong != null) {
        val song = playlistTargetSong!!
        AlertDialog(
            onDismissRequest = { playlistTargetSong = null },
            title = { Text("Add to Playlist") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(song.title, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    OutlinedTextField(
                        value = newPlaylistName,
                        onValueChange = { newPlaylistName = it },
                        singleLine = true,
                        label = { Text("Playlist name") },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        controller.enqueueEnd(song)
                        newPlaylistName = ""
                        playlistTargetSong = null
                    },
                ) {
                    Text("Add")
                }
            },
            dismissButton = {
                TextButton(onClick = { playlistTargetSong = null }) {
                    Text("Cancel")
                }
            },
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PremiumHomeBackdrop()

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 185.dp),
            verticalArrangement = Arrangement.spacedBy(26.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "YOUR MUSIC SPACE",
                            color = Color.White.copy(alpha = 0.48f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 2.4.sp,
                        )
                        Text(
                            text = "Good evening.",
                            color = Color(0xFFF5F5F3),
                            fontSize = 29.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.8).sp,
                        )
                        Text(
                            text = "Find your moment in music.",
                            color = Color(0xFFA2A3A6),
                            fontSize = 13.sp,
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onOpenSearch),
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.075f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search",
                                tint = Color.White.copy(alpha = 0.92f),
                                modifier = Modifier.size(21.dp),
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionHeader(
                            title = "Made for you",
                            subtitle = if (controller.isRefreshingMixes) {
                                "Generating fresh AI mixes..."
                            } else {
                                "Songs only • Two AI mixes + history"
                            },
                        )

                        Surface(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable { controller.refreshHomeMixes(forceFresh = true) },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.07f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Regenerate AI Mixes",
                                    tint = Color.White.copy(alpha = 0.9f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        item {
                            LiquidMixCard(
                                badge = "AI FRESH VIBE",
                                title = "Made For You",
                                subtitle = "Songs matching your vibe.",
                                tracks = freshAiTracks,
                                onClick = { onOpenMix("Made For You", freshAiTracks) },
                            )
                        }
                        item {
                            LiquidMixCard(
                                badge = "AI MOOD SHIFT",
                                title = "Mood Shift AI",
                                subtitle = "Songs & discovery.",
                                tracks = shiftAiTracks,
                                onClick = { onOpenMix("Mood Shift AI", shiftAiTracks) },
                            )
                        }
                    }
                }
            }

            item {
                MixPlaylistBlock(
                    title = "Made For You • Fresh Vibe",
                    subtitle = "Songs only (excludes videos & playlists)",
                    mixKey = AutoMixEngine.MIX_AI_FRESH,
                    songs = freshAiTracks,
                    controller = controller,
                    likedIds = likedSet,
                    onRefresh = { controller.refreshHomeMixes(forceFresh = true) },
                    onAddToPlaylist = { playlistTargetSong = it },
                    onDeleteSong = { songId ->
                        controller.deleteSongFromMix(AutoMixEngine.MIX_AI_FRESH, songId)
                    },
                )
            }

            item {
                MixPlaylistBlock(
                    title = "Made For You • Mood Shift",
                    subtitle = "Songs only (excludes videos & playlists)",
                    mixKey = AutoMixEngine.MIX_AI_SHIFT,
                    songs = shiftAiTracks,
                    controller = controller,
                    likedIds = likedSet,
                    onRefresh = { controller.refreshHomeMixes(forceFresh = true) },
                    onAddToPlaylist = { playlistTargetSong = it },
                    onDeleteSong = { songId ->
                        controller.deleteSongFromMix(AutoMixEngine.MIX_AI_SHIFT, songId)
                    },
                )
            }

            item {
                MixPlaylistBlock(
                    title = "Replay History",
                    subtitle = "Songs you already played",
                    mixKey = AutoMixEngine.MIX_HISTORY,
                    songs = replayHistoryTracks,
                    controller = controller,
                    likedIds = likedSet,
                    onRefresh = null,
                    onAddToPlaylist = { playlistTargetSong = it },
                    onDeleteSong = { songId ->
                        dismissedHistoryIds = dismissedHistoryIds + songId
                        controller.deleteSongFromMix(AutoMixEngine.MIX_HISTORY, songId)
                    },
                )
            }
        }
    }
}

@Composable
private fun MixPlaylistBlock(
    title: String,
    subtitle: String,
    mixKey: String,
    songs: List<Song>,
    controller: ResolverController,
    likedIds: Set<String>,
    onRefresh: (() -> Unit)?,
    onAddToPlaylist: (Song) -> Unit,
    onDeleteSong: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            SectionHeader(title = title, subtitle = subtitle)
            Spacer(modifier = Modifier.weight(1f))

            if (onRefresh != null) {
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh AI Mix",
                        tint = Color.White.copy(alpha = 0.85f),
                    )
                }
            }

            IconButton(
                enabled = songs.isNotEmpty(),
                onClick = { controller.playPlaylistAll(songs, shuffle = false) },
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play All",
                    tint = if (songs.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.3f),
                )
            }

            IconButton(
                enabled = songs.isNotEmpty(),
                onClick = { controller.playPlaylistAll(songs, shuffle = true) },
            ) {
                Icon(
                    imageVector = Icons.Rounded.Shuffle,
                    contentDescription = "Shuffle Play",
                    tint = if (songs.isNotEmpty()) Color.White else Color.White.copy(alpha = 0.3f),
                )
            }
        }

        if (songs.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                color = Color.White.copy(alpha = 0.04f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
            ) {
                Text(
                    text = "No tracks yet. Play a song or tap refresh.",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(18.dp),
                )
            }
        } else {
            songs.forEach { song ->
                val active = controller.currentSong?.id == song.id
                val interaction = remember(mixKey, song.id) { MutableInteractionSource() }
                val pressed by interaction.collectIsPressedAsState()
                val rowScale by animateFloatAsState(
                    targetValue = if (pressed) 0.985f else 1f,
                    animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
                    label = "rowScale",
                )
                var menuExpanded by remember(mixKey, song.id) { mutableStateOf(false) }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .graphicsLayer {
                            scaleX = rowScale
                            scaleY = rowScale
                        }
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(interactionSource = interaction, indication = null) {
                            controller.playSong(song, playlist = songs)
                        },
                    shape = RoundedCornerShape(20.dp),
                    color = if (active) Color.White.copy(alpha = 0.105f) else Color.White.copy(alpha = 0.045f),
                    border = BorderStroke(
                        1.dp,
                        if (active) Color.White.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.085f),
                    ),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CoverArt(
                            videoId = song.id,
                            artworkUrl = song.artworkUrl,
                            contentDescription = song.title,
                            modifier = Modifier.size(48.dp),
                            radius = 12.dp,
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = song.title,
                                color = Color(0xFFF5F5F3),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = cleanArtistSubtitle(song.artistLine),
                                color = Color(0xFF999BA1),
                                fontSize = 11.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        if (active) {
                            Text(
                                text = "PLAYING",
                                color = Color.White.copy(alpha = 0.72f),
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.sp,
                            )
                        }

                        Box {
                            IconButton(
                                onClick = { menuExpanded = true },
                                modifier = Modifier.size(34.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MoreVert,
                                    contentDescription = "Song options",
                                    tint = Color.White.copy(alpha = 0.72f),
                                    modifier = Modifier.size(18.dp),
                                )
                            }

                            DropdownMenu(
                                expanded = menuExpanded,
                                onDismissRequest = { menuExpanded = false },
                            ) {
                                DropdownMenuItem(
                                    text = { Text(if (song.id in likedIds) "Unlike" else "Like") },
                                    onClick = {
                                        menuExpanded = false
                                        controller.toggleLike(song.id)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Download") },
                                    onClick = {
                                        menuExpanded = false
                                        OfflineDownloadManager.enqueue(song)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Add to Playlist") },
                                    onClick = {
                                        menuExpanded = false
                                        onAddToPlaylist(song)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Play Next") },
                                    onClick = {
                                        menuExpanded = false
                                        controller.enqueueNext(song)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("Delete") },
                                    onClick = {
                                        menuExpanded = false
                                        onDeleteSong(song.id)
                                    },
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
private fun SectionHeader(
    title: String,
    subtitle: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            color = Color(0xFFF3F3F1),
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.35).sp,
        )
        Text(
            text = subtitle,
            color = Color(0xFF92949A),
            fontSize = 11.sp,
        )
    }
}

@Composable
private fun LiquidMixCard(
    badge: String,
    title: String,
    subtitle: String,
    tracks: List<Song>,
    onClick: () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val cardScale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "mixCardScale",
    )

    Surface(
        modifier = Modifier
            .width(294.dp)
            .graphicsLayer {
                scaleX = cardScale
                scaleY = cardScale
            }
            .clip(RoundedCornerShape(27.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        shape = RoundedCornerShape(27.dp),
        color = Color(0xFF181A1E).copy(alpha = 0.82f),
        border = BorderStroke(
            1.dp,
            Brush.verticalGradient(
                colors = listOf(
                    Color.White.copy(alpha = 0.23f),
                    Color.White.copy(alpha = 0.075f),
                    Color.White.copy(alpha = 0.035f),
                ),
            ),
        ),
    ) {
        Box {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(175.dp)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.065f), Color.Transparent),
                        ),
                    ),
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(17.dp),
                verticalArrangement = Arrangement.spacedBy(13.dp),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    tracks.take(3).forEach { track ->
                        CoverArt(
                            videoId = track.id,
                            artworkUrl = track.artworkUrl,
                            contentDescription = track.title,
                            modifier = Modifier.size(76.dp),
                            radius = 16.dp,
                        )
                    }

                    if (tracks.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Color.White.copy(alpha = 0.07f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = null,
                                tint = Color.White.copy(alpha = 0.5f),
                            )
                        }
                    }
                }

                Spacer(Modifier.height(2.dp))

                Text(
                    text = badge,
                    color = Color.White.copy(alpha = 0.53f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.8.sp,
                )

                Text(
                    text = title,
                    color = Color(0xFFF7F7F5),
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.45).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = subtitle,
                    color = Color(0xFFA2A4A9),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
