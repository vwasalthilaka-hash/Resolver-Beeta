
package com.example.resolver.ui.screens

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.resolver.player.OfflineDownloadManager
import com.example.resolver.player.QueueStore
import com.example.resolver.player.ResolverController
import com.example.resolver.player.ResolverPlaylist
import com.example.resolver.player.Song
import com.example.resolver.ui.components.GlassTrackMenuSheet
import com.example.resolver.ui.components.GlassTrackRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val LibraryBackground = Color(0xFF07090F)
private val LibraryCard = Color(0xFF111621)
private val LibraryText = Color(0xFFF7F8FC)
private val LibraryMuted = Color(0xFF929BAD)

private val LibraryViolet = Color(0xFF9D8CFF)
private val LibraryPink = Color(0xFFFF76AD)
private val LibraryCyan = Color(0xFF63DFFF)
private val LibraryGreen = Color(0xFF42D99A)
private val LibraryGold = Color(0xFFFFC66D)

private enum class LibraryPage {
    HOME,
    LIKED,
    DOWNLOADS,
    LOCAL,
    PLAYLISTS
}

@Composable
fun LibraryScreen(
    controller: ResolverController
) {
    val context = LocalContext.current
    val store = remember(context) { QueueStore(context) }
    val scope = rememberCoroutineScope()

    var page by remember { mutableStateOf(LibraryPage.HOME) }

    var playlists by remember {
        mutableStateOf(store.getPlaylists())
    }

    var selectedPlaylistId by remember {
        mutableStateOf<String?>(null)
    }

    var showCreatePlaylist by remember {
        mutableStateOf(false)
    }

    var newPlaylistName by remember {
        mutableStateOf("")
    }

    var menuSong by remember {
        mutableStateOf<Song?>(null)
    }

    var localSongs by remember {
        mutableStateOf<List<Song>>(emptyList())
    }

    var localPermissionGranted by remember {
        mutableStateOf(hasAudioPermission(context))
    }

    var localScanLoading by remember {
        mutableStateOf(false)
    }

    var localScanError by remember {
        mutableStateOf<String?>(null)
    }

    fun scanLocalAudio() {
        if (!hasAudioPermission(context)) {
            localPermissionGranted = false
            return
        }

        localScanLoading = true
        localScanError = null

        scope.launch {
            try {
                localSongs = withContext(Dispatchers.IO) {
                    queryLocalAudio(context)
                }
            } catch (e: Exception) {
                localScanError =
                    "Unable to read music files. Please try again."
            } finally {
                localScanLoading = false
            }
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        localPermissionGranted = granted

        if (granted) {
            scanLocalAudio()
        } else {
            localScanError =
                "Audio permission is required to show music on your device."
        }
    }

    fun openLocalStorage() {
        page = LibraryPage.LOCAL

        if (hasAudioPermission(context)) {
            localPermissionGranted = true
            scanLocalAudio()
        } else {
            val permission = if (Build.VERSION.SDK_INT >= 33) {
                Manifest.permission.READ_MEDIA_AUDIO
            } else {
                Manifest.permission.READ_EXTERNAL_STORAGE
            }

            permissionLauncher.launch(permission)
        }
    }

    LaunchedEffect(Unit) {
        localPermissionGranted = hasAudioPermission(context)

        if (localPermissionGranted && localSongs.isEmpty()) {
            scanLocalAudio()
        }
    }

    val downloadedTracks = remember(
        OfflineDownloadManager.downloadedSongs.toMap()
    ) {
        OfflineDownloadManager.downloadedSongs.values.map { song ->
            val localFile =
                OfflineDownloadManager.localFileFor(song.id)

            if (localFile != null) {
                song.copy(id = Uri.fromFile(localFile).toString())
            } else {
                song
            }
        }
    }

    val catalogPool = remember(
        downloadedTracks,
        controller.playbackHistory.toList(),
        controller.queue.toList(),
        controller.searchResults.toList()
    ) {
        (
            downloadedTracks +
                controller.playbackHistory +
                controller.queue +
                controller.searchResults
            ).distinctBy { it.id }
    }

    val likedTracks = remember(
        controller.likedIds.toSet(),
        catalogPool
    ) {
        val byId = catalogPool.associateBy { it.id }

        controller.likedIds.mapNotNull { id ->
            byId[id]
        }
    }

    val selectedPlaylist: ResolverPlaylist? =
        playlists.firstOrNull {
            it.id == selectedPlaylistId
        }

    val currentTitle = when (page) {
        LibraryPage.HOME -> "Your Library"
        LibraryPage.LIKED -> "Liked Songs"
        LibraryPage.DOWNLOADS -> "Downloads"
        LibraryPage.LOCAL -> "Local Storage"
        LibraryPage.PLAYLISTS ->
            selectedPlaylist?.name ?: "Playlists"
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(LibraryBackground),
        contentPadding = PaddingValues(
            start = 18.dp,
            end = 18.dp,
            top = 23.dp,
            bottom = 185.dp
        ),
        verticalArrangement = Arrangement.spacedBy(19.dp)
    ) {

        // HEADER
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        if (page == LibraryPage.HOME)
                            "YOUR MUSIC COLLECTION"
                        else
                            "RESOLVER MEDIA VAULT",
                        color = LibraryMuted,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 2.sp
                    )

                    Text(
                        currentTitle,
                        color = LibraryText,
                        fontSize = 32.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-1.2).sp
                    )

                    Text(
                        when (page) {
                            LibraryPage.HOME ->
                                "Everything you love, in one place."

                            LibraryPage.LIKED ->
                                "${likedTracks.size} saved tracks"

                            LibraryPage.DOWNLOADS ->
                                "${downloadedTracks.size} offline tracks"

                            LibraryPage.LOCAL ->
                                if (localPermissionGranted) {
                                    "${localSongs.size} tracks on this device"
                                } else {
                                    "Access your device music"
                                }

                            LibraryPage.PLAYLISTS ->
                                selectedPlaylist?.let {
                                    "${it.songs.size} tracks"
                                } ?: "${playlists.size} collections"
                        },
                        color = LibraryMuted,
                        fontSize = 12.sp
                    )
                }

                if (page != LibraryPage.HOME) {
                    RoundIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        onClick = {
                            if (
                                page == LibraryPage.PLAYLISTS &&
                                selectedPlaylistId != null
                            ) {
                                selectedPlaylistId = null
                            } else {
                                page = LibraryPage.HOME
                            }
                        }
                    )
                } else {
                    RoundIconButton(
                        icon = Icons.Rounded.LibraryMusic,
                        onClick = {}
                    )
                }
            }
        }

        // HOME DASHBOARD
        if (page == LibraryPage.HOME) {

            item {
                LibraryHeroCard(
                    likedCount = likedTracks.size,
                    downloadedCount = downloadedTracks.size,
                    localCount = if (localPermissionGranted)
                        localSongs.size
                    else
                        null,
                    onClick = {
                        page = LibraryPage.LIKED
                    }
                )
            }

            item {
                SectionLabel(
                    "YOUR COLLECTION",
                    "Explore your music"
                )
            }

            item {
                FeatureLibraryCard(
                    title = "Liked Songs",
                    subtitle = "Your personal favourites",
                    count = "${likedTracks.size} TRACKS",
                    icon = Icons.Rounded.Favorite,
                    gradient = Brush.linearGradient(
                        listOf(
                            Color(0xFF632C69),
                            Color(0xFFB84B82),
                            Color(0xFFEF7D9E)
                        )
                    ),
                    accent = LibraryPink,
                    onClick = {
                        page = LibraryPage.LIKED
                    }
                )
            }

            item {
                FeatureLibraryCard(
                    title = "Local Storage",
                    subtitle = "Music stored on your device",
                    count = if (localPermissionGranted) {
                        "${localSongs.size} TRACKS"
                    } else {
                        "DEVICE MUSIC"
                    },
                    icon = Icons.Rounded.FolderOpen,
                    gradient = Brush.linearGradient(
                        listOf(
                            Color(0xFF174B66),
                            Color(0xFF267E9E),
                            Color(0xFF53C9D8)
                        )
                    ),
                    accent = LibraryCyan,
                    onClick = {
                        openLocalStorage()
                    }
                )
            }

            item {
                FeatureLibraryCard(
                    title = "Downloads",
                    subtitle = "Listen without an internet connection",
                    count = "${downloadedTracks.size} TRACKS",
                    icon = Icons.Rounded.CloudDownload,
                    gradient = Brush.linearGradient(
                        listOf(
                            Color(0xFF164B3C),
                            Color(0xFF218B69),
                            Color(0xFF50C99B)
                        )
                    ),
                    accent = LibraryGreen,
                    onClick = {
                        page = LibraryPage.DOWNLOADS
                    }
                )
            }

            item {
                FeatureLibraryCard(
                    title = "Playlists",
                    subtitle = "Your music, organised your way",
                    count = "${playlists.size} COLLECTIONS",
                    icon = Icons.Rounded.QueueMusic,
                    gradient = Brush.linearGradient(
                        listOf(
                            Color(0xFF49356E),
                            Color(0xFF6954A7),
                            Color(0xFF9B8CFF)
                        )
                    ),
                    accent = LibraryViolet,
                    onClick = {
                        selectedPlaylistId = null
                        page = LibraryPage.PLAYLISTS
                    }
                )
            }

            item {
                SectionLabel(
                    "QUICK ACCESS",
                    "Recently available"
                )
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickStatCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Favorite,
                        title = "Liked",
                        value = likedTracks.size.toString(),
                        accent = LibraryPink,
                        onClick = {
                            page = LibraryPage.LIKED
                        }
                    )

                    QuickStatCard(
                        modifier = Modifier.weight(1f),
                        icon = Icons.Rounded.Download,
                        title = "Offline",
                        value = downloadedTracks.size.toString(),
                        accent = LibraryGreen,
                        onClick = {
                            page = LibraryPage.DOWNLOADS
                        }
                    )
                }
            }
        }

        // LIKED TRACKS
        if (page == LibraryPage.LIKED) {
            item {
                CollectionHeader(
                    title = "YOUR FAVOURITES",
                    subtitle = "Every track you have loved.",
                    accent = LibraryPink,
                    icon = Icons.Rounded.Favorite,
                    count = likedTracks.size
                )
            }

            if (likedTracks.isEmpty()) {
                item {
                    EmptyLibraryState(
                        title = "Nothing liked yet",
                        message = "Tap the heart on a track while listening to save it here.",
                        icon = Icons.Rounded.Favorite,
                        accent = LibraryPink
                    )
                }
            } else {
                items(
                    likedTracks,
                    key = { "liked_${it.id}" }
                ) { song ->
                    GlassTrackRow(
                        song = song,
                        isActive = controller.currentSong?.id == song.id,
                        onClick = {
                            controller.playSong(
                                song,
                                playlist = likedTracks
                            )
                        },
                        onMoreClick = {
                            menuSong = song
                        }
                    )
                }
            }
        }

        // DOWNLOADS
        if (page == LibraryPage.DOWNLOADS) {
            item {
                CollectionHeader(
                    title = "OFFLINE COLLECTION",
                    subtitle = "Your downloaded music, ready anywhere.",
                    accent = LibraryGreen,
                    icon = Icons.Rounded.CloudDownload,
                    count = downloadedTracks.size
                )
            }

            if (downloadedTracks.isEmpty()) {
                item {
                    EmptyLibraryState(
                        title = "No downloads yet",
                        message = "Download a track using its track menu and it will appear here.",
                        icon = Icons.Rounded.CloudDownload,
                        accent = LibraryGreen
                    )
                }
            } else {
                items(
                    downloadedTracks,
                    key = { "download_${it.id}" }
                ) { song ->
                    GlassTrackRow(
                        song = song,
                        isActive = controller.currentSong?.id == song.id,
                        onClick = {
                            controller.playSong(
                                song,
                                playlist = downloadedTracks
                            )
                        },
                        onMoreClick = {
                            menuSong = song
                        },
                        downloadProgress =
                            OfflineDownloadManager.progressMap[song.id]
                    )
                }
            }
        }

        // LOCAL STORAGE
        if (page == LibraryPage.LOCAL) {
            item {
                CollectionHeader(
                    title = "DEVICE MUSIC",
                    subtitle = "Audio files found on your phone.",
                    accent = LibraryCyan,
                    icon = Icons.Rounded.Storage,
                    count = localSongs.size
                )
            }

            if (!localPermissionGranted) {
                item {
                    PermissionCard(
                        onRequest = {
                            openLocalStorage()
                        }
                    )
                }
            } else if (localScanLoading) {
                item {
                    LoadingLibraryCard()
                }
            } else if (localScanError != null) {
                item {
                    EmptyLibraryState(
                        title = "Couldn't scan music",
                        message = localScanError ?: "Please try again.",
                        icon = Icons.Rounded.Warning,
                        accent = LibraryGold,
                        actionText = "Try Again",
                        onAction = {
                            scanLocalAudio()
                        }
                    )
                }
            } else if (localSongs.isEmpty()) {
                item {
                    EmptyLibraryState(
                        title = "No local music found",
                        message = "Your phone doesn't appear to have accessible music files yet.",
                        icon = Icons.Rounded.MusicOff,
                        accent = LibraryCyan,
                        actionText = "Scan Again",
                        onAction = {
                            scanLocalAudio()
                        }
                    )
                }
            } else {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        SmallTextAction(
                            text = "RESCAN",
                            icon = Icons.Rounded.Refresh,
                            onClick = {
                                scanLocalAudio()
                            }
                        )
                    }
                }

                items(
                    localSongs,
                    key = { "local_${it.id}" }
                ) { song ->
                    GlassTrackRow(
                        song = song,
                        isActive = controller.currentSong?.id == song.id,
                        onClick = {
                            controller.playSong(
                                song,
                                playlist = localSongs
                            )
                        },
                        onMoreClick = {
                            menuSong = song
                        }
                    )
                }
            }
        }

        // PLAYLISTS
        if (page == LibraryPage.PLAYLISTS) {
            if (selectedPlaylist == null) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SectionLabel(
                            "YOUR MIXES",
                            "Made for every mood"
                        )

                        SmallTextAction(
                            text = "CREATE",
                            icon = Icons.Rounded.Add,
                            onClick = {
                                showCreatePlaylist = true
                            }
                        )
                    }
                }

                if (playlists.isEmpty()) {
                    item {
                        EmptyLibraryState(
                            title = "Create your first playlist",
                            message = "Collect the tracks you love into your own music collections.",
                            icon = Icons.Rounded.QueueMusic,
                            accent = LibraryViolet,
                            actionText = "Create Playlist",
                            onAction = {
                                showCreatePlaylist = true
                            }
                        )
                    }
                } else {
                    items(
                        playlists,
                        key = { "playlist_${it.id}" }
                    ) { playlist ->
                        PlaylistCard(
                            playlist = playlist,
                            onClick = {
                                selectedPlaylistId = playlist.id
                            }
                        )
                    }
                }
            } else {
                item {
                    CollectionHeader(
                        title = selectedPlaylist.name.uppercase(),
                        subtitle = "Your personal playlist.",
                        accent = LibraryViolet,
                        icon = Icons.Rounded.QueueMusic,
                        count = selectedPlaylist.songs.size
                    )
                }

                if (selectedPlaylist.songs.isEmpty()) {
                    item {
                        EmptyLibraryState(
                            title = "This playlist is empty",
                            message = "Add songs to start building this collection.",
                            icon = Icons.Rounded.MusicNote,
                            accent = LibraryViolet
                        )
                    }
                } else {
                    items(
                        selectedPlaylist.songs,
                        key = {
                            "playlist_song_${selectedPlaylist.id}_${it.id}"
                        }
                    ) { song ->
                        GlassTrackRow(
                            song = song,
                            isActive = controller.currentSong?.id == song.id,
                            onClick = {
                                controller.playSong(
                                    song,
                                    playlist = selectedPlaylist.songs
                                )
                            },
                            onMoreClick = {
                                menuSong = song
                            }
                        )
                    }
                }
            }
        }
    }

    // CREATE PLAYLIST DIALOG
    if (showCreatePlaylist) {
        AlertDialog(
            onDismissRequest = {
                showCreatePlaylist = false
                newPlaylistName = ""
            },
            containerColor = Color(0xFF151A27),
            shape = RoundedCornerShape(27.dp),
            title = {
                Text(
                    "New Playlist",
                    color = LibraryText,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = {
                        newPlaylistName = it
                    },
                    singleLine = true,
                    placeholder = {
                        Text(
                            "Give your playlist a name",
                            color = LibraryMuted
                        )
                    }
                )
            },
            confirmButton = {
                TextButton(
                    enabled = newPlaylistName.isNotBlank(),
                    onClick = {
                        val created = store.createPlaylist(
                            newPlaylistName.trim()
                        )

                        if (created != null) {
                            playlists = store.getPlaylists()
                            newPlaylistName = ""
                            showCreatePlaylist = false
                        }
                    }
                ) {
                    Text(
                        "Create",
                        color = LibraryCyan,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCreatePlaylist = false
                        newPlaylistName = ""
                    }
                ) {
                    Text(
                        "Cancel",
                        color = LibraryMuted
                    )
                }
            }
        )
    }

    // TRACK MENU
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

