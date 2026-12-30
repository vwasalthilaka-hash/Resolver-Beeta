package com.example.resolver.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.resolver.network.ResolverHttp
import com.example.resolver.player.Song
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request

/* -------------------------------------------------------
   PREMIUM MONOCHROME LYRIC PALETTE
------------------------------------------------------- */

private val LyricsBackground = Color(0xFF08090B)
private val LyricsSurface = Color(0xFF151619)
private val LyricsWhite = Color(0xFFF5F4F1)
private val LyricsSecondary = Color(0xFFB7B7B5)
private val LyricsMuted = Color(0xFF77797E)
private val LyricsBorder = Color(0x22FFFFFF)

/* -------------------------------------------------------
   LYRICS CACHE
   Original fetching behavior preserved
------------------------------------------------------- */

internal object LiveLyricsCache {

    private val cache =
        ConcurrentHashMap<String, List<LyricLine>>()

    fun get(songId: String): List<LyricLine>? =
        cache[songId]

    suspend fun load(song: Song): List<LyricLine> {

        cache[song.id]?.let { return it }

        val loaded = try {
            val direct =
                LyricsRepository.fetchSyncedLyrics(song)

            if (direct.isNotEmpty()) {
                direct
            } else {
                searchLrclibFallback(song)
            }

        } catch (_: Exception) {
            emptyList()
        }

        if (loaded.isNotEmpty()) {
            cache[song.id] = loaded
        }

        return loaded
    }
}

/* -------------------------------------------------------
   DIALOG
------------------------------------------------------- */

@Composable
fun LyricsSheetDialog(
    song: Song,
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    onDismiss: () -> Unit,
) {

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true,
        ),
    ) {

        AnimatedContent(
            targetState = song.id,

            transitionSpec = {

                (
                    fadeIn(
                        tween(
                            360,
                            easing = FastOutSlowInEasing,
                        )
                    ) +
                    scaleIn(
                        initialScale = 0.975f,
                        animationSpec = tween(360),
                    ) +
                    slideInVertically(
                        initialOffsetY = { it / 25 },
                        animationSpec = tween(360),
                    )
                ).togetherWith(
                    fadeOut(tween(200)) +
                    scaleOut(targetScale = 0.985f) +
                    slideOutVertically(
                        targetOffsetY = { -it / 35 },
                        animationSpec = tween(200),
                    )
                )
            },

            label = "premiumLyricsTransition",

        ) { _ ->

            LyricsStage(
                song = song,
                positionMs = positionMs,
                durationMs = durationMs,
                onSeekTo = onSeekTo,
                onClose = onDismiss,
            )
        }
    }
}

/* -------------------------------------------------------
   ANIMATED COLOR LYRICS ATMOSPHERE
------------------------------------------------------- */

@Composable
private fun LyricsAtmosphere(
    modifier: Modifier = Modifier,
) {

    val inf = rememberInfiniteTransition(label = "lyricsColorBg")
    val driftX by inf.animateFloat(
        initialValue = 160f,
        targetValue = 920f,
        animationSpec = infiniteRepeatable(
            tween(11000, easing = FastOutSlowInEasing),
            RepeatMode.Reverse,
        ),
        label = "driftX",
    )
    val driftY by inf.animateFloat(
        initialValue = 220f,
        targetValue = 1140f,
        animationSpec = infiniteRepeatable(
            tween(13500, easing = FastOutSlowInEasing),
            RepeatMode.Reverse,
        ),
        label = "driftY",
    )
    val phase by inf.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(9000, easing = FastOutSlowInEasing),
            RepeatMode.Reverse,
        ),
        label = "phase",
    )

    val colorA by animateColorAsState(
        targetValue = if (phase < 0.5f) Color(0xFF1D4ED8) else Color(0xFF7C3AED),
        animationSpec = tween(1800, easing = FastOutSlowInEasing),
        label = "colorA",
    )
    val colorB by animateColorAsState(
        targetValue = if (phase < 0.5f) Color(0xFF06B6D4) else Color(0xFFEC4899),
        animationSpec = tween(1800, easing = FastOutSlowInEasing),
        label = "colorB",
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LyricsBackground),
    ) {

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color(0xFF17181B),
                            Color(0xFF0C0D0F),
                            Color(0xFF08090B),
                            Color(0xFF050607),
                        ),
                    )
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            colorA.copy(alpha = 0.24f),
                            Color.Transparent,
                        ),
                        center = Offset(driftX, driftY),
                        radius = 860f,
                    )
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            colorB.copy(alpha = 0.18f),
                            Color.Transparent,
                        ),
                        center = Offset(1080f - driftX * 0.65f, 1280f - driftY * 0.45f),
                        radius = 780f,
                    )
                ),
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.65f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.35f),
                    )
                ),
        )
    }
}

