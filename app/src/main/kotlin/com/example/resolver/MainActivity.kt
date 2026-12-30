package com.example.resolver

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesomeMosaic
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.resolver.network.ResolverUpdatePrompt
import com.example.resolver.player.OfflineDownloadManager
import com.example.resolver.player.PlaybackService
import com.example.resolver.player.PlayerConnection
import com.example.resolver.player.ResolverController
import com.example.resolver.player.Song
import com.example.resolver.ui.components.CoverArt
import com.example.resolver.ui.player.LyricsStage
import com.example.resolver.ui.player.NowPlayingSheet
import com.example.resolver.ui.screens.ExploreScreen
import com.example.resolver.ui.screens.HomeScreen
import com.example.resolver.ui.screens.LibraryScreen
import com.example.resolver.ui.screens.QueueScreen
import com.example.resolver.ui.screens.SearchScreen
import com.example.resolver.ui.screens.SettingsScreen
import com.example.resolver.ui.theme.BgBottom
import com.example.resolver.ui.theme.SoftWarm
import com.example.resolver.ui.theme.TextPrimary
import com.example.resolver.ui.theme.TextSecondary
import java.util.Calendar
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

val LocalResolverDarkMode = compositionLocalOf { true }

private val DarkPalette5 = listOf(
    Color(0xFF22D3EE), // Cyan
    Color(0xFF8B5CF6), // Violet
    Color(0xFFF43F5E), // Rose
    Color(0xFF10B981), // Emerald
    Color(0xFFF59E0B), // Amber
)

private data class NavTab(
    val label: String,
    val icon: ImageVector,
)

private data class ActiveMixPayload(
    val title: String,
    val tracks: List<Song>,
)

private data class UserAccountState(
    val name: String = "",
    val playedSongIds: List<String> = emptyList(),
    val likedSongIds: List<String> = emptyList(),
)

private object ResolverAccountStore {
    private const val PREFS_NAME = "resolver_account_prefs"
    private const val KEY_USERS_JSON = "users_map_json"
    private const val KEY_ACTIVE_USER = "active_user_name"

    fun getActiveUserName(context: Context): String =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_ACTIVE_USER, "")
            .orEmpty()

    fun loadUser(context: Context, name: String): UserAccountState {
        val clean = name.trim()
        if (clean.isEmpty()) return UserAccountState()
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_USERS_JSON, "{}") ?: "{}"
        val root = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
        val obj = root.optJSONObject(clean) ?: return UserAccountState(name = clean)

        fun readList(key: String): List<String> {
            val arr = obj.optJSONArray(key) ?: JSONArray()
            return buildList {
                for (i in 0 until arr.length()) {
                    val v = arr.optString(i)
                    if (v.isNotBlank()) add(v)
                }
            }
        }

        return UserAccountState(
            name = clean,
            playedSongIds = readList("played"),
            likedSongIds = readList("liked"),
        )
    }

    fun saveUser(context: Context, state: UserAccountState) {
        val clean = state.name.trim()
        if (clean.isEmpty()) return
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_USERS_JSON, "{}") ?: "{}"
        val root = runCatching { JSONObject(raw) }.getOrElse { JSONObject() }

        val obj = JSONObject().apply {
            put("played", JSONArray(state.playedSongIds.distinct().takeLast(200)))
            put("liked", JSONArray(state.likedSongIds.distinct().takeLast(200)))
        }
        root.put(clean, obj)

        prefs.edit()
            .putString(KEY_ACTIVE_USER, clean)
            .putString(KEY_USERS_JSON, root.toString())
            .apply()
    }
}

