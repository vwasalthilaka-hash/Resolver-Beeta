package com.example.resolver.ui.player

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlaylistAddCircle
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import com.example.resolver.player.OfflineDownloadManager
import com.example.resolver.player.QueueStore
import com.example.resolver.player.ResolverController
import com.example.resolver.ui.components.CoverArt
import com.example.resolver.ui.theme.SoftWarm
import com.example.resolver.ui.theme.TextSecondary
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.launch

private val NPWhite = Color(0xFFF8FCFF)
private val NPCyan = Color(0xFF79E9FF)
private val NPBlue = Color(0xFF48AFFF)
private val NPVinylMint = Color(0xFF5CFFD6)
private val NPVinylAmber = Color(0xFFFFB86C)
private val NPLiquidViolet = Color(0xFFA98BFF)
private val NPLiquidRose = Color(0xFFFF7EB6)
private val NPBackground = Color(0xFF05080F)

private enum class StageMode {
    ARTWORK,
    VINYL,
    LIQUID_AURA;

    fun next(): StageMode = when (this) {
        ARTWORK -> VINYL
        VINYL -> LIQUID_AURA
        LIQUID_AURA -> ARTWORK
    }
}

private fun formatTime(ms: Long): String {
    val seconds = ms.coerceAtLeast(0L) / 1000L
    return String.format(Locale.US, "%d:%02d", seconds / 60L, seconds % 60L)
}

@Composable
private fun AmbientLiquidBackground(
    isPlaying: Boolean,
    stageMode: StageMode,
) {
    val transition = rememberInfiniteTransition(label = "ambientLiquid")

    val driftX by transition.animateFloat(
        initialValue = when (stageMode) {
            StageMode.ARTWORK -> 220f
            StageMode.VINYL -> 820f
            StageMode.LIQUID_AURA -> 540f
        },
        targetValue = when (stageMode) {
            StageMode.ARTWORK -> 860f
            StageMode.VINYL -> 240f
            StageMode.LIQUID_AURA -> 940f
        },
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isPlaying) 8800 else 15500,
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "driftX",
    )
    val driftY by transition.animateFloat(
        initialValue = when (stageMode) {
            StageMode.ARTWORK -> 240f
            StageMode.VINYL -> 920f
            StageMode.LIQUID_AURA -> 320f
        },
        targetValue = when (stageMode) {
            StageMode.ARTWORK -> 960f
            StageMode.VINYL -> 260f
            StageMode.LIQUID_AURA -> 1040f
        },
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isPlaying) 10800 else 17500,
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "driftY",
    )
    val pulseAlpha by transition.animateFloat(
        initialValue = if (isPlaying) 0.16f else 0.06f,
        targetValue = if (isPlaying) 0.30f else 0.12f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isPlaying) 3600 else 7200,
                easing = FastOutSlowInEasing,
            ),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "pulseAlpha",
    )

    val topTarget = when {
        stageMode == StageMode.LIQUID_AURA && isPlaying -> Color(0xFF21163B)
        stageMode == StageMode.LIQUID_AURA -> Color(0xFF191329)
        stageMode == StageMode.VINYL && isPlaying -> Color(0xFF0E2C33)
        stageMode == StageMode.VINYL -> Color(0xFF1F1929)
        isPlaying -> Color(0xFF102842)
        else -> Color(0xFF151926)
    }
    val midTarget = when {
        stageMode == StageMode.LIQUID_AURA && isPlaying -> Color(0xFF121C36)
        stageMode == StageMode.LIQUID_AURA -> Color(0xFF0E1222)
        stageMode == StageMode.VINYL && isPlaying -> Color(0xFF091B24)
        stageMode == StageMode.VINYL -> Color(0xFF14111E)
        isPlaying -> Color(0xFF0A1B2E)
        else -> Color(0xFF0E1320)
    }
    val orbPrimaryTarget = when {
        stageMode == StageMode.LIQUID_AURA && isPlaying -> NPLiquidRose
        stageMode == StageMode.LIQUID_AURA -> NPLiquidViolet
        stageMode == StageMode.VINYL && isPlaying -> NPVinylMint
        stageMode == StageMode.VINYL -> NPVinylAmber
        isPlaying -> NPCyan
        else -> Color(0xFF8C9BAE)
    }
    val orbSecondaryTarget = when {
        stageMode == StageMode.LIQUID_AURA && isPlaying -> NPLiquidViolet
        stageMode == StageMode.LIQUID_AURA -> NPCyan
        stageMode == StageMode.VINYL && isPlaying -> NPVinylAmber
        stageMode == StageMode.VINYL -> Color(0xFF7B61FF)
        isPlaying -> NPBlue
        else -> Color(0xFF5A5278)
    }

    val topColor by animateColorAsState(topTarget, tween(1100, easing = FastOutSlowInEasing), label = "topColor")
    val midColor by animateColorAsState(midTarget, tween(1100, easing = FastOutSlowInEasing), label = "midColor")
    val orbPrimary by animateColorAsState(orbPrimaryTarget, tween(1100, easing = FastOutSlowInEasing), label = "orbPrimary")
    val orbSecondary by animateColorAsState(orbSecondaryTarget, tween(1100, easing = FastOutSlowInEasing), label = "orbSecondary")

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(topColor, midColor, Color(0xFF060C16), NPBackground),
                ),
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            orbPrimary.copy(alpha = pulseAlpha),
                            orbSecondary.copy(alpha = pulseAlpha * 0.52f),
                            Color.Transparent,
                        ),
                        center = Offset(driftX, driftY),
                        radius = 980f,
                    ),
                ),
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            orbSecondary.copy(alpha = if (stageMode == StageMode.ARTWORK) 0.05f else 0.12f),
                            Color.Transparent,
                        ),
                        center = Offset(1080f - driftX * 0.5f, 1280f - driftY * 0.35f),
                        radius = 860f,
                    ),
                ),
        )
    }
}