// ============================================================
// PERMISSION
// ============================================================

private fun hasAudioPermission(context: Context): Boolean {
    val permission = if (Build.VERSION.SDK_INT >= 33) {
        Manifest.permission.READ_MEDIA_AUDIO
    } else {
        Manifest.permission.READ_EXTERNAL_STORAGE
    }

    return ContextCompat.checkSelfPermission(
        context,
        permission
    ) == PackageManager.PERMISSION_GRANTED
}

// ============================================================
// HERO
// ============================================================

@Composable
private fun LibraryHeroCard(
    likedCount: Int,
    downloadedCount: Int,
    localCount: Int?,
    onClick: () -> Unit
) {
    val interaction = remember {
        MutableInteractionSource()
    }

    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(stiffness = 500f),
        label = "libraryHero"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(30.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF272044),
                        Color(0xFF171C32),
                        Color(0xFF101723)
                    )
                )
            )
            .border(
                1.dp,
                Color.White.copy(alpha = 0.12f),
                RoundedCornerShape(30.dp)
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(21.dp)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        "YOUR PERSONAL",
                        color = Color.White.copy(alpha = 0.55f),
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.8.sp
                    )

                    Text(
                        "Music Universe",
                        color = Color.White,
                        fontSize = 25.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.8).sp
                    )
                }

                Box(
                    modifier = Modifier
                        .size(49.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(
                            Color.White.copy(alpha = 0.12f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.Headphones,
                        contentDescription = null,
                        tint = Color(0xFFD2C5FF),
                        modifier = Modifier.size(25.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // FIX: weight is supplied from the RowScope.
                HeroMetric(
                    modifier = Modifier.weight(1f),
                    label = "LIKED",
                    value = likedCount.toString()
                )

                HeroMetric(
                    modifier = Modifier.weight(1f),
                    label = "OFFLINE",
                    value = downloadedCount.toString()
                )

                HeroMetric(
                    modifier = Modifier.weight(1f),
                    label = "LOCAL",
                    value = localCount?.toString() ?: "—"
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "A collection that feels like you.",
                    color = Color.White.copy(alpha = 0.67f),
                    fontSize = 10.sp
                )

                Icon(
                    Icons.Rounded.ArrowForward,
                    contentDescription = null,
                    tint = LibraryViolet,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun HeroMetric(
    modifier: Modifier = Modifier,
    label: String,
    value: String
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(15.dp))
            .background(
                Color.White.copy(alpha = 0.07f)
            )
            .padding(
                horizontal = 10.dp,
                vertical = 11.dp
            ),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            value,
            color = Color.White,
            fontSize = 19.sp,
            fontWeight = FontWeight.Black
        )

        Text(
            label,
            color = Color.White.copy(alpha = 0.55f),
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp
        )
    }
}

// ============================================================
// FEATURE CARDS
// ============================================================

@Composable
private fun FeatureLibraryCard(
    title: String,
    subtitle: String,
    count: String,
    icon: ImageVector,
    gradient: Brush,
    accent: Color,
    onClick: () -> Unit
) {
    val interaction = remember {
        MutableInteractionSource()
    }

    val pressed by interaction.collectIsPressedAsState()

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = spring(
            dampingRatio = 0.76f,
            stiffness = 520f
        ),
        label = "featureCardScale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(27.dp))
            .background(gradient)
            .border(
                1.dp,
                Color.White.copy(alpha = 0.16f),
                RoundedCornerShape(27.dp)
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                onClick = onClick
            )
            .padding(19.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(59.dp)
                        .clip(RoundedCornerShape(19.dp))
                        .background(
                            Color.White.copy(alpha = 0.15f)
                        )
                        .border(
                            1.dp,
                            Color.White.copy(alpha = 0.18f),
                            RoundedCornerShape(19.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        icon,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(29.dp)
                    )
                }

                Text(
                    count,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            Color.Black.copy(alpha = 0.14f)
                        )
                        .padding(
                            horizontal = 11.dp,
                            vertical = 7.dp
                        )
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        title,
                        color = Color.White,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = (-0.4).sp
                    )

                    Text(
                        subtitle,
                        color = Color.White.copy(alpha = 0.76f),
                        fontSize = 11.sp
                    )
                }

                Box(
                    modifier = Modifier
                        .size(39.dp)
                        .clip(CircleShape)
                        .background(
                            Color.White.copy(alpha = 0.16f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.ArrowForward,
                        contentDescription = "Open $title",
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}

// ============================================================
// QUICK STATS
// ============================================================

@Composable
private fun QuickStatCard(
    modifier: Modifier = Modifier,
    icon: ImageVector,
    title: String,
    value: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(21.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(21.dp),
        color = LibraryCard,
        border = BorderStroke(
            1.dp,
            Color.White.copy(alpha = 0.07f)
        )
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(23.dp)
            )

            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    value,
                    color = LibraryText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Black
                )

                Text(
                    title,
                    color = LibraryMuted,
                    fontSize = 10.sp
                )
            }
        }
    }
}

// ============================================================
// COLLECTION HEADER
// ============================================================

@Composable
private fun CollectionHeader(
    title: String,
    subtitle: String,
    accent: Color,
    icon: ImageVector,
    count: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(LibraryCard)
            .border(
                1.dp,
                Color.White.copy(alpha = 0.07f),
                RoundedCornerShape(22.dp)
            )
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(accent.copy(alpha = 0.13f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(24.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                title,
                color = LibraryText,
                fontSize = 12.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                subtitle,
                color = LibraryMuted,
                fontSize = 10.sp
            )
        }

        Text(
            count.toString(),
            color = accent,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black
        )
    }
}

// ============================================================
// PLAYLIST CARD
// ============================================================

@Composable
private fun PlaylistCard(
    playlist: ResolverPlaylist,
    onClick: () -> Unit
) {
    val gradients = listOf(
        listOf(Color(0xFF39295E), Color(0xFF765AB7)),
        listOf(Color(0xFF194B59), Color(0xFF398FA0)),
        listOf(Color(0xFF553044), Color(0xFFAC547D)),
        listOf(Color(0xFF244A3C), Color(0xFF429875))
    )

    val colors = gradients[
        playlist.name.hashCode()
            .and(Int.MAX_VALUE) % gradients.size
    ]

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(23.dp))
            .background(LibraryCard)
            .border(
                1.dp,
                Color.White.copy(alpha = 0.08f),
                RoundedCornerShape(23.dp)
            )
            .clickable(onClick = onClick)
            .padding(13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Box(
            modifier = Modifier
                .size(65.dp)
                .clip(RoundedCornerShape(17.dp))
                .background(
                    Brush.linearGradient(colors)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.Album,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(31.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                playlist.name,
                color = LibraryText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                "${playlist.songs.size} tracks",
                color = LibraryMuted,
                fontSize = 11.sp
            )

            Text(
                "YOUR COLLECTION",
                color = LibraryViolet,
                fontSize = 8.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
        }

        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = "Open playlist",
            tint = LibraryMuted,
            modifier = Modifier.size(21.dp)
        )
    }
}

// ============================================================
// SECTION LABEL
// ============================================================

@Composable
private fun SectionLabel(
    title: String,
    subtitle: String
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            title,
            color = LibraryText,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.4.sp
        )

        Text(
            subtitle,
            color = LibraryMuted,
            fontSize = 10.sp
        )
    }
}