/* -------------------------------------------------------
   MINIMAL INTERVAL INDICATOR
------------------------------------------------------- */

@Composable
private fun IntervalWaveBadge(
    label: String,
    remainingSec: Int,
) {

    Surface(
        shape = RoundedCornerShape(50.dp),

        color = Color.White.copy(alpha = 0.065f),

        border = BorderStroke(
            1.dp,
            Color.White.copy(alpha = 0.13f),
        ),
    ) {

        Row(
            modifier = Modifier.padding(
                horizontal = 15.dp,
                vertical = 9.dp,
            ),

            horizontalArrangement = Arrangement.spacedBy(9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {

            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(
                        Color.White.copy(alpha = 0.75f),
                        CircleShape,
                    ),
            )

            Text(
                text = label,

                color = LyricsSecondary,

                fontSize = 9.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.8.sp,
            )

            if (remainingSec > 0) {

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(11.dp)
                        .background(Color.White.copy(alpha = 0.20f)),
                )

                Text(
                    text = "${remainingSec}s",
                    color = LyricsWhite.copy(alpha = 0.75f),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/* -------------------------------------------------------
   MAIN LYRICS STAGE (LOCKED CENTER — NO SCROLL DRIFT)
------------------------------------------------------- */

@Composable
fun LyricsStage(
    song: Song,
    positionMs: Long,
    durationMs: Long,
    onSeekTo: (Long) -> Unit,
    onClose: () -> Unit = {},
) {

    val cached = remember(song.id) {
        LiveLyricsCache.get(song.id)
    }

    var fetchedLines by remember(song.id) {
        mutableStateOf(cached.orEmpty())
    }

    var loading by remember(song.id) {
        mutableStateOf(cached == null)
    }

    /* FETCH */

    LaunchedEffect(song.id) {

        if (cached == null) {

            loading = true

            fetchedLines = LiveLyricsCache.load(song)

            loading = false
        }
    }

    /* ACTIVE LYRIC */

    val activeIndex = remember(positionMs, fetchedLines) {

        fetchedLines.indexOfLast {
            it.timeMs <= positionMs
        }
    }

    val safeIndex = activeIndex.coerceAtLeast(0)

    val activeLine = fetchedLines.getOrNull(activeIndex)

    val nextLine = fetchedLines.getOrNull(activeIndex + 1)

    /* INTRO / INSTRUMENTAL / INTERLUDE */

    val intro =
        fetchedLines.isNotEmpty() &&
        activeIndex < 0 &&
        positionMs < fetchedLines.first().timeMs

    val instrumentalBlank =
        fetchedLines.isNotEmpty() &&
        activeIndex >= 0 &&
        activeLine?.text?.isBlank() == true

    val longGap =
        activeIndex >= 0 &&
        nextLine != null &&
        (nextLine.timeMs - positionMs) > 6500L

    val showInterval =
        intro || instrumentalBlank || longGap

    val remainingSec = when {

        intro -> (
            (fetchedLines.first().timeMs - positionMs)
                .coerceAtLeast(0L) / 1000L
            ).toInt()

        longGap && nextLine != null -> (
            (nextLine.timeMs - positionMs)
                .coerceAtLeast(0L) / 1000L
            ).toInt()

        else -> 0
    }

    val intervalLabel = when {

        intro -> "INTRO"

        longGap -> "INSTRUMENTAL"

        else -> "INTERLUDE"
    }

    val progress = if (durationMs > 0L) {

        (positionMs.toFloat() / durationMs.toFloat())
            .coerceIn(0f, 1f)

    } else {
        0f
    }

    /* UI */

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding(),

        shape = RoundedCornerShape(30.dp),

        color = LyricsBackground,

        border = BorderStroke(
            1.dp,
            Color.White.copy(alpha = 0.11f),
        ),
    ) {

        BoxWithConstraints(
            modifier = Modifier.fillMaxSize(),
        ) {

            LyricsAtmosphere()

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 25.dp),
            ) {

                /* -----------------------------------
                   HEADER
                ----------------------------------- */

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 22.dp, bottom = 20.dp),

                    verticalAlignment = Alignment.CenterVertically,
                ) {

                    Column(
                        modifier = Modifier.weight(1f),

                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {

                        Row(
                            verticalAlignment = Alignment.CenterVertically,

                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {

                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(
                                        Color.White.copy(alpha = 0.8f),
                                        CircleShape,
                                    ),
                            )

                            Text(
                                text = "LYRICS",

                                color = LyricsSecondary,

                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 2.4.sp,
                            )
                        }

                        Text(
                            text = song.title,

                            color = LyricsWhite,

                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,

                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )

                        Text(
                            text = song.artistLine,

                            color = LyricsMuted,

                            fontSize = 12.sp,

                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }

                    Spacer(Modifier.width(12.dp))

                    Surface(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember {
                                    MutableInteractionSource()
                                },
                                indication = null,
                                onClick = onClose,
                            ),

                        shape = CircleShape,

                        color = Color.White.copy(alpha = 0.065f),

                        border = BorderStroke(
                            1.dp,
                            Color.White.copy(alpha = 0.14f),
                        ),
                    ) {

                        Box(
                            contentAlignment = Alignment.Center,
                        ) {

                            Icon(
                                imageVector = Icons.Rounded.Close,

                                contentDescription = "Back to Now Playing",

                                tint = LyricsWhite,

                                modifier = Modifier.size(19.dp),
                            )
                        }
                    }
                }

                /* -----------------------------------
                   PROGRESS
                ----------------------------------- */

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(
                            Color.White.copy(alpha = 0.09f)
                        ),
                ) {

                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.horizontalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.48f),
                                        Color.White.copy(alpha = 0.95f),
                                    )
                                )
                            ),
                    )
                }

                /* -----------------------------------
                   INTERVAL SLOT
                ----------------------------------- */

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),

                    contentAlignment = Alignment.Center,
                ) {

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showInterval,

                        enter =
                            fadeIn(tween(350)) +
                            scaleIn(
                                initialScale = 0.94f,
                                animationSpec = spring(
                                    dampingRatio = 0.85f,
                                ),
                            ),

                        exit =
                            fadeOut(tween(220)) +
                            scaleOut(
                                targetScale = 0.96f,
                            ),
                    ) {

                        IntervalWaveBadge(
                            label = intervalLabel,
                            remainingSec = remainingSec,
                        )
                    }
                }

                /* -----------------------------------
                   LOCKED LYRICS STAGE
                ----------------------------------- */

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),

                    contentAlignment = Alignment.Center,
                ) {

                    when {

                        /* LOADING */

                        loading -> {

                            LyricsLoadingState()
                        }

                        /* EMPTY */

                        fetchedLines.isEmpty() -> {

                            LyricsEmptyState()
                        }

                        /* LOCKED LYRICS */

                        else -> {

                            AnimatedContent(
                                targetState = safeIndex,

                                transitionSpec = {
                                    val forward = targetState >= initialState
                                    (
                                        fadeIn(
                                            tween(
                                                320,
                                                easing = FastOutSlowInEasing,
                                            )
                                        ) +
                                        slideInVertically(
                                            initialOffsetY = { if (forward) it / 7 else -it / 7 },
                                            animationSpec = spring(
                                                dampingRatio = 0.86f,
                                                stiffness = Spring.StiffnessMediumLow,
                                            ),
                                        ) +
                                        scaleIn(
                                            initialScale = 0.96f,
                                            animationSpec = tween(320),
                                        )
                                    ).togetherWith(
                                        fadeOut(
                                            tween(
                                                210,
                                                easing = FastOutSlowInEasing,
                                            )
                                        ) +
                                        slideOutVertically(
                                            targetOffsetY = { if (forward) -it / 7 else it / 7 },
                                            animationSpec = tween(210),
                                        ) +
                                        scaleOut(
                                            targetScale = 0.97f,
                                            animationSpec = tween(210),
                                        )
                                    )
                                },

                                label = "lockedLyricsStage",
                            ) { idx ->

                                val prev2 = fetchedLines.getOrNull(idx - 2)
                                val prev1 = fetchedLines.getOrNull(idx - 1)
                                val curr = fetchedLines.getOrNull(idx)
                                val next1 = fetchedLines.getOrNull(idx + 1)
                                val next2 = fetchedLines.getOrNull(idx + 2)

                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(24.dp),
                                ) {

                                    prev2?.let { line ->
                                        LockedLyricLine(
                                            text = line.text,
                                            alpha = 0.13f,
                                            scale = 0.91f,
                                            fontSize = 18.sp,
                                            lineHeight = 26.sp,
                                            isActive = false,
                                            onClick = { onSeekTo(line.timeMs) },
                                        )
                                    }

                                    prev1?.let { line ->
                                        LockedLyricLine(
                                            text = line.text,
                                            alpha = 0.48f,
                                            scale = 0.97f,
                                            fontSize = 23.sp,
                                            lineHeight = 32.sp,
                                            isActive = false,
                                            onClick = { onSeekTo(line.timeMs) },
                                        )
                                    }

                                    curr?.let { line ->
                                        LockedLyricLine(
                                            text = line.text,
                                            alpha = 1f,
                                            scale = 1f,
                                            fontSize = 29.sp,
                                            lineHeight = 39.sp,
                                            isActive = activeIndex >= 0,
                                            onClick = { onSeekTo(line.timeMs) },
                                        )
                                    }

                                    next1?.let { line ->
                                        LockedLyricLine(
                                            text = line.text,
                                            alpha = 0.48f,
                                            scale = 0.97f,
                                            fontSize = 23.sp,
                                            lineHeight = 32.sp,
                                            isActive = false,
                                            onClick = { onSeekTo(line.timeMs) },
                                        )
                                    }

                                    next2?.let { line ->
                                        LockedLyricLine(
                                            text = line.text,
                                            alpha = 0.13f,
                                            scale = 0.91f,
                                            fontSize = 18.sp,
                                            lineHeight = 26.sp,
                                            isActive = false,
                                            onClick = { onSeekTo(line.timeMs) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                /* -----------------------------------
                   BOTTOM FOOTER
                ----------------------------------- */

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            top = 10.dp,
                            bottom = 13.dp,
                        ),

                    horizontalArrangement = Arrangement.Center,

                    verticalAlignment = Alignment.CenterVertically,
                ) {

                    Text(
                        text = if (fetchedLines.isNotEmpty()) {
                            "TAP A LINE TO SEEK"
                        } else {
                            "RESOLVER LYRICS"
                        },

                        color = LyricsMuted.copy(alpha = 0.72f),

                        fontSize = 9.sp,

                        fontWeight = FontWeight.Medium,

                        letterSpacing = 1.8.sp,
                    )
                }
            }
        }
    }
}

@Composable
private fun LockedLyricLine(
    text: String,
    alpha: Float,
    scale: Float,
    fontSize: TextUnit,
    lineHeight: TextUnit,
    isActive: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                this.alpha = alpha
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(16.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            )
            .padding(
                horizontal = 2.dp,
                vertical = 4.dp,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = text,
            color = if (isActive) LyricsWhite else Color(0xFFB7B8BB),
            fontSize = fontSize,
            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Medium,
            lineHeight = lineHeight,
            letterSpacing = (-0.65).sp,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
        )

        AnimatedVisibility(
            visible = isActive,
            enter =
                fadeIn(tween(300)) +
                scaleIn(
                    initialScale = 0.8f,
                    animationSpec = spring(dampingRatio = 0.8f),
                ),
            exit = fadeOut(tween(180)),
        ) {
            Box(
                modifier = Modifier
                    .padding(top = 13.dp)
                    .width(23.dp)
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.72f)),
            )
        }
    }
}