@Composable
private fun BeatVinylArtworkStage(
    videoId: String,
    artworkUrl: String?,
    isLocalTrack: Boolean,
    title: String,
    isPlaying: Boolean,
    stageMode: StageMode,
    artSize: Dp,
    onCycleStage: () -> Unit,
) {
    val isDiscLike = stageMode != StageMode.ARTWORK
    val isLiquidAura = stageMode == StageMode.LIQUID_AURA

    val morphProgress by animateFloatAsState(
        targetValue = if (isDiscLike) 1f else 0f,
        animationSpec = tween(720, easing = FastOutSlowInEasing),
        label = "morphProgress",
    )
    val auraProgress by animateFloatAsState(
        targetValue = if (isLiquidAura) 1f else 0f,
        animationSpec = tween(780, easing = FastOutSlowInEasing),
        label = "auraProgress",
    )

    var rotationDeg by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(isPlaying, isDiscLike) {
        var lastNanos = 0L
        while (isPlaying && isDiscLike) {
            withFrameNanos { nanos ->
                if (lastNanos != 0L) {
                    val dtSec = (nanos - lastNanos) / 1_000_000_000f
                    val speedDegPerSec = if (isLiquidAura) 46f else 36f
                    rotationDeg = (rotationDeg + speedDegPerSec * dtSec) % 360f
                }
                lastNanos = nanos
            }
        }
    }

    val beatTransition = rememberInfiniteTransition(label = "vinylBeat")
    val wavePhase by beatTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wavePhase",
    )
    val ripplePhase by beatTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "ripplePhase",
    )
    val beatAmplitude by beatTransition.animateFloat(
        initialValue = 0.42f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "beatAmplitude",
    )
    val activeAmp = if (isPlaying) beatAmplitude else 0.14f

    val ringColorA by animateColorAsState(
        targetValue = when (stageMode) {
            StageMode.ARTWORK -> NPCyan
            StageMode.VINYL -> NPVinylMint
            StageMode.LIQUID_AURA -> NPLiquidRose
        },
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "ringColorA",
    )
    val ringColorB by animateColorAsState(
        targetValue = when (stageMode) {
            StageMode.ARTWORK -> NPBlue
            StageMode.VINYL -> NPVinylAmber
            StageMode.LIQUID_AURA -> NPLiquidViolet
        },
        animationSpec = tween(900, easing = FastOutSlowInEasing),
        label = "ringColorB",
    )

    val wavePath = remember { Path() }
    val auraPath = remember { Path() }
    val segments = 128

    val density = LocalDensity.current
    val artPx = with(density) { artSize.toPx() }
    val squareRadiusPx = with(density) { 28.dp.toPx() }
    val currentRadiusDp = with(density) {
        val r = squareRadiusPx + (artPx / 2f - squareRadiusPx) * morphProgress
        r.toDp()
    }
    val discScale = 1f - 0.13f * morphProgress + 0.03f * auraProgress * activeAmp

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(artSize + 38.dp),
        contentAlignment = Alignment.Center,
    ) {
        if (morphProgress > 0.01f) {
            Canvas(
                modifier = Modifier
                    .size(artSize + 38.dp)
                    .graphicsLayer { alpha = morphProgress },
            ) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val baseRadius = (artSize.toPx() * (1f - 0.13f * morphProgress)) / 2f

                if (auraProgress > 0.02f) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                ringColorA.copy(alpha = 0.24f * auraProgress * (0.6f + activeAmp * 0.4f)),
                                ringColorB.copy(alpha = 0.12f * auraProgress),
                                Color.Transparent,
                            ),
                            center = center,
                            radius = baseRadius + 24.dp.toPx(),
                        ),
                        radius = baseRadius + 24.dp.toPx(),
                        center = center,
                    )
                }

                for (i in 0 until 2) {
                    val p = (ripplePhase + i * 0.5f) % 1f
                    val r = baseRadius + 6.dp.toPx() + p * 16.dp.toPx()
                    val alpha = ((1f - p) * 0.28f * (0.45f + activeAmp * 0.55f)).coerceIn(0f, 1f)
                    drawCircle(
                        color = if (i == 0) ringColorA.copy(alpha = alpha) else ringColorB.copy(alpha = alpha),
                        radius = r,
                        center = center,
                        style = Stroke(width = 1.6.dp.toPx()),
                    )
                }

                wavePath.reset()
                for (i in 0..segments) {
                    val theta = (i.toFloat() / segments) * (2.0 * PI)
                    val harmonic =
                        0.60 * sin(theta * 6.0 + wavePhase) +
                            0.28 * cos(theta * 10.0 - wavePhase * 1.3) +
                            0.12 * sin(theta * 14.0 + wavePhase * 0.7)
                    val ampPx = (3.dp.toPx() + 6.5.dp.toPx() * activeAmp) * harmonic.toFloat()
                    val r = baseRadius + 6.dp.toPx() + ampPx
                    val x = center.x + (r * cos(theta)).toFloat()
                    val y = center.y + (r * sin(theta)).toFloat()
                    if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
                }
                wavePath.close()

                drawPath(
                    path = wavePath,
                    brush = Brush.sweepGradient(
                        listOf(
                            ringColorA.copy(alpha = 0.80f),
                            ringColorB.copy(alpha = 0.65f),
                            NPWhite.copy(alpha = 0.55f),
                            ringColorA.copy(alpha = 0.80f),
                        ),
                    ),
                    style = Stroke(
                        width = 2.2.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round,
                    ),
                )

                if (auraProgress > 0.02f) {
                    auraPath.reset()
                    for (i in 0..segments) {
                        val theta = (i.toFloat() / segments) * (2.0 * PI)
                        val harmonic =
                            0.55 * cos(theta * 5.0 - wavePhase * 0.85) +
                                0.45 * sin(theta * 9.0 + wavePhase * 1.1)
                        val r = baseRadius + 12.dp.toPx() + (4.dp.toPx() * activeAmp * auraProgress) * harmonic.toFloat()
                        val x = center.x + (r * cos(theta)).toFloat()
                        val y = center.y + (r * sin(theta)).toFloat()
                        if (i == 0) auraPath.moveTo(x, y) else auraPath.lineTo(x, y)
                    }
                    auraPath.close()
                    drawPath(
                        path = auraPath,
                        brush = Brush.sweepGradient(
                            listOf(
                                ringColorB.copy(alpha = 0.52f * auraProgress),
                                ringColorA.copy(alpha = 0.45f * auraProgress),
                                ringColorB.copy(alpha = 0.52f * auraProgress),
                            ),
                        ),
                        style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round),
                    )
                }
            }
        }

        Surface(
            modifier = Modifier
                .size(artSize)
                .aspectRatio(1f)
                .graphicsLayer {
                    scaleX = discScale
                    scaleY = discScale
                    rotationZ = rotationDeg * morphProgress
                }
                .shadow(
                    elevation = if (isDiscLike) 20.dp else 14.dp,
                    shape = RoundedCornerShape(currentRadiusDp),
                    ambientColor = ringColorA.copy(alpha = 0.16f),
                    spotColor = ringColorB.copy(alpha = 0.20f),
                )
                .clickable(onClick = onCycleStage),
            shape = RoundedCornerShape(currentRadiusDp),
            color = Color(0xFF0A0F17),
            border = BorderStroke(
                width = (1.15f + 0.55f * morphProgress).dp,
                brush = Brush.sweepGradient(
                    listOf(
                        NPWhite.copy(alpha = 0.65f),
                        ringColorA.copy(alpha = 0.35f + 0.42f * morphProgress),
                        ringColorB.copy(alpha = 0.20f + 0.45f * auraProgress),
                        NPWhite.copy(alpha = 0.65f),
                    ),
                ),
            ),
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                CoverArt(
                    videoId = videoId,
                    artworkUrl = if (isLocalTrack) null else artworkUrl,
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    radius = currentRadiusDp,
                )

                if (morphProgress > 0.01f) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer { alpha = morphProgress },
                    ) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val maxR = size.minDimension / 2f
                        for (g in 1..7) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.055f),
                                radius = maxR * (0.28f + g * 0.095f),
                                center = c,
                                style = Stroke(width = 1.dp.toPx()),
                            )
                        }
                    }
                }

                if (morphProgress < 0.99f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .height(54.dp)
                            .graphicsLayer { alpha = 1f - morphProgress }
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.White.copy(alpha = 0.14f), Color.Transparent),
                                ),
                            ),
                    )
                }
            }
        }
    }
}

