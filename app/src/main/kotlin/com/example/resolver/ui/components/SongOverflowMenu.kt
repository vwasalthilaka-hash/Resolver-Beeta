package com.example.resolver.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.resolver.player.ResolverController
import com.example.resolver.player.Song

@Composable
fun SongOverflowMenu(
    song: Song,
    controller: ResolverController,
    showDelete: Boolean = false,
    onDelete: (() -> Unit)? = null,
) {
    var expanded by remember(song.id) { mutableStateOf(false) }
    val isLiked = song.id in controller.likedIds

    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.size(34.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.MoreVert,
                contentDescription = "Options",
                tint = Color.White.copy(alpha = 0.78f),
                modifier = Modifier.size(18.dp),
            )
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("Play Next") },
                onClick = {
                    expanded = false
                    controller.enqueueNext(song)
                },
            )
            DropdownMenuItem(
                text = { Text("Add to Queue") },
                onClick = {
                    expanded = false
                    controller.enqueueEnd(song)
                },
            )
            DropdownMenuItem(
                text = { Text(if (isLiked) "Unlike" else "Like") },
                onClick = {
                    expanded = false
                    controller.toggleLike(song.id)
                },
            )
            if (showDelete && onDelete != null) {
                DropdownMenuItem(
                    text = { Text("Delete") },
                    onClick = {
                        expanded = false
                        onDelete()
                    },
                )
            }
        }
    }
}