fun resolverGreeting(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String =
    when (hourOfDay) {
        in 0..11 -> "Good morning"
        in 12..15 -> "Good afternoon"
        in 16..18 -> "Good evening"
        else -> "Good night"
    }

private val ResolverDarkColors = darkColorScheme(
    primary = Color(0xFFF2F3F7),
    secondary = Color(0xFFC8CDD8),
    tertiary = Color(0xFF9EA5B4),
    background = BgBottom,
    surface = Color(0xFF14161B),
    onPrimary = Color(0xFF111318),
    onBackground = Color(0xFFF5F6F8),
    onSurface = Color(0xFFF5F6F8),
)

private val ResolverLightColors = lightColorScheme(
    primary = Color(0xFF181B22),
    secondary = Color(0xFF535B6B),
    tertiary = Color(0xFF7B8394),
    background = Color(0xFFF4F5F7),
    surface = Color.White,
    onPrimary = Color.White,
    onBackground = Color(0xFF171923),
    onSurface = Color(0xFF171923),
)

@Composable
private fun isResolverDark() = LocalResolverDarkMode.current

@Composable
private fun dockPrimary(): Color =
    if (isResolverDark()) Color(0xFFF4F5F8) else Color(0xFF181B22)

@Composable
private fun dockMuted(): Color =
    if (isResolverDark()) Color(0xFF9AA1AF) else Color(0xFF6B7280)

@Composable
private fun frostSurface(): Color =
    if (isResolverDark()) Color(0xFF1B1E25) else Color(0xFFF7F8FA)

@Composable
private fun frostSurfaceSubtle(): Brush =
    if (isResolverDark()) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.065f),
                Color.White.copy(alpha = 0.015f),
                Color.Black.copy(alpha = 0.14f),
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.90f),
                Color.White.copy(alpha = 0.35f),
                Color(0xFF0F172A).copy(alpha = 0.03f),
            )
        )
    }

@Composable
private fun frostEdge(): Brush =
    if (isResolverDark()) {
        Brush.verticalGradient(
            listOf(
                Color.White.copy(alpha = 0.22f),
                Color.White.copy(alpha = 0.08f),
                Color.White.copy(alpha = 0.04f),
            )
        )
    } else {
        Brush.verticalGradient(
            listOf(
                Color.White,
                Color(0xFFCBD2DC).copy(alpha = 0.70f),
                Color(0xFFB5BDCB).copy(alpha = 0.55f),
            )
        )
    }

@Composable
private fun frostTopSpecular(): Brush =
    Brush.horizontalGradient(
        listOf(
            Color.Transparent,
            Color.White.copy(alpha = if (isResolverDark()) 0.26f else 0.92f),
            Color.Transparent,
        )
    )

@Composable
private fun FrostPanel(
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(28.dp),
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .shadow(
                elevation = if (isResolverDark()) 18.dp else 14.dp,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = if (isResolverDark()) 0.55f else 0.12f),
                spotColor = Color.Black.copy(alpha = if (isResolverDark()) 0.45f else 0.10f),
            )
            .clip(shape)
            .background(frostSurface())
            .background(frostSurfaceSubtle())
            .border(BorderStroke(0.9.dp, frostEdge()), shape),
    ) {
        Box(
            Modifier
                .fillMaxWidth(0.72f)
                .height(0.8.dp)
                .align(Alignment.TopCenter)
                .background(frostTopSpecular())
        )
        content()
    }
}

