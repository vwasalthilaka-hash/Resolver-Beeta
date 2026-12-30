package com.example.resolver.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DragIndicator
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.SwipeRight
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.resolver.player.OfflineDownloadManager
import com.example.resolver.player.ResolverController
import com.example.resolver.player.Song
import com.example.resolver.ui.components.CoverArt
import com.example.resolver.ui.components.GlassTrackMenuSheet

private val QueueBackground = Color(0xFF07090F)
private val QueueCard = Color(0xFF111722)
private val QueueText = Color(0xFFF6F8FC)
private val QueueMuted = Color(0xFF8995A8)
private val QueueCyan = Color(0xFF65DFFF)
private val QueueRed = Color(0xFFFF526F)

@Composable
fun QueueScreen(
    controller: ResolverController
) {
    var menuSong by remember { mutableStateOf<Song?>(null) }

    val listState = rememberLazyListState()
    val queueList = controller.queue.toList()

    fun moveTrack(fromIndex: Int, toIndex: Int) {
        val currentQueue = controller.queue.toMutableList()
        if (
            fromIndex !in currentQueue.indices ||
            toIndex !in currentQueue.indices ||
            fromIndex == toIndex
        ) return

        val movedSong = currentQueue.removeAt(fromIndex)
        currentQueue.add(toIndex, movedSong)

        controller.queue.clear()
        controller.queue.addAll(currentQueue)
    }

    fun deleteTrack(song: Song) {
        val currentQueue = controller.queue.toMutableList()
        val index = currentQueue.indexOfFirst { it.id == song.id }
        if (index == -1) return

        val removed = currentQueue.removeAt(index)
        if (currentQueue.isEmpty()) {
            controller.queue.clear()
            return
        }

        val current = controller.currentSong
        if (current?.id == removed.id) {
            val nextIndex = index.coerceAtMost(currentQueue.lastIndex)
            controller.playSong(currentQueue[nextIndex], playlist = currentQueue)
        } else {
            controller.queue.clear()
            controller.queue.addAll(currentQueue)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(QueueBackground)
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 18.dp,
                end = 18.dp,
                top = 22.dp,
                bottom = 195.dp
            ),
            verticalArrangement = Arrangement.spacedBy(11.dp)
        ) {
            item(key = "queue_header") {
                QueueHeader(queueList.size)
            }

            if (queueList.isEmpty()) {
                item(key = "queue_empty") {
                    EmptyQueueCard()
                }
            } else {
                item(key = "queue_section") {
                    QueueSectionLabel()
                }

                itemsIndexed(
                    items = queueList,
                    key = { _, song -> "queue_${song.id}" }
                ) { index, song ->
                    val isActive = controller.currentSong?.id == song.id
                    val downloadProgress = OfflineDownloadManager.progressMap[song.id]

                    QueueTrackCard(
                        song = song,
                        index = index,
                        queueIds = queueList.map { it.id },
                        isActive = isActive,
                        downloadProgress = downloadProgress,
                        listState = listState,
                        onMove = ::moveTrack,
                        onDelete = { deleteTrack(song) },
                        onClick = {
                            controller.playSong(song, playlist = controller.queue.toList())
                        },
                        onMoreClick = { menuSong = song }
                    )
                }

                item(key = "queue_footer") {
                    QueueFooter()
                }
            }
        }
    }

    menuSong?.let { song ->
        GlassTrackMenuSheet(
            song = song,
            controller = controller,
            downloadProgress = OfflineDownloadManager.progressMap[song.id],
            onDismiss = { menuSong = null }
        )
    }
}

@Composable
private fun QueueHeader(trackCount: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 9.dp),
        verticalArrangement = Arrangement.spacedBy(15.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    "YOUR LISTENING SESSION",
                    color = QueueCyan.copy(alpha = 0.85f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.sp
                )
                Text(
                    "Queue",
                    color = QueueText,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Black,
                    letterSpacing = (-1.3).sp
                )
                Text(
                    "Shape what comes next.",
                    color = QueueMuted,
                    fontSize = 12.sp
                )
            }

            Box(
                modifier = Modifier
                    .size(53.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(Color(0xFF17475B), Color(0xFF17263D))
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.QueueMusic,
                    contentDescription = null,
                    tint = QueueCyan,
                    modifier = Modifier.size(27.dp)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(19.dp))
                .background(QueueCard)
                .padding(horizontal = 15.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(31.dp)
                        .clip(CircleShape)
                        .background(QueueCyan.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.GraphicEq,
                        contentDescription = null,
                        tint = QueueCyan,
                        modifier = Modifier.size(17.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        "UP NEXT",
                        color = QueueText,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        "Your playback queue",
                        color = QueueMuted,
                        fontSize = 9.sp
                    )
                }
            }

            Text(
                "$trackCount TRACKS",
                color = QueueCyan,
                fontSize = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.8.sp
            )
        }
    }
}

@Composable
private fun QueueSectionLabel() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 3.dp, bottom = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "PLAYING ORDER",
            color = QueueMuted,
            fontSize = 9.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.5.sp
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                Icons.Rounded.SwipeRight,
                contentDescription = null,
                tint = QueueRed.copy(alpha = 0.85f),
                modifier = Modifier.size(14.dp)
            )
            Text(
                "SWIPE TO REMOVE",
                color = QueueMuted,
                fontSize = 8.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp
            )
        }
    }
}