// ============================================================
// SMALL ACTION
// ============================================================

@Composable
private fun SmallTextAction(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                Color.White.copy(alpha = 0.07f)
            )
            .clickable(onClick = onClick)
            .padding(
                horizontal = 12.dp,
                vertical = 8.dp
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = LibraryCyan,
            modifier = Modifier.size(14.dp)
        )

        Text(
            text,
            color = LibraryCyan,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 0.8.sp
        )
    }
}

// ============================================================
// ROUND BUTTON
// ============================================================

@Composable
private fun RoundIconButton(
    icon: ImageVector,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(43.dp)
            .clip(CircleShape)
            .background(
                Color.White.copy(alpha = 0.07f)
            )
            .border(
                1.dp,
                Color.White.copy(alpha = 0.09f),
                CircleShape
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = LibraryText,
            modifier = Modifier.size(19.dp)
        )
    }
}

// ============================================================
// PERMISSION CARD
// ============================================================

@Composable
private fun PermissionCard(
    onRequest: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(27.dp))
            .background(
                Brush.linearGradient(
                    listOf(
                        Color(0xFF172A3B),
                        Color(0xFF111C2B)
                    )
                )
            )
            .border(
                1.dp,
                LibraryCyan.copy(alpha = 0.20f),
                RoundedCornerShape(27.dp)
            )
            .padding(21.dp),
        verticalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Box(
            modifier = Modifier
                .size(53.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(
                    LibraryCyan.copy(alpha = 0.13f)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                Icons.Rounded.FolderOpen,
                contentDescription = null,
                tint = LibraryCyan,
                modifier = Modifier.size(26.dp)
            )
        }

        Text(
            "Access your music",
            color = LibraryText,
            fontSize = 20.sp,
            fontWeight = FontWeight.Black
        )

        Text(
            "Allow Resolver to access audio files on your device so it can find and play your local music.",
            color = LibraryMuted,
            fontSize = 12.sp,
            lineHeight = 19.sp
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(LibraryCyan)
                .clickable(onClick = onRequest)
                .padding(
                    horizontal = 16.dp,
                    vertical = 13.dp
                ),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = null,
                tint = Color(0xFF07131B),
                modifier = Modifier.size(17.dp)
            )

            Spacer(Modifier.width(8.dp))

            Text(
                "ALLOW MUSIC ACCESS",
                color = Color(0xFF07131B),
                fontSize = 10.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 1.sp
            )
        }
    }
}

