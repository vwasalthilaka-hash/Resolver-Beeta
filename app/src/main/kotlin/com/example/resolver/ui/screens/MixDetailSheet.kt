package com.example.resolver.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.resolver.player.MadeForYouMix
import com.example.resolver.player.ResolverController
import com.example.resolver.player.Song
import com.example.resolver.ui.components.TrackRow
import com.example.resolver.ui.theme.BgBottom
import com.example.resolver.ui.theme.NeonViolet
import com.example.resolver.ui.theme.SoftWarm
import com.example.resolver.ui.theme.TextMuted
import com.example.resolver.ui.theme.TextPrimary
import com.example.resolver.ui.theme.TextSecondary

@Composable
fun MixDetailSheet(
    mix: MadeForYouMix,
    controller: ResolverController,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(mix.id, mix.query) {
        if (mix.query.isNotBlank()) {
            controller.search(mix.query)
        }
    }

    val tracks: List<Song> = controller.searchResults.distinctBy { it.id }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(BgBottom)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = mix.tag.uppercase(),
                        color = SoftWarm,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                    )
                    Text(
                        text = mix.title,
                        color = TextPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = mix.subtitle,
                        color = TextSecondary,
                        fontSize = 12.sp,
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close mix",
                        tint = TextMuted,
                    )
                }
            }

            if (tracks.isNotEmpty()) {
                Button(
                    onClick = {
                        controller.playSong(tracks.first(), playlist = tracks)
                        onDismiss()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = NeonViolet),
                ) {
                    Text("Play Mix", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(10.dp))
            } else if (controller.isLoading) {
                CircularProgressIndicator(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .padding(vertical = 18.dp),
                    color = NeonViolet,
                )
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(tracks, key = { song -> song.id }) { song ->
                    TrackRow(
                        song = song,
                        isActive = controller.currentSong?.id == song.id,
                        onClick = {
                            controller.playSong(song, playlist = tracks)
                            onDismiss()
                        },
                        onMoreClick = { controller.enqueueNext(song) },
                    )
                }
            }
        }
    }
}
