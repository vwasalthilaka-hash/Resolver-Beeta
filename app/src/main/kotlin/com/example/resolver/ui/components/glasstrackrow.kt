package com.example.resolver.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.resolver.player.OfflineDownloadManager
import com.example.resolver.player.ResolverController
import com.example.resolver.player.Song
import com.example.resolver.ui.theme.NeonCyan
import com.example.resolver.ui.theme.SoftWarm
import com.example.resolver.ui.theme.TextPrimary
import com.example.resolver.ui.theme.TextSecondary
import kotlinx.coroutines.launch

@Composable
fun GlassTrackRow(
    song: Song,
    isActive: Boolean = false,
    onClick: () -> Unit,
    onMoreClick: () -> Unit = {},
    downloadProgress: Float? = OfflineDownloadManager.progressMap[song.id],
) {
    val downloading = downloadProgress != null && downloadProgress in 0f..0.999f

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        color = if (isActive) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.06f),
        border = BorderStroke(
            1.dp,
            if (isActive) SoftWarm.copy(alpha = 0.55f) else Color.White.copy(alpha = 0.12f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            CoverArt(
                videoId = song.id,
                artworkUrl = song.artworkUrl,
                contentDescription = song.title,
                modifier = Modifier.size(46.dp),
                radius = 12.dp,
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = song.title,
                    color = if (isActive) SoftWarm else TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artistLine.ifBlank { "Resolver" },
                    color = TextSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (downloading) {
                Text(
                    text = "${(downloadProgress * 100f).toInt()}%",
                    color = NeonCyan,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                )
            }

            IconButton(onClick = onMoreClick) {
                Icon(
                    imageVector = Icons.Default.MoreVert,
                    contentDescription = "More",
                    tint = TextSecondary,
                )
            }
        }
    }
}

@Composable
fun GlassTrackMenuButton(
    song: Song,
    controller: ResolverController,
    downloadProgress: Float? = OfflineDownloadManager.progressMap[song.id],
    onStartDownload: ((Song) -> Unit)? = null,
) {
    val scope = rememberCoroutineScope()
    val downloading = downloadProgress != null && downloadProgress in 0f..0.999f

    IconButton(
        enabled = !downloading,
        onClick = {
            if (onStartDownload != null) {
                onStartDownload(song)
            } else {
                scope.launch {
                    OfflineDownloadManager.downloadSong(song, song.artworkUrl)
                }
            }
        },
    ) {
        Icon(
            imageVector = Icons.Default.Download,
            contentDescription = "Download",
            tint = if (OfflineDownloadManager.isDownloaded(song.id)) NeonCyan else TextSecondary,
        )
    }
}

@Composable
fun GlassTrackMenuSheet(
    song: Song,
    controller: ResolverController,
    downloadProgress: Float? = OfflineDownloadManager.progressMap[song.id],
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val isLiked = controller.likedIds.contains(song.id)
    val downloading = downloadProgress != null && downloadProgress in 0f..0.999f
    val isDownloaded = OfflineDownloadManager.isDownloaded(song.id)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            color = Color(0xF0151824),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = song.title,
                    color = TextPrimary,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = song.artistLine.ifBlank { "Resolver" },
                    color = TextSecondary,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            controller.toggleLike(song.id)
                            onDismiss()
                        },
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.07f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (isLiked) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = null,
                            tint = SoftWarm,
                        )
                        Text(
                            text = if (isLiked) "Remove from Liked" else "Add to Liked",
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable {
                            val nextQueue = (controller.queue.toList() + song).distinctBy { it.id }
                            controller.playSong(song, playlist = nextQueue)
                            onDismiss()
                        },
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.07f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, tint = NeonCyan)
                        Text("Play Now & Queue", color = TextPrimary, fontWeight = FontWeight.SemiBold)
                    }
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(enabled = !downloading) {
                            scope.launch {
                                OfflineDownloadManager.downloadSong(song, song.artworkUrl)
                            }
                            onDismiss()
                        },
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White.copy(alpha = 0.07f),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, tint = NeonCyan)
                        Text(
                            text = when {
                                downloading -> "Downloading ${(downloadProgress * 100f).toInt()}%"
                                isDownloaded -> "Re-download Offline"
                                else -> "Download Offline"
                            },
                            color = TextPrimary,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