// ============================================================
// EMPTY STATE
// ============================================================

@Composable
private fun EmptyLibraryState(
    title: String,
    message: String,
    icon: ImageVector,
    accent: Color,
    actionText: String? = null,
    onAction: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(LibraryCard)
            .border(
                1.dp,
                Color.White.copy(alpha = 0.07f),
                RoundedCornerShape(26.dp)
            )
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Box(
            modifier = Modifier
                .size(65.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(29.dp)
            )
        }

        Text(
            title,
            color = LibraryText,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        Text(
            message,
            color = LibraryMuted,
            fontSize = 11.sp,
            lineHeight = 17.sp
        )

        if (actionText != null && onAction != null) {
            SmallTextAction(
                text = actionText.uppercase(),
                icon = Icons.Rounded.ArrowForward,
                onClick = onAction
            )
        }
    }
}

// ============================================================
// LOADING
// ============================================================

@Composable
private fun LoadingLibraryCard() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(LibraryCard)
            .padding(20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(13.dp)
    ) {
        Icon(
            Icons.Rounded.GraphicEq,
            contentDescription = null,
            tint = LibraryCyan,
            modifier = Modifier.size(25.dp)
        )

        Column(
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                "Scanning your music",
                color = LibraryText,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )

            Text(
                "Looking for audio files on this device...",
                color = LibraryMuted,
                fontSize = 10.sp
            )
        }
    }
}