@Composable
private fun GlassCircleButton(
    icon: ImageVector,
    contentDescription: String,
    size: Dp = 42.dp,
    iconSize: Dp = 20.dp,
    tint: Color = NPWhite,
    active: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.size(size),
        shape = CircleShape,
        color = Color.White.copy(alpha = if (active) 0.20f else 0.09f),
        border = BorderStroke(
            1.dp,
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = if (active) 0.65f else 0.36f),
                    NPCyan.copy(alpha = 0.16f),
                    Color.White.copy(alpha = 0.08f),
                ),
            ),
        ),
        onClick = onClick,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(iconSize),
            )
        }
    }
}

@Composable
private fun FixedLiveLyricsSlot(
    expanded: Boolean,
    lyricLine: String,
    onToggle: () -> Unit,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .clip(RoundedCornerShape(17.dp))
            .clickable(onClick = onToggle),
        shape = RoundedCornerShape(17.dp),
        color = Color.White.copy(alpha = if (expanded) 0.12f else 0.08f),
        border = BorderStroke(
            1.dp,
            Brush.horizontalGradient(
                listOf(
                    Color.White.copy(alpha = if (expanded) 0.44f else 0.28f),
                    Color.White.copy(alpha = 0.08f),
                ),
            ),
        ),
    ) {
        AnimatedContent(
            targetState = expanded,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
            label = "liveLyricsToggle",
        ) { isExpanded ->
            if (!isExpanded) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = NPWhite.copy(alpha = 0.88f),
                        modifier = Modifier.size(14.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Live Lyrics",
                        color = NPWhite.copy(alpha = 0.92f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                AnimatedContent(
                    targetState = lyricLine,
                    transitionSpec = { fadeIn(tween(240)) togetherWith fadeOut(tween(180)) },
                    label = "liveLyricLine",
                ) { line ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(NPWhite.copy(alpha = 0.85f)),
                        )
                        Text(
                            text = line,
                            color = NPWhite.copy(alpha = 0.96f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WhiteWaterSeekBar(
    positionMs: Long,
    durationMs: Long,
    onScrubStart: (Long) -> Unit,
    onScrubChange: (Long) -> Unit,
    onScrubEnd: (Long) -> Unit,
) {
    val safeDuration = durationMs.coerceAtLeast(1L)
    val fraction = (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
    var trackWidthPx by remember { mutableStateOf(1) }
    var draftMs by remember { mutableStateOf(positionMs) }
    val density = LocalDensity.current

    fun fractionToMs(f: Float): Long = (f.coerceIn(0f, 1f) * safeDuration).toLong()

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp)
                .onSizeChanged { size -> trackWidthPx = size.width.coerceAtLeast(1) }
                .pointerInput(safeDuration) {
                    detectTapGestures { offset ->
                        val target = fractionToMs(offset.x / trackWidthPx.toFloat())
                        onScrubStart(target)
                        onScrubEnd(target)
                    }
                }
                .pointerInput(safeDuration) {
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val target = fractionToMs(offset.x / trackWidthPx.toFloat())
                            draftMs = target
                            onScrubStart(target)
                        },
                        onHorizontalDrag = { change, _ ->
                            change.consume()
                            val target = fractionToMs(change.position.x / trackWidthPx.toFloat())
                            draftMs = target
                            onScrubChange(target)
                        },
                        onDragEnd = { onScrubEnd(draftMs) },
                        onDragCancel = { onScrubEnd(draftMs) },
                    )
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(
                            Brush.horizontalGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.52f),
                                    Color.White.copy(alpha = 0.90f),
                                ),
                            ),
                        ),
                )
            }

            val thumbSize = 10.dp
            val thumbPx = with(density) { thumbSize.toPx() }
            val maxOffsetPx = (trackWidthPx - thumbPx).coerceAtLeast(0f)
            val offsetX = (fraction * maxOffsetPx).roundToInt()

            Box(
                modifier = Modifier
                    .offset { IntOffset(x = offsetX, y = 0) }
                    .size(thumbSize)
                    .clip(CircleShape)
                    .background(Color.White)
                    .shadow(4.dp, CircleShape),
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(formatTime(positionMs), color = NPWhite.copy(alpha = 0.65f), fontSize = 11.sp)
            Text(
                text = "-${formatTime((durationMs - positionMs).coerceAtLeast(0L))}",
                color = NPWhite.copy(alpha = 0.65f),
                fontSize = 11.sp,
            )
        }
    }
}