@Composable
private fun FrostButton(
    icon: ImageVector,
    description: String,
    size: Dp = 50.dp,
    iconSize: Dp = 21.dp,
    onClick: () -> Unit,
) {
    FrostPanel(
        modifier = Modifier.size(size),
        shape = RoundedCornerShape(50),
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                tint = dockPrimary(),
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
private fun FrostPlayButton(
    isPlaying: Boolean,
    compact: Boolean,
    onClick: () -> Unit,
) {
    val buttonSize = if (compact) 36.dp else 40.dp
    val bgColor = if (isResolverDark()) {
        Color.White.copy(alpha = 0.11f)
    } else {
        Color(0xFF181B22).copy(alpha = 0.08f)
    }

    Box(
        modifier = Modifier
            .size(buttonSize)
            .clip(CircleShape)
            .background(bgColor)
            .border(
                width = 0.6.dp,
                color = if (isResolverDark()) Color.White.copy(alpha = 0.16f) else Color.Black.copy(alpha = 0.08f),
                shape = CircleShape,
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        AnimatedContent(
            targetState = isPlaying,
            transitionSpec = {
                (fadeIn(tween(150)) + scaleIn(initialScale = 0.78f))
                    .togetherWith(fadeOut(tween(120)) + scaleOut(targetScale = 0.78f))
            },
            label = "playPauseIcon",
        ) { playing ->
            Icon(
                imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (playing) "Pause" else "Play",
                tint = dockPrimary(),
                modifier = Modifier.size(if (compact) 20.dp else 22.dp),
            )
        }
    }
}

@Composable
private fun FrostMiniPlayer(
    song: Song?,
    isPlaying: Boolean,
    compact: Boolean,
    onOpen: () -> Unit,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val height = if (compact) 50.dp else 58.dp
    val artSize = if (compact) 36.dp else 42.dp

    FrostPanel(
        modifier = modifier.height(height),
        shape = RoundedCornerShape(if (compact) 25.dp else 24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    enabled = song != null,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onOpen,
                )
                .padding(horizontal = if (compact) 7.dp else 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (song != null) {
                val localTrack =
                    song.id.startsWith("content://") ||
                        song.id.startsWith("file://") ||
                        song.id.startsWith("/")

                CoverArt(
                    videoId = song.id,
                    artworkUrl = if (localTrack) null else song.artworkUrl,
                    contentDescription = song.title,
                    modifier = Modifier.size(artSize),
                    radius = if (compact) 18.dp else 12.dp,
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = song.title,
                        color = dockPrimary(),
                        fontSize = if (compact) 12.5.sp else 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )

                    if (!compact) {
                        Spacer(Modifier.height(1.dp))
                        Text(
                            text = song.artistLine.ifBlank { "Resolver" },
                            color = dockMuted(),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .weight(1f),
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = "Resolver",
                        color = dockPrimary(),
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    )

                    if (!compact) {
                        Text(
                            text = "Ready when you are",
                            color = dockMuted(),
                            fontSize = 10.5.sp,
                        )
                    }
                }
            }

            FrostPlayButton(
                isPlaying = isPlaying,
                compact = compact,
                onClick = onPlay,
            )
        }
    }
}

@Composable
private fun FrostNavigation(
    tabs: List<NavTab>,
    selectedTab: Int,
    onSelect: (Int) -> Unit,
) {
    val haptic = LocalHapticFeedback.current

    val visibleTabs = remember(tabs) {
        tabs.mapIndexedNotNull { index, tab ->
            if (tab.label == "Search") null else index to tab
        }
    }

    val selectedPosition = visibleTabs.indexOfFirst { it.first == selectedTab }

    FrostPanel(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp),
        shape = RoundedCornerShape(29.dp),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
        ) {
            val slotWidth = maxWidth / visibleTabs.size.toFloat()
            val indicatorTarget = if (selectedPosition >= 0) {
                slotWidth * selectedPosition + 3.dp
            } else {
                (-100).dp
            }

            val indicatorOffset by animateDpAsState(
                targetValue = indicatorTarget,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = 390f),
                label = "navIndicatorPosition",
            )

            val indicatorWidth = (slotWidth - 6.dp).coerceAtLeast(24.dp)

            if (selectedPosition >= 0) {
                Box(
                    modifier = Modifier
                        .offset(x = indicatorOffset)
                        .width(indicatorWidth)
                        .height(50.dp)
                        .align(Alignment.CenterStart)
                        .clip(RoundedCornerShape(24.dp))
                        .background(
                            if (isResolverDark()) Color.White.copy(alpha = 0.11f)
                            else Color(0xFF181B22).copy(alpha = 0.08f)
                        )
                        .border(
                            0.7.dp,
                            if (isResolverDark()) Color.White.copy(alpha = 0.16f)
                            else Color.White.copy(alpha = 0.90f),
                            RoundedCornerShape(24.dp),
                        )
                )
            }

            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                visibleTabs.forEach { (realIndex, tab) ->
                    val selected = selectedTab == realIndex

                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 0.96f,
                        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
                        label = "navIconScale_$realIndex",
                    )

                    val iconTint by animateColorAsState(
                        targetValue = if (selected) dockPrimary() else dockMuted(),
                        animationSpec = tween(220),
                        label = "navIconTint_$realIndex",
                    )

                    val labelTint by animateColorAsState(
                        targetValue = if (selected) dockPrimary() else dockMuted().copy(alpha = 0.85f),
                        animationSpec = tween(220),
                        label = "navLabelTint_$realIndex",
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxSize()
                            .clip(RoundedCornerShape(24.dp))
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                            ) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelect(realIndex)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                tint = iconTint,
                                modifier = Modifier
                                    .size(20.dp)
                                    .graphicsLayer {
                                        scaleX = iconScale
                                        scaleY = iconScale
                                    },
                            )

                            Spacer(Modifier.height(2.dp))

                            Text(
                                text = tab.label,
                                color = labelTint,
                                fontSize = 9.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResolverMorphDock(
    tabs: List<NavTab>,
    selectedTab: Int,
    compact: Boolean,
    song: Song?,
    isPlaying: Boolean,
    onSelect: (Int) -> Unit,
    onExpandFromCompact: () -> Unit,
    onOpenPlayer: () -> Unit,
    onPlay: () -> Unit,
    onSearch: () -> Unit,
    onOpenRapido: () -> Unit,
) {
    val animatedHeight by animateDpAsState(
        targetValue = if (compact) 52.dp else 124.dp,
        animationSpec = spring(dampingRatio = 0.84f, stiffness = 320f),
        label = "dockMorphHeight",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(animatedHeight),
        contentAlignment = Alignment.BottomCenter,
    ) {
        AnimatedContent(
            targetState = compact,
            transitionSpec = {
                if (targetState) {
                    (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                        slideInVertically(spring(0.84f, 340f)) { it / 3 } +
                        scaleIn(initialScale = 0.94f, animationSpec = tween(260)))
                        .togetherWith(
                            fadeOut(tween(150)) +
                                scaleOut(targetScale = 0.96f, animationSpec = tween(180))
                        )
                } else {
                    (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                        slideInVertically(spring(0.82f, 320f)) { it / 2 } +
                        scaleIn(initialScale = 0.95f, animationSpec = tween(280)))
                        .togetherWith(
                            fadeOut(tween(140)) +
                                scaleOut(targetScale = 0.96f, animationSpec = tween(160))
                        )
                }
            },
            label = "dockContentMorph",
        ) { compactState ->
            if (compactState) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FrostButton(
                        icon = Icons.Rounded.Home,
                        description = "Expand Home Bar",
                        size = 50.dp,
                        iconSize = 21.dp,
                        onClick = onExpandFromCompact,
                    )

                    FrostMiniPlayer(
                        song = song,
                        isPlaying = isPlaying,
                        compact = true,
                        onOpen = onOpenPlayer,
                        onPlay = onPlay,
                        modifier = Modifier.weight(1f),
                    )

                    FrostButton(
                        icon = Icons.Rounded.Bolt,
                        description = "Rapido",
                        size = 50.dp,
                        iconSize = 20.dp,
                        onClick = onOpenRapido,
                    )

                    FrostButton(
                        icon = Icons.Rounded.Search,
                        description = "Search",
                        size = 50.dp,
                        iconSize = 21.dp,
                        onClick = onSearch,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FrostMiniPlayer(
                        song = song,
                        isPlaying = isPlaying,
                        compact = false,
                        onOpen = onOpenPlayer,
                        onPlay = onPlay,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.weight(1f)) {
                            FrostNavigation(
                                tabs = tabs,
                                selectedTab = selectedTab,
                                onSelect = onSelect,
                            )
                        }

                        FrostButton(
                            icon = Icons.Rounded.Bolt,
                            description = "Rapido",
                            size = 58.dp,
                            iconSize = 21.dp,
                            onClick = onOpenRapido,
                        )

                        FrostButton(
                            icon = Icons.Rounded.Search,
                            description = "Search",
                            size = 58.dp,
                            iconSize = 22.dp,
                            onClick = onSearch,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountNameBlurDialog(
    initialName: String,
    onConfirm: (String) -> Unit,
) {
    var draft by rememberSaveable(initialName) { mutableStateOf(initialName) }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.58f)),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp),
                shape = RoundedCornerShape(28.dp),
                color = Color(0xFF141822),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Text(
                        text = "WELCOME TO RESOLVER",
                        color = Color(0xFF65DFFF),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 1.6.sp,
                    )
                    Text(
                        text = "Enter your name",
                        color = Color(0xFFF6F8FC),
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Black,
                    )
                    Text(
                        text = "Your played tracks and likes stay saved under your profile.",
                        color = Color(0xFF9AA1AF),
                        fontSize = 12.sp,
                    )
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        singleLine = true,
                        placeholder = { Text("e.g. Vibhu") },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            val clean = draft.trim()
                            if (clean.isNotEmpty()) onConfirm(clean)
                        },
                        enabled = draft.trim().isNotEmpty(),
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF65DFFF),
                            contentColor = Color(0xFF0A0E14),
                        ),
                    ) {
                        Text("Continue", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun RapidoSheet(
    controller: ResolverController,
    onDismiss: () -> Unit,
) {
    val tracks = remember(controller.queue, controller.madeForYouFresh) {
        (controller.queue + controller.madeForYouFresh).distinctBy { it.id }.take(12)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF131722),
            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Rapido Queue",
                        color = Color(0xFFF6F8FC),
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                    )
                    Text(
                        text = "Close",
                        color = Color(0xFF65DFFF),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onDismiss)
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }

                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(tracks, key = { it.id }) { song ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable {
                                    controller.playSong(song, playlist = tracks)
                                    onDismiss()
                                },
                            shape = RoundedCornerShape(16.dp),
                            color = Color.White.copy(alpha = 0.06f),
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                CoverArt(
                                    videoId = song.id,
                                    artworkUrl = song.artworkUrl,
                                    contentDescription = song.title,
                                    modifier = Modifier.size(42.dp),
                                    radius = 10.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = song.title,
                                        color = Color(0xFFF6F8FC),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = song.artistLine.ifBlank { "Resolver" },
                                        color = Color(0xFF9AA1AF),
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ResolverAnimatedBackdrop(
    selectedTab: Int,
    darkTheme: Boolean,
    blurBackdrop: Boolean = false,
) {
    val transition = rememberInfiniteTransition(label = "ambientMotion")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(11000, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ambientPhase",
    )

    // 5-color palette that shifts smoothly whenever selectedTab changes
    val baseIdx = selectedTab.mod(DarkPalette5.size)
    val c1Target = DarkPalette5[baseIdx]
    val c2Target = DarkPalette5[(baseIdx + 1) % DarkPalette5.size]
    val c3Target = DarkPalette5[(baseIdx + 2) % DarkPalette5.size]
    val c4Target = DarkPalette5[(baseIdx + 3) % DarkPalette5.size]
    val c5Target = DarkPalette5[(baseIdx + 4) % DarkPalette5.size]

    val c1 by animateColorAsState(c1Target, tween(850, easing = FastOutSlowInEasing), label = "c1")
    val c2 by animateColorAsState(c2Target, tween(1050, easing = FastOutSlowInEasing), label = "c2")
    val c3 by animateColorAsState(c3Target, tween(1250, easing = FastOutSlowInEasing), label = "c3")
    val c4 by animateColorAsState(c4Target, tween(1450, easing = FastOutSlowInEasing), label = "c4")
    val c5 by animateColorAsState(c5Target, tween(1650, easing = FastOutSlowInEasing), label = "c5")

    val base = if (darkTheme) Color(0xFF07090F) else Color(0xFFF3F5F8)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .then(if (blurBackdrop) Modifier.blur(18.dp) else Modifier)
            .background(base)
            .then(
                if (darkTheme) {
                    Modifier
                        .background(
                            Brush.radialGradient(
                                colors = listOf(c1.copy(alpha = 0.24f), Color.Transparent),
                                center = Offset(
                                    x = 420f + cos(phase) * 320f,
                                    y = 280f + sin(phase) * 260f,
                                ),
                                radius = 780f,
                            )
                        )
                        .background(
                            Brush.radialGradient(
                                colors = listOf(c2.copy(alpha = 0.20f), Color.Transparent),
                                center = Offset(
                                    x = 760f - sin(phase * 0.8f) * 360f,
                                    y = 640f + cos(phase * 0.9f) * 320f,
                                ),
                                radius = 840f,
                            )
                        )
                        .background(
                            Brush.radialGradient(
                                colors = listOf(c3.copy(alpha = 0.16f), Color.Transparent),
                                center = Offset(
                                    x = 240f + sin(phase * 1.1f) * 280f,
                                    y = 1120f - cos(phase * 0.7f) * 260f,
                                ),
                                radius = 720f,
                            )
                        )
                        .background(
                            Brush.radialGradient(
                                colors = listOf(c4.copy(alpha = 0.14f), Color.Transparent),
                                center = Offset(
                                    x = 840f + cos(phase * 0.6f) * 240f,
                                    y = 1380f + sin(phase * 1.2f) * 220f,
                                ),
                                radius = 690f,
                            )
                        )
                        .background(
                            Brush.radialGradient(
                                colors = listOf(c5.copy(alpha = 0.12f), Color.Transparent),
                                center = Offset(
                                    x = 520f - cos(phase * 1.3f) * 260f,
                                    y = 480f - sin(phase * 0.5f) * 220f,
                                ),
                                radius = 640f,
                            )
                        )
                } else {
                    Modifier.background(
                        Brush.radialGradient(
                            colors = listOf(c1.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(
                                x = 360f + cos(phase) * 240f,
                                y = 320f + sin(phase) * 220f,
                            ),
                            radius = 780f,
                        )
                    )
                }
            ),
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        OfflineDownloadManager.init(applicationContext)
        PlaybackService.loadDislikedIds(applicationContext)
        enableEdgeToEdge()

        setContent {
            val systemDark = isSystemInDarkTheme()
            var darkTheme by rememberSaveable { mutableStateOf(systemDark) }

            CompositionLocalProvider(LocalResolverDarkMode provides darkTheme) {
                MaterialTheme(
                    colorScheme = if (darkTheme) ResolverDarkColors else ResolverLightColors
                ) {
                    ResolverAppRoot(
                        darkTheme = darkTheme,
                        onThemeChange = { darkTheme = it },
                    )
                }
            }
        }
    }
}

@Composable
private fun ResolverAppRoot(
    darkTheme: Boolean,
    onThemeChange: (Boolean) -> Unit,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val connection = remember { PlayerConnection(context) }
    val controller: ResolverController = connection.controller

    var accountState by remember {
        val activeName = ResolverAccountStore.getActiveUserName(context)
        mutableStateOf(ResolverAccountStore.loadUser(context, activeName))
    }
    var showAccountNameDialog by remember {
        mutableStateOf(accountState.name.isBlank())
    }

    LaunchedEffect(controller.currentSong?.id) {
        val songId = controller.currentSong?.id ?: return@LaunchedEffect
        val name = accountState.name
        if (name.isNotBlank() && songId !in accountState.playedSongIds) {
            val updated = accountState.copy(playedSongIds = accountState.playedSongIds + songId)
            accountState = updated
            ResolverAccountStore.saveUser(context, updated)
        }
    }

    DisposableEffect(connection) {
        connection.connect()
        PlaybackService.onNextRequested = {
            val q = controller.queue.toList()
            val cur = controller.currentSong
            val idx = q.indexOfFirst { it.id == cur?.id }
            val nextSong = if (idx >= 0 && idx + 1 < q.size) q[idx + 1] else q.firstOrNull()
            if (nextSong != null) {
                controller.playSong(nextSong, playlist = q)
            }
        }
        PlaybackService.onSongDisliked = { dislikedId ->
            controller.queue.removeAll { it.id == dislikedId }
            controller.madeForYouFresh.removeAll { it.id == dislikedId }
            controller.madeForYouShift.removeAll { it.id == dislikedId }
        }
        PlaybackService.onLikeSeedRequested = { _, _, _ ->
            val likedId = controller.currentSong?.id
            if (likedId != null && accountState.name.isNotBlank()) {
                val updated = accountState.copy(likedSongIds = accountState.likedSongIds + likedId)
                accountState = updated
                ResolverAccountStore.saveUser(context, updated)
            }
            controller.refreshHomeMixes(forceFresh = true)
        }
        onDispose {
            PlaybackService.onNextRequested = null
            PlaybackService.onSongDisliked = null
            PlaybackService.onLikeSeedRequested = null
        }
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }

    var showNowPlaying by remember { mutableStateOf(false) }
    var showLyricsDialog by remember { mutableStateOf(false) }
    var lyricsVisible by remember { mutableStateOf(false) }
    var lyricsClosing by remember { mutableStateOf(false) }
    var showRapidoSheet by remember { mutableStateOf(false) }

    var activeMix by remember { mutableStateOf<ActiveMixPayload?>(null) }
    var mixVisible by remember { mutableStateOf(false) }

    var collapseProgress by remember { mutableFloatStateOf(0f) }
    val collapseDistance = with(density) { 190.dp.toPx() }

    val homeScrollConnection = remember(collapseDistance) {
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (selectedTab == 0 && !showNowPlaying && !showLyricsDialog) {
                    val movement = -available.y / collapseDistance
                    collapseProgress = (collapseProgress + movement).coerceIn(0f, 1f)
                }
                return Offset.Zero
            }
        }
    }

    val isSearchTab = selectedTab == 4
    val compactDock = selectedTab == 0 && collapseProgress >= 0.52f

    val tabs = remember {
        listOf(
            NavTab("Home", Icons.Rounded.Home),
            NavTab("Explore", Icons.Rounded.AutoAwesomeMosaic),
            NavTab("Queue", Icons.Rounded.QueueMusic),
            NavTab("Library", Icons.Rounded.LibraryMusic),
            NavTab("Search", Icons.Rounded.Search),
            NavTab("Settings", Icons.Rounded.Tune),
        )
    }

    fun closeMix() {
        if (mixVisible) {
            mixVisible = false
            scope.launch {
                delay(240)
                activeMix = null
            }
        }
    }

    BackHandler(
        enabled = showRapidoSheet || activeMix != null || showLyricsDialog || showNowPlaying || selectedTab != 0
    ) {
        when {
            showRapidoSheet -> showRapidoSheet = false
            activeMix != null -> closeMix()
            showLyricsDialog && !lyricsClosing -> {
                lyricsClosing = true
                lyricsVisible = false
                scope.launch {
                    delay(260)
                    showLyricsDialog = false
                    showNowPlaying = true
                    lyricsClosing = false
                }
            }
            showNowPlaying -> showNowPlaying = false
            selectedTab != 0 -> selectedTab = 0
        }
    }

    val startMusic: () -> Unit = {
        if (controller.currentSong != null) {
            controller.togglePlayPause()
        } else {
            scope.launch {
                val queuedSong = controller.queue.firstOrNull { !PlaybackService.isDisliked(it.id) }
                if (queuedSong != null) {
                    controller.playSong(queuedSong, playlist = controller.queue.toList())
                } else {
                    controller.searchResults.clear()
                    controller.search("popular songs")

                    var attempts = 0
                    var foundSong: Song? = null
                    var foundPlaylist: List<Song> = emptyList()

                    while (attempts < 60 && foundSong == null) {
                        delay(250)
                        val results = controller.searchResults.filterNot { PlaybackService.isDisliked(it.id) }
                        if (results.isNotEmpty()) {
                            foundPlaylist = results
                            foundSong = results.first()
                        }
                        attempts++
                    }

                    if (foundSong != null) {
                        controller.playSong(foundSong, playlist = foundPlaylist)
                    }
                }
            }
        }
    }

    val rootBackground = if (darkTheme) BgBottom else Color(0xFFF3F5F8)

    Box(modifier = Modifier.fillMaxSize()) {
        ResolverAnimatedBackdrop(
            selectedTab = selectedTab,
            darkTheme = darkTheme,
            blurBackdrop = showAccountNameDialog,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(homeScrollConnection),
        ) {
            AnimatedContent(
                targetState = selectedTab,
                transitionSpec = {
                    (fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(340, easing = FastOutSlowInEasing)) { it / 28 } +
                        scaleIn(initialScale = 0.988f, animationSpec = tween(320)))
                        .togetherWith(
                            fadeOut(tween(160)) +
                                slideOutVertically(tween(200)) { -it / 36 } +
                                scaleOut(targetScale = 0.992f, animationSpec = tween(180))
                        )
                },
                label = "mainDestinationTransition",
            ) { destination ->
                Box(modifier = Modifier.fillMaxSize()) {
                    when (destination) {
                        0 -> HomeScreen(
                            controller = controller,
                            onOpenSearch = { selectedTab = 4 },
                            onOpenMix = { title, tracks ->
                                activeMix = ActiveMixPayload(title = title, tracks = tracks)
                                mixVisible = true
                            },
                        )

                        1 -> ExploreScreen(
                            controller = controller,
                            onSearchMood = { moodQuery ->
                                searchQuery = moodQuery
                                controller.search(moodQuery)
                                selectedTab = 4
                            },
                        )

                        2 -> QueueScreen(controller = controller)
                        3 -> LibraryScreen(controller = controller)
                        4 -> SearchScreen(
                            controller = controller,
                            query = searchQuery,
                            onQueryChange = { searchQuery = it },
                            onNavigateHome = {
                                collapseProgress = 0f
                                selectedTab = 0
                            },
                        )

                        else -> SettingsScreen(
                            controller = controller,
                            darkTheme = darkTheme,
                            onThemeChange = onThemeChange,
                        )
                    }
                }
            }
        }

        if (!isSearchTab) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) {
                ResolverMorphDock(
                    tabs = tabs,
                    selectedTab = selectedTab,
                    compact = compactDock,
                    song = controller.currentSong,
                    isPlaying = controller.isPlaying,
                    onSelect = { index ->
                        if (index in tabs.indices) selectedTab = index
                    },
                    onExpandFromCompact = {
                        collapseProgress = 0f
                        selectedTab = 0
                    },
                    onOpenPlayer = { showNowPlaying = true },
                    onPlay = startMusic,
                    onSearch = { selectedTab = 4 },
                    onOpenRapido = { showRapidoSheet = true },
                )
            }
        }
    }

    if (!showAccountNameDialog) {
        ResolverUpdatePrompt()
    }

    if (showAccountNameDialog) {
        AccountNameBlurDialog(
            initialName = accountState.name,
            onConfirm = { enteredName ->
                val loaded = ResolverAccountStore.loadUser(context, enteredName).copy(name = enteredName)
                ResolverAccountStore.saveUser(context, loaded)
                accountState = loaded
                showAccountNameDialog = false
            },
        )
    }

    if (showRapidoSheet) {
        RapidoSheet(
            controller = controller,
            onDismiss = { showRapidoSheet = false },
        )
    }

    AnimatedVisibility(
        visible = showNowPlaying,
        enter = fadeIn(tween(240)) +
            slideInVertically(tween(380, easing = FastOutSlowInEasing)) { it / 5 } +
            scaleIn(initialScale = 0.97f, animationSpec = tween(340)),
        exit = fadeOut(tween(180)) +
            slideOutVertically(tween(250)) { it / 6 } +
            scaleOut(targetScale = 0.985f, animationSpec = tween(220)),
        label = "nowPlayingVisibility",
    ) {
        NowPlayingSheet(
            controller = controller,
            onDismiss = { showNowPlaying = false },
            onOpenLyrics = {
                if (!showLyricsDialog && !lyricsClosing) {
                    showNowPlaying = false
                    scope.launch {
                        delay(260)
                        showLyricsDialog = true
                        lyricsVisible = true
                    }
                }
            },
        )
    }

    if (showLyricsDialog && controller.currentSong != null) {
        val current = controller.currentSong!!

        Dialog(
            onDismissRequest = {
                if (!lyricsClosing) {
                    lyricsClosing = true
                    lyricsVisible = false
                    scope.launch {
                        delay(280)
                        showLyricsDialog = false
                        showNowPlaying = true
                        lyricsClosing = false
                    }
                }
            },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = true,
            ),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(rootBackground)
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                AnimatedVisibility(
                    visible = lyricsVisible,
                    enter = fadeIn(tween(260, easing = FastOutSlowInEasing)) +
                        slideInVertically(tween(340, easing = FastOutSlowInEasing)) { it / 3 } +
                        scaleIn(initialScale = 0.97f, animationSpec = tween(320)),
                    exit = fadeOut(tween(160)) +
                        slideOutVertically(tween(220)) { it / 4 } +
                        scaleOut(targetScale = 0.985f, animationSpec = tween(200)),
                    label = "lyricsDialogMotion",
                ) {
                    LyricsStage(
                        song = current,
                        positionMs = controller.positionMs,
                        durationMs = controller.durationMs,
                        onSeekTo = { controller.seekTo(it) },
                        onClose = {
                            if (!lyricsClosing) {
                                lyricsClosing = true
                                lyricsVisible = false
                                scope.launch {
                                    delay(280)
                                    showLyricsDialog = false
                                    showNowPlaying = true
                                    lyricsClosing = false
                                }
                            }
                        },
                    )
                }
            }
        }
    }

    activeMix?.let { payload ->
        LaunchedEffect(payload) {
            mixVisible = true
        }

        Dialog(
            onDismissRequest = { closeMix() },
            properties = DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = true,
            ),
        ) {
            AnimatedVisibility(
                visible = mixVisible,
                enter = fadeIn(tween(220)) +
                    scaleIn(initialScale = 0.93f, animationSpec = tween(320, easing = FastOutSlowInEasing)) +
                    slideInVertically(tween(320)) { it / 14 },
                exit = fadeOut(tween(160)) +
                    scaleOut(targetScale = 0.96f, animationSpec = tween(200)) +
                    slideOutVertically(tween(200)) { it / 16 },
                label = "mixDialogMotion",
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    shape = RoundedCornerShape(28.dp),
                    color = if (darkTheme) Color(0xF2121520) else Color(0xF5F8F9FC),
                    border = BorderStroke(
                        1.dp,
                        if (darkTheme) Color.White.copy(alpha = 0.16f) else Color(0xFF9AA5B5).copy(alpha = 0.35f),
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = payload.title,
                                color = if (darkTheme) TextPrimary else Color(0xFF202431),
                                fontSize = 20.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )

                            Text(
                                text = "Close",
                                color = if (darkTheme) SoftWarm else Color(0xFF4655A8),
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { closeMix() }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 560.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            items(payload.tracks, key = { it.id }) { song ->
                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .clickable {
                                            controller.playSong(song, playlist = payload.tracks)
                                            closeMix()
                                        },
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (darkTheme) Color.White.copy(alpha = 0.06f) else Color(0xFFE9EDF4),
                                    border = BorderStroke(
                                        1.dp,
                                        if (darkTheme) Color.White.copy(alpha = 0.12f) else Color(0xFF9AA5B5).copy(alpha = 0.25f),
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
                                            modifier = Modifier.size(44.dp),
                                            radius = 12.dp,
                                        )

                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = song.title,
                                                color = if (darkTheme) TextPrimary else Color(0xFF202431),
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = song.artistLine.ifBlank { "Resolver" },
                                                color = if (darkTheme) TextSecondary else Color(0xFF697386),
                                                fontSize = 11.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