@Composable
private fun QueueTrackCard(
    song: Song,
    index: Int,
    queueIds: List<String>,
    isActive: Boolean,
    downloadProgress: Float?,
    listState: LazyListState,
    onMove: (Int, Int) -> Unit,
    onDelete: () -> Unit,
    onClick: () -> Unit,
    onMoreClick: () -> Unit
) {
    var swipeOffset by remember(song.id) { mutableFloatStateOf(0f) }
    var dragging by remember(song.id) { mutableStateOf(false) }

    LaunchedEffect(song.id, index) {
        if (!dragging) swipeOffset = 0f
    }

    val animatedSwipe by animateFloatAsState(
        targetValue = swipeOffset,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 420f),
        label = "queueSwipe"
    )

    val cardScale by animateFloatAsState(
        targetValue = if (dragging) 1.025f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 500f),
        label = "queueDragScale"
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                translationX = animatedSwipe
                scaleX = cardScale
                scaleY = cardScale
            }
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .clip(RoundedCornerShape(23.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(QueueRed.copy(alpha = 0.95f), Color(0xFF9F263F))
                    )
                )
                .padding(start = 20.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                Text("REMOVE", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(23.dp))
                .pointerInput(song.id) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { _, dragAmount ->
                            swipeOffset = (swipeOffset + dragAmount).coerceIn(0f, size.width.toFloat())
                        },
                        onDragEnd = {
                            if (swipeOffset > size.width * 0.32f) {
                                swipeOffset = 0f
                                onDelete()
                            } else {
                                swipeOffset = 0f
                            }
                        },
                        onDragCancel = { swipeOffset = 0f }
                    )
                },
            shape = RoundedCornerShape(23.dp),
            color = if (isActive) Color(0xFF172735) else QueueCard,
            border = BorderStroke(
                1.dp,
                if (isActive) QueueCyan.copy(alpha = 0.48f) else Color.White.copy(alpha = 0.065f)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                if (isActive) QueueCyan.copy(alpha = 0.10f) else Color.White.copy(alpha = 0.018f),
                                Color.Transparent
                            )
                        )
                    )
                    .padding(start = 10.dp, end = 9.dp, top = 11.dp, bottom = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(29.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (dragging) QueueCyan.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.045f))
                        .pointerInput(song.id, index, queueIds) {
                            var currentIndex = index
                            var dragDistance = 0f

                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    dragging = true
                                    dragDistance = 0f
                                },
                                onDrag = { _, dragAmount ->
                                    dragDistance += dragAmount.y
                                    val sourceKey = "queue_${song.id}"
                                    val visibleItems = listState.layoutInfo.visibleItemsInfo
                                    val sourceItem = visibleItems.firstOrNull { it.key == sourceKey }

                                    if (sourceItem != null) {
                                        val draggedCenter = sourceItem.offset + sourceItem.size / 2 + dragDistance.toInt()
                                        val targetItem = visibleItems.firstOrNull { item ->
                                            item.key != sourceKey &&
                                                (item.key as? String)?.startsWith("queue_") == true &&
                                                draggedCenter >= item.offset &&
                                                draggedCenter <= item.offset + item.size
                                        }

                                        if (targetItem != null) {
                                            val targetId = (targetItem.key as String).removePrefix("queue_")
                                            val targetIndex = queueIds.indexOf(targetId)
                                            if (targetIndex in queueIds.indices && targetIndex != currentIndex) {
                                                onMove(currentIndex, targetIndex)
                                                currentIndex = targetIndex
                                                dragDistance = 0f
                                            }
                                        }
                                    }
                                },
                                onDragEnd = { dragging = false },
                                onDragCancel = { dragging = false }
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        Icons.Rounded.DragIndicator,
                        contentDescription = "Long press to reorder",
                        tint = if (dragging) QueueCyan else QueueMuted,
                        modifier = Modifier.size(19.dp)
                    )
                }

                CoverArt(
                    videoId = song.id,
                    artworkUrl = song.artworkUrl,
                    contentDescription = song.title,
                    modifier = Modifier.size(51.dp),
                    radius = 14.dp
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onClick),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        song.title,
                        color = if (isActive) QueueCyan else QueueText,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        song.artistLine.ifBlank { "Unknown artist" },
                        color = QueueMuted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isActive) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = QueueCyan, modifier = Modifier.size(12.dp))
                            Text("NOW PLAYING", color = QueueCyan, fontSize = 8.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 0.8.sp)
                        }
                    }
                }

                if (downloadProgress != null && downloadProgress in 0f..0.999f) {
                    Text(
                        "${(downloadProgress * 100f).toInt()}%",
                        color = QueueCyan,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onMoreClick),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.MoreHoriz, contentDescription = "Track options", tint = QueueMuted, modifier = Modifier.size(21.dp))
                }
            }
        }
    }
}

@Composable
private fun EmptyQueueCard() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 15.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(QueueCard)
            .padding(horizontal = 25.dp, vertical = 35.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(RoundedCornerShape(23.dp))
                .background(QueueCyan.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = QueueCyan, modifier = Modifier.size(31.dp))
        }
        Text("Your queue is empty", color = QueueText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(
            "Add tracks from Home, Search or Now Playing. Your next listening session starts here.",
            color = QueueMuted,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun QueueFooter() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 9.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "HOLD THE HANDLE TO REORDER",
            color = QueueMuted.copy(alpha = 0.65f),
            fontSize = 8.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.1.sp
        )
    }
}