// ============================================================
// MEDIA STORE
// ============================================================

private fun queryLocalAudio(
    context: Context
): List<Song> {
    val result = mutableListOf<Song>()

    val projection = arrayOf(
        MediaStore.Audio.Media._ID,
        MediaStore.Audio.Media.TITLE,
        MediaStore.Audio.Media.ARTIST
    )

    val selection =
        "${MediaStore.Audio.Media.IS_MUSIC} != 0"

    context.contentResolver.query(
        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
        projection,
        selection,
        null,
        "${MediaStore.Audio.Media.DATE_ADDED} DESC"
    )?.use { cursor ->

        val idCol = cursor.getColumnIndexOrThrow(
            MediaStore.Audio.Media._ID
        )

        val titleCol = cursor.getColumnIndexOrThrow(
            MediaStore.Audio.Media.TITLE
        )

        val artistCol = cursor.getColumnIndexOrThrow(
            MediaStore.Audio.Media.ARTIST
        )

        while (cursor.moveToNext() && result.size < 500) {
            val id = cursor.getLong(idCol)

            val contentUri = ContentUris.withAppendedId(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                id
            )

            result.add(
                Song(
                    id = contentUri.toString(),
                    title = cursor.getString(titleCol)
                        .orEmpty()
                        .ifBlank { "Local Track" },
                    artistLine = cursor.getString(artistCol)
                        .orEmpty()
                        .ifBlank { "Local Storage" },
                    artworkUrl = null
                )
            )
        }
    }

    return result
}