/* -------------------------------------------------------
   LOADING STATE
------------------------------------------------------- */

@Composable
private fun LyricsLoadingState() {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = 12.dp,
                vertical = 55.dp,
            ),

        verticalArrangement = Arrangement.spacedBy(28.dp),

        horizontalAlignment = Alignment.CenterHorizontally,
    ) {

        val widths = listOf(
            0.72f,
            0.53f,
            0.88f,
            0.64f,
            0.78f,
            0.48f,
        )

        widths.forEachIndexed { index, width ->

            Box(
                modifier = Modifier
                    .fillMaxWidth(width)
                    .height(
                        if (index == 2) 34.dp else 22.dp
                    )
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        Color.White.copy(
                            alpha = if (index == 2) 0.10f else 0.055f
                        )
                    ),
            )
        }
    }
}

/* -------------------------------------------------------
   EMPTY LYRICS
------------------------------------------------------- */

@Composable
private fun LyricsEmptyState() {

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 30.dp),

        horizontalAlignment = Alignment.CenterHorizontally,

        verticalArrangement = Arrangement.Center,
    ) {

        Box(
            modifier = Modifier
                .size(76.dp)
                .background(
                    Color.White.copy(alpha = 0.055f),
                    CircleShape,
                ),

            contentAlignment = Alignment.Center,
        ) {

            Icon(
                imageVector = Icons.Rounded.MusicNote,

                contentDescription = null,

                tint = LyricsSecondary.copy(alpha = 0.85f),

                modifier = Modifier.size(29.dp),
            )
        }

        Spacer(Modifier.height(22.dp))

        Text(
            text = "Nothing to read yet",

            color = LyricsWhite,

            fontSize = 21.sp,

            fontWeight = FontWeight.SemiBold,

            textAlign = TextAlign.Center,
        )

        Spacer(Modifier.height(9.dp))

        Text(
            text = "Synced lyrics aren't available for this track.",

            color = LyricsMuted,

            fontSize = 13.sp,

            textAlign = TextAlign.Center,

            lineHeight = 20.sp,
        )
    }
}