@Composable
private fun PremiumGlassDockButton(
    icon: ImageVector,
    label: String,
    highlighted: Boolean = false,
    isLoading: Boolean = false,
    progress: Float? = null,
    onClick: () -> Unit,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(22.dp))
            .clickable(enabled = !isLoading, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 3.dp),
    ) {
        Surface(
            modifier = Modifier.size(36.dp),
            shape = CircleShape,
            color = Color.White.copy(alpha = if (highlighted || isLoading) 0.22f else 0.11f),
            border = BorderStroke(
                1.dp,
                Brush.linearGradient(
                    listOf(
                        Color.White.copy(alpha = if (highlighted || isLoading) 0.62f else 0.34f),
                        Color.White.copy(alpha = 0.08f),
                    ),
                ),
            ),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isLoading) {
                    if (progress != null && progress > 0f && progress < 1f) {
                        CircularProgressIndicator(
                            progress = { progress.coerceIn(0f, 1f) },
                            modifier = Modifier.size(18.dp),
                            color = NPCyan,
                            trackColor = Color.White.copy(alpha = 0.18f),
                            strokeWidth = 2.dp,
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = NPCyan,
                            trackColor = Color.White.copy(alpha = 0.18f),
                            strokeWidth = 2.dp,
                        )
                    }
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = label,
                        tint = NPWhite.copy(alpha = if (highlighted) 1f else 0.90f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        Text(
            text = label,
            color = NPWhite.copy(alpha = 0.84f),
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun NowPlayingSheet(
    controller: ResolverController,
    onDismiss: () -> Unit,
    onOpenLyrics: (() -> Unit)? = null,
) {
    val song = controller.currentSong ?: return
    val context = LocalContext.current
    val store = remember(context) { QueueStore(context) }
    val scope = rememberCoroutineScope()

    var showPlaylistPicker by remember { mutableStateOf(false) }
    var showEqualizer by remember { mutableStateOf(false) }
    var showLyricsDialog by remember { mutableStateOf(false) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubMs by remember { mutableStateOf(0L) }
    var stageMode by remember { mutableStateOf(StageMode.ARTWORK) }
    var showLiveLyrics by remember { mutableStateOf(false) }

    var syncedLines by remember(song.id) {
        mutableStateOf(LiveLyricsCache.get(song.id).orEmpty())
    }
    var lyricsLoading by remember(song.id) { mutableStateOf(syncedLines.isEmpty()) }

    LaunchedEffect(song.id) {
        showLiveLyrics = false
        if (syncedLines.isEmpty()) {
            lyricsLoading = true
            syncedLines = LiveLyricsCache.load(song)
            lyricsLoading = false
        }
    }

    val openLyricsAction = {
        if (onOpenLyrics != null) {
            onOpenLyrics()
        } else {
            showLyricsDialog = true
        }
    }

    val isLocalTrack = remember(song.id) {
        song.id.startsWith("content://") ||
            song.id.startsWith("file://") ||
            song.id.startsWith("/")
    }

    val queueList = controller.queue.toList()
    val upNextSong = remember(queueList, song.id) {
        val currentIdx = queueList.indexOfFirst { it.id == song.id }
        when {
            currentIdx >= 0 && currentIdx + 1 < queueList.size -> queueList[currentIdx + 1]
            queueList.size > 1 && currentIdx == queueList.lastIndex -> queueList.first()
            else -> null
        }
    }

    // Like state — isolated so toggling like never resets playback or lyrics
    var isLiked by remember(song.id) { mutableStateOf(controller.likedIds.contains(song.id)) }
    LaunchedEffect(controller.likedIds.size, song.id) {
        isLiked = controller.likedIds.contains(song.id)
    }

    // Download / Saved state — matches both online song.id and file:// URI from Downloads
    val downloadedSnapshot = OfflineDownloadManager.downloadedSongs.toMap()
    val dlStatus: String? = OfflineDownloadManager.statusMap[song.id]
    val dlProgress: Float? = OfflineDownloadManager.progressMap[song.id]
    val isDownloading = dlStatus == "downloading"
    val isDownloaded = remember(song.id, song.title, downloadedSnapshot, dlStatus) {
        if (OfflineDownloadManager.isDownloaded(song.id)) {
            true
        } else {
            downloadedSnapshot.values.any { saved ->
                val localFile = OfflineDownloadManager.localFileFor(saved.id)
                val fileUri = localFile?.let { Uri.fromFile(it).toString() }
                (fileUri != null && fileUri == song.id) ||
                    (localFile != null && song.id.startsWith("file://") && song.id.contains(localFile.name)) ||
                    (saved.title.equals(song.title, ignoreCase = true) && saved.artistLine.equals(song.artistLine, ignoreCase = true))
            }
        }
    }

    val duration = controller.durationMs.coerceAtLeast(1L)
    val effectivePos = if (isScrubbing) scrubMs else controller.positionMs.coerceIn(0L, duration)

    val activeLyricLine = remember(syncedLines, effectivePos, lyricsLoading) {
        when {
            syncedLines.isNotEmpty() -> {
                val idx = syncedLines.indexOfLast { it.timeMs <= effectivePos }
                if (idx >= 0) syncedLines[idx].text.ifBlank { "♪ Instrumental" } else "♪ Intro"
            }
            lyricsLoading -> "Loading synced lyrics..."
            else -> "Synced lyrics unavailable"
        }
    }

    val headerLabel = when (stageMode) {
        StageMode.ARTWORK -> "NOW PLAYING"
        StageMode.VINYL -> "VINYL MODE"
        StageMode.LIQUID_AURA -> "LIQUID AURA"
    }
    val headerColor = when (stageMode) {
        StageMode.ARTWORK -> NPCyan
        StageMode.VINYL -> NPVinylMint
        StageMode.LIQUID_AURA -> NPLiquidRose
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = true,
        ),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val artSize = (maxWidth * 0.70f)
                .coerceAtMost(maxHeight * 0.31f)
                .coerceIn(164.dp, 264.dp)

            AmbientLiquidBackground(
                isPlaying = controller.isPlaying,
                stageMode = stageMode,
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(
                        PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 14.dp,
                            bottom = 20.dp,
                        ),
                    ),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // TOP BAR
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .zIndex(2f),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    GlassCircleButton(
                        icon = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Minimize",
                        size = 42.dp,
                        iconSize = 23.dp,
                        onClick = onDismiss,
                    )

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = headerLabel,
                            color = headerColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 3.sp,
                        )
                        Spacer(Modifier.height(3.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .background(Color(0xFF69EBC0), CircleShape),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = controller.codecLabel.ifBlank { "Resolver Audio" },
                                color = NPWhite.copy(alpha = 0.65f),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    GlassCircleButton(
                        icon = Icons.Rounded.FormatQuote,
                        contentDescription = "Lyrics",
                        size = 42.dp,
                        iconSize = 23.dp,
                        tint = NPCyan,
                        onClick = openLyricsAction,
                    )
                }

                // 3-MODE MORPHING STAGE (Artwork -> Vinyl -> Liquid Aura)
                BeatVinylArtworkStage(
                    videoId = song.id,
                    artworkUrl = song.artworkUrl,
                    isLocalTrack = isLocalTrack,
                    title = song.title,
                    isPlaying = controller.isPlaying,
                    stageMode = stageMode,
                    artSize = artSize,
                    onCycleStage = { stageMode = stageMode.next() },
                )

                // TITLE + LIKE + FIXED LIVE LYRICS SLOT + SEEK + UP NEXT
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                text = song.title,
                                color = NPWhite,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = (-0.4).sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = song.artistLine.ifBlank {
                                    if (isLocalTrack) "Local Storage" else "Resolver"
                                },
                                color = NPWhite.copy(alpha = 0.62f),
                                fontSize = 13.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        GlassCircleButton(
                            icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = "Like",
                            size = 42.dp,
                            iconSize = 19.dp,
                            tint = if (isLiked) SoftWarm else NPWhite,
                            active = isLiked,
                            onClick = {
                                val next = !isLiked
                                isLiked = next
                                controller.toggleLike(song.id)
                            },
                        )
                    }

                    FixedLiveLyricsSlot(
                        expanded = showLiveLyrics,
                        lyricLine = activeLyricLine,
                        onToggle = { showLiveLyrics = !showLiveLyrics },
                    )

                    WhiteWaterSeekBar(
                        positionMs = effectivePos,
                        durationMs = duration,
                        onScrubStart = { target ->
                            isScrubbing = true
                            scrubMs = target
                        },
                        onScrubChange = { target -> scrubMs = target },
                        onScrubEnd = { target ->
                            controller.seekTo(target)
                            isScrubbing = false
                        },
                    )

                    if (upNextSong != null) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Surface(
                                modifier = Modifier
                                    .widthIn(max = 310.dp)
                                    .clip(RoundedCornerShape(18.dp))
                                    .clickable { controller.playSong(upNextSong, playlist = queueList) },
                                shape = RoundedCornerShape(18.dp),
                                color = Color.White.copy(alpha = 0.08f),
                                border = BorderStroke(
                                    1.dp,
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.30f),
                                            Color.White.copy(alpha = 0.08f),
                                        ),
                                    ),
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "UP NEXT",
                                        color = NPWhite.copy(alpha = 0.62f),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 1.sp,
                                    )
                                    Text(
                                        text = "•",
                                        color = NPWhite.copy(alpha = 0.45f),
                                        fontSize = 10.sp,
                                    )
                                    Text(
                                        text = upNextSong.title,
                                        color = NPWhite.copy(alpha = 0.92f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }

                // TRANSPORT + -10/+10 + SOFT ROUNDED GLASS DOCK
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(72.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassCircleButton(
                            icon = Icons.Rounded.Shuffle,
                            contentDescription = "Shuffle",
                            size = 42.dp,
                            iconSize = 19.dp,
                            tint = if (controller.shuffleEnabled) NPCyan else NPWhite.copy(alpha = 0.72f),
                            active = controller.shuffleEnabled,
                            onClick = { controller.toggleShuffle() },
                        )

                        GlassCircleButton(
                            icon = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous",
                            size = 46.dp,
                            iconSize = 24.dp,
                            onClick = { controller.playPrevious() },
                        )

                        Surface(
                            modifier = Modifier.size(68.dp),
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.18f),
                            border = BorderStroke(
                                1.25.dp,
                                Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.75f),
                                        NPCyan.copy(alpha = 0.35f),
                                        Color.White.copy(alpha = 0.14f),
                                    ),
                                ),
                            ),
                            onClick = { controller.togglePlayPause() },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (controller.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = "Play/Pause",
                                    tint = NPWhite,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }

                        GlassCircleButton(
                            icon = Icons.Rounded.SkipNext,
                            contentDescription = "Next",
                            size = 46.dp,
                            iconSize = 24.dp,
                            onClick = { controller.playNext() },
                        )

                        GlassCircleButton(
                            icon = if (controller.repeatMode == Player.REPEAT_MODE_ONE) {
                                Icons.Rounded.RepeatOne
                            } else {
                                Icons.Rounded.Repeat
                            },
                            contentDescription = "Repeat",
                            size = 42.dp,
                            iconSize = 19.dp,
                            tint = if (controller.repeatMode != Player.REPEAT_MODE_OFF) NPCyan else NPWhite.copy(alpha = 0.72f),
                            active = controller.repeatMode != Player.REPEAT_MODE_OFF,
                            onClick = { controller.cycleRepeatMode() },
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlassCircleButton(
                            icon = Icons.Rounded.Replay10,
                            contentDescription = "Rewind 10 seconds",
                            size = 38.dp,
                            iconSize = 19.dp,
                            tint = NPWhite.copy(alpha = 0.85f),
                            onClick = { controller.seekTo((controller.positionMs - 10_000L).coerceAtLeast(0L)) },
                        )
                        Spacer(Modifier.width(26.dp))
                        GlassCircleButton(
                            icon = Icons.Rounded.Forward10,
                            contentDescription = "Forward 10 seconds",
                            size = 38.dp,
                            iconSize = 19.dp,
                            tint = NPWhite.copy(alpha = 0.85f),
                            onClick = {
                                val maxPos = controller.durationMs.takeIf { it > 0L } ?: Long.MAX_VALUE
                                controller.seekTo((controller.positionMs + 10_000L).coerceAtMost(maxPos))
                            },
                        )
                    }

                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(34.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(
                            1.dp,
                            Brush.linearGradient(
                                listOf(
                                    Color.White.copy(alpha = 0.36f),
                                    Color.White.copy(alpha = 0.08f),
                                ),
                            ),
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PremiumGlassDockButton(
                                icon = if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.DownloadForOffline,
                                label = when {
                                    isDownloading && dlProgress != null && dlProgress > 0f ->
                                        "${(dlProgress * 100f).roundToInt()}%"
                                    isDownloading -> "Saving..."
                                    isDownloaded -> "Saved"
                                    else -> "Save"
                                },
                                highlighted = isDownloaded,
                                isLoading = isDownloading,
                                progress = dlProgress,
                                onClick = {
                                    if (!isLocalTrack && !isDownloaded && !isDownloading) {
                                        scope.launch { OfflineDownloadManager.downloadSong(song, song.artworkUrl) }
                                    }
                                },
                            )
                            PremiumGlassDockButton(
                                icon = Icons.Rounded.PlaylistAddCircle,
                                label = "Playlist",
                                onClick = { showPlaylistPicker = true },
                            )
                            PremiumGlassDockButton(
                                icon = Icons.Rounded.QueueMusic,
                                label = "Queue",
                                onClick = {
                                    val updated = (controller.queue.toList() + song).distinctBy { it.id }
                                    controller.queue.clear()
                                    controller.queue.addAll(updated)
                                    Toast.makeText(context, "Added to Queue", Toast.LENGTH_SHORT).show()
                                },
                            )
                            PremiumGlassDockButton(
                                icon = Icons.Rounded.FormatQuote,
                                label = "Lyrics",
                                onClick = openLyricsAction,
                            )
                            PremiumGlassDockButton(
                                icon = Icons.Rounded.GraphicEq,
                                label = "EQ",
                                onClick = { showEqualizer = true },
                            )
                            PremiumGlassDockButton(
                                icon = Icons.Rounded.ContentCopy,
                                label = "Copy",
                                onClick = {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    cm.setPrimaryClip(
                                        ClipData.newPlainText("Track", "${song.title} - ${song.artistLine}"),
                                    )
                                    Toast.makeText(context, "Copied", Toast.LENGTH_SHORT).show()
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showLyricsDialog) {
        LyricsSheetDialog(
            song = song,
            positionMs = effectivePos,
            durationMs = duration,
            onSeekTo = { controller.seekTo(it) },
            onDismiss = { showLyricsDialog = false },
        )
    }

    if (showPlaylistPicker) {
        val playlists = remember { store.getPlaylists() }
        AlertDialog(
            onDismissRequest = { showPlaylistPicker = false },
            containerColor = Color(0xF0122235),
            shape = RoundedCornerShape(26.dp),
            title = { Text("Add to Playlist", color = NPWhite, fontWeight = FontWeight.Bold) },
            text = {
                if (playlists.isEmpty()) {
                    Text("Create a playlist in Library first.", color = TextSecondary)
                } else {
                    Column(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(9.dp),
                    ) {
                        playlists.forEach { pl ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(15.dp))
                                    .clickable {
                                        runCatching { store.addSongToPlaylist(pl.id, song) }
                                        Toast.makeText(context, "Added to ${pl.name}", Toast.LENGTH_SHORT).show()
                                        showPlaylistPicker = false
                                    },
                                shape = RoundedCornerShape(15.dp),
                                color = Color.White.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
                            ) {
                                Text(pl.name, color = NPWhite, modifier = Modifier.padding(13.dp))
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPlaylistPicker = false }) {
                    Text("Close", color = NPWhite)
                }
            },
        )
    }

    if (showEqualizer) {
        EqualizerSheet(onDismiss = { showEqualizer = false })
    }
}
