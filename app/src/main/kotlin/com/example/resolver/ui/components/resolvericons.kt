package com.example.resolver.ui.components

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.QueueMusic
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class AppIcon {
    Home,
    Explore,
    Library,
    Search,
    Play,
    Pause,
    SkipNext,
    SkipPrev,
    Heart,
    HeartOutline,
    Shuffle,
    Repeat,
    RepeatOne,
    Equalizer,
    Queue,
    Lyrics,
    ChevronDown,
    MoreVert,
}

@Composable
fun ResolverIcon(
    icon: AppIcon,
    modifier: Modifier = Modifier,
    size: Dp = 24.dp,
    tint: Color = Color.White,
) {
    val image: ImageVector = when (icon) {
        AppIcon.Home -> Icons.Default.Home
        AppIcon.Explore -> Icons.Default.Explore
        AppIcon.Library -> Icons.Default.LibraryMusic
        AppIcon.Search -> Icons.Default.Search
        AppIcon.Play -> Icons.Default.PlayArrow
        AppIcon.Pause -> Icons.Default.Pause
        AppIcon.SkipNext -> Icons.Default.SkipNext
        AppIcon.SkipPrev -> Icons.Default.SkipPrevious
        AppIcon.Heart -> Icons.Default.Favorite
        AppIcon.HeartOutline -> Icons.Outlined.FavoriteBorder
        AppIcon.Shuffle -> Icons.Default.Shuffle
        AppIcon.Repeat -> Icons.Default.Repeat
        AppIcon.RepeatOne -> Icons.Default.RepeatOne
        AppIcon.Equalizer -> Icons.Default.Equalizer
        AppIcon.Queue -> Icons.Default.QueueMusic
        AppIcon.Lyrics -> Icons.Default.MusicNote
        AppIcon.ChevronDown -> Icons.Default.KeyboardArrowDown
        AppIcon.MoreVert -> Icons.Default.MoreVert
    }

    Icon(
        imageVector = image,
        contentDescription = icon.name,
        modifier = modifier.size(size),
        tint = tint,
    )
}