/* -------------------------------------------------------
   LRCLIB FALLBACK (ARTIST-AWARE BEST MATCH)
------------------------------------------------------- */

private suspend fun searchLrclibFallback(
    song: Song,
): List<LyricLine> = withContext(Dispatchers.IO) {

    val cleanTitle = song.title
        .replace(Regex("\\([^)]*\\)|\\[[^]]*\\]"), " ")
        .replace(
            Regex(
                "(?i)(official\\s*(video|audio|lyric(s)?)|feat\\.?.*|ft\\.?.*|mv|hd|4k)"
            ),
            " ",
        )
        .trim()
        .ifBlank { song.title }

    val artist = song.artistLine
        .split("•", "·", "|", ",")
        .firstOrNull()
        ?.trim()
        .orEmpty()

    val query = if (
        artist.isNotBlank() &&
        !artist.equals("Song", true)
    ) {
        "$cleanTitle $artist"
    } else {
        cleanTitle
    }

    val encoded = URLEncoder.encode(
        query,
        "UTF-8",
    )

    val url = "https://lrclib.net/api/search?q=$encoded"

    val json = Json {
        ignoreUnknownKeys = true
    }

    val lrcRegex = Regex(
        "\\[(\\d{1,2}):(\\d{2})(?:\\.(\\d{1,3}))?]\\s*(.*)"
    )

    runCatching {

        val client = ResolverHttp.createClient()

        val req = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "ResolverAudio/1.0",
            )
            .build()

        client.newCall(req).execute().use { resp ->

            if (!resp.isSuccessful) {
                return@use emptyList()
            }

            val arr = json.parseToJsonElement(
                resp.body?.string().orEmpty()
            ).jsonArray

            val candidates = arr
                .mapNotNull { it as? JsonObject }
                .filter {
                    !it["syncedLyrics"]?.jsonPrimitive?.contentOrNull.isNullOrBlank()
                }

            val best = candidates.maxByOrNull { obj ->
                val track = obj["trackName"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                val art = obj["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase()
                var score = 0
                if (track.contains(cleanTitle.lowercase())) score += 3
                if (artist.isNotBlank() && art.contains(artist.lowercase())) score += 4
                score
            } ?: return@use emptyList()

            val synced = best["syncedLyrics"]
                ?.jsonPrimitive
                ?.contentOrNull
                .orEmpty()

            if (synced.isNotBlank()) {

                synced.lines().mapNotNull { raw ->

                    val m = lrcRegex.matchEntire(
                        raw.trim()
                    ) ?: return@mapNotNull null

                    val min = m.groupValues[1]
                        .toLongOrNull() ?: 0L

                    val sec = m.groupValues[2]
                        .toLongOrNull() ?: 0L

                    val ms = m.groupValues[3]
                        .padEnd(3, '0')
                        .take(3)
                        .toLongOrNull() ?: 0L

                    val txt = m.groupValues[4].trim()

                    if (txt.isEmpty()) {
                        null
                    } else {
                        LyricLine(
                            (min * 60_000L) +
                                (sec * 1_000L) +
                                ms,
                            txt,
                        )
                    }

                }.sortedBy {
                    it.timeMs
                }

            } else {
                emptyList()
            }
        }

    }.getOrDefault(emptyList())
}
