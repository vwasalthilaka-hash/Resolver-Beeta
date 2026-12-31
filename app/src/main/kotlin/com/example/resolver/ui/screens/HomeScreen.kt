package com.example.resolver.ui.screens

import android.content.Context
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.resolver.LocalResolverDarkMode
import com.example.resolver.network.ResolverHttp
import com.example.resolver.player.AutoMixEngine
import com.example.resolver.player.OfflineDownloadManager
import com.example.resolver.player.PlaybackService
import com.example.resolver.player.ResolverController
import com.example.resolver.player.Song
import com.example.resolver.resolverGreeting
import com.example.resolver.ui.components.CoverArt
import java.util.Calendar
import kotlin.random.Random
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private const val DISMISSED_RECENT_PREFS = "resolver_recent_dismissed_v1"
private const val DISMISSED_RECENT_KEY = "dismissed_recent_ids"
private const val AUTO_REFRESH_INTERVAL_MS = 10 * 60_000L

private data class HomeCategorySpec(
    val key: String,
    val title: String,
    val subtitle: String,
    val badge: String,
    val queries: List<String>,
)

private val HomeCategories = listOf(
    HomeCategorySpec(
        key = "sinhala_romantic",
        title = "Sinhala Romantic",
        subtitle = "Love songs • Acoustic • Melodies",
        badge = "SINHALA",
        queries = listOf(
            "Charitha Attalage Sinhala audio",
            "Sinhala romantic love songs audio",
            "Kasun Kalhara Sinhala audio",
            "Sinhala acoustic love tracks",
            "Dhyan Hewage Sinhala audio",
            "Sinhala melody songs audio",
        ),
    ),
    HomeCategorySpec(
        key = "rap",
        title = "Rap & Hip-Hop",
        subtitle = "Sinhala rap • Trap • Bars",
        badge = "RAP",
        queries = listOf(
            "K Costa Smokio Sinhala rap audio",
            "Sinhala rap songs audio",
            "Sri Lanka hip hop audio",
            "Sinhala drill rap audio",
            "Mano Smokio Sinhala rap",
            "Sinhala trap bars audio",
        ),
    ),
    HomeCategorySpec(
        key = "dharma",
        title = "Dharma & Chants",
        subtitle = "Pirith • Gatha • Meditation",
        badge = "DHARMA",
        queries = listOf(
            "Pirith chanting audio Sri Lanka",
            "Mahamangala Sutta audio",
            "Buddhist meditation chant audio",
            "Ratana Sutta chanting audio",
        ),
    ),
    HomeCategorySpec(
        key = "funk",
        title = "Funk & Phonk",
        subtitle = "Brazilian funk • Drift • Bass",
        badge = "FUNK",
        queries = listOf(
            "Brazilian funk phonk audio",
            "Drift phonk bass audio",
            "Montage funk audio",
            "Phonk house audio",
        ),
    ),
    HomeCategorySpec(
        key = "english",
        title = "English Vibes",
        subtitle = "Pop • Chill • Indie",
        badge = "ENGLISH",
        queries = listOf(
            "English chill pop audio",
            "Late night indie rnb audio",
            "Lo-fi beats audio",
            "Indie acoustic pop audio",
        ),
    ),
)

private val KnownSinhalaHints = listOf(
    "sinhala", "sri lanka", "srilanka", "colombo", "kandy",
    "uvindu", "charitha attalage", "k costa", "smokio", "drill team", "ravi jay",
    "yuki", "mihiran", "dhyan", "dinesh gamage", "kaveesha", "kasun kalhara",
    "iraj", "fill t", "master d", "shan putha", "yashodha", "umaria",
    "yohani", "nadini", "prabash", "pirith", "sutta", "gatha", "hamuwela",
)

private fun containsSinhalaScript(text: String): Boolean =
    text.any { ch -> ch in '\u0D80'..'\u0DFF' }

private fun isAudioOnlyTrack(song: Song): Boolean {
    val line = song.artistLine.lowercase()
    val title = song.title.lowercase()
    val combined = "$title $line"

    val blockedVideoWords = listOf(
        "official video", "music video", "video song", "lyric video", "lyrics video",
        "4k video", "hd video", "live performance", "concert", "vlog", "episode",
        "trailer", "teaser", "short", "shorts",
    )
    if (line.startsWith("video") || line.contains("• video") || blockedVideoWords.any { it in combined }) {
        return false
    }

    val blockedMixWords = listOf(
        "playlist", "compilation", "nonstop", "non-stop", "jukebox",
        "hour mix", "1 hour", "2 hours", "3 hours", "mega mix",
        "best of ", "full album", "top trending", "chill & enjoy",
    )
    return blockedMixWords.none { it in combined }
}

private fun matchesCategory(specKey: String, song: Song): Boolean {
    if (specKey != "sinhala_romantic" && specKey != "rap") return true
    val combined = "${song.title} ${song.artistLine}".lowercase()
    return containsSinhalaScript(combined) || KnownSinhalaHints.any { combined.contains(it) }
}

private fun readSavedAccountName(context: Context): String {
    val accountPrefs = context.getSharedPreferences("resolver_account_prefs", Context.MODE_PRIVATE)
    val direct = accountPrefs.getString("active_user_name", "")
        ?.trim()
        .orEmpty()
    if (direct.isNotBlank()) return direct

    val fallbackKeys = listOf("user_name", "display_name", "profile_name", "name")
    for (key in fallbackKeys) {
        val v = accountPrefs.getString(key, "")?.trim().orEmpty()
        if (v.isNotBlank()) return v
    }
    return context.getSharedPreferences("resolver_prefs", Context.MODE_PRIVATE)
        .getString("user_name", "")
        ?.trim()
        .orEmpty()
}

private fun readDismissedRecentIds(context: Context): Set<String> {
    val prefs = context.getSharedPreferences(DISMISSED_RECENT_PREFS, Context.MODE_PRIVATE)
    return prefs.getStringSet(DISMISSED_RECENT_KEY, emptySet())
        ?.toSet()
        .orEmpty()
}

private fun saveDismissedRecentIds(context: Context, ids: Set<String>) {
    val prefs = context.getSharedPreferences(DISMISSED_RECENT_PREFS, Context.MODE_PRIVATE)
    prefs.edit().putStringSet(DISMISSED_RECENT_KEY, ids.toSet()).apply()
}

private fun isLocalTrackId(id: String): Boolean {
    val v = id.trim()
    return v.isBlank() ||
        v.startsWith("content://") ||
        v.startsWith("file://") ||
        v.startsWith("/") ||
        v.startsWith("local_") ||
        v.startsWith("offline_")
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
                l == "episode" ||
                l.endsWith("views") ||
                l.endsWith("view") ||
                l.endsWith("plays") ||
                Regex("^\\d+:\\d{2}(:\\d{2})?$").matches(l)
        }
        .joinToString(" • ")
        .ifBlank { "Resolver" }
}

private fun formatDurationCompact(totalSeconds: Long): String {
    val mins = totalSeconds / 60L
    val hours = mins / 60L
    val remMins = mins % 60L
    return when {
        hours > 0L -> "${hours}h ${remMins}m"
        mins > 0L -> "${mins}m"
        else -> "${totalSeconds.coerceAtLeast(0L)}s"
    }
}

private data class HomePalette(
    val inkPrimary: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val pillBg: Color,
    val pillBorder: Color,
    val rowBg: Color,
    val rowActiveBg: Color,
    val rowBorder: Color,
    val rowActiveBorder: Color,
    val mixCardBg: Color,
    val mixCardBorderTop: Color,
    val mixCardBorderMid: Color,
    val mixCardBorderBot: Color,
)

@Composable
private fun rememberHomePalette(): HomePalette {
    val dark = LocalResolverDarkMode.current
    return remember(dark) {
        if (dark) {
            HomePalette(
                inkPrimary = Color(0xFFF5F5F3),
                inkSecondary = Color(0xFFA2A3A6),
                inkMuted = Color.White.copy(alpha = 0.52f),
                pillBg = Color.White.copy(alpha = 0.075f),
                pillBorder = Color.White.copy(alpha = 0.15f),
                rowBg = Color.White.copy(alpha = 0.045f),
                rowActiveBg = Color.White.copy(alpha = 0.105f),
                rowBorder = Color.White.copy(alpha = 0.085f),
                rowActiveBorder = Color.White.copy(alpha = 0.24f),
                mixCardBg = Color(0xFF181A1E).copy(alpha = 0.86f),
                mixCardBorderTop = Color.White.copy(alpha = 0.23f),
                mixCardBorderMid = Color.White.copy(alpha = 0.075f),
                mixCardBorderBot = Color.White.copy(alpha = 0.035f),
            )
        } else {
            HomePalette(
                inkPrimary = Color(0xFF141822),
                inkSecondary = Color(0xFF535C6E),
                inkMuted = Color(0xFF6B7487),
                pillBg = Color.White.copy(alpha = 0.82f),
                pillBorder = Color(0xFF141822).copy(alpha = 0.12f),
                rowBg = Color.White.copy(alpha = 0.78f),
                rowActiveBg = Color.White.copy(alpha = 0.96f),
                rowBorder = Color(0xFF141822).copy(alpha = 0.09f),
                rowActiveBorder = Color(0xFF141822).copy(alpha = 0.24f),
                mixCardBg = Color(0xFF1B1F29).copy(alpha = 0.92f),
                mixCardBorderTop = Color.White.copy(alpha = 0.30f),
                mixCardBorderMid = Color.White.copy(alpha = 0.12f),
                mixCardBorderBot = Color.White.copy(alpha = 0.06f),
            )
        }
    }
}

@Composable
private fun PremiumHomeBackdrop(modifier: Modifier = Modifier) {
    val darkTheme = LocalResolverDarkMode.current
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
            .background(if (darkTheme) Color.Transparent else Color(0xFFF3F5F8))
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
                val upperBrush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = if (darkTheme) 0.055f else 0.35f),
                        Color(0xFFB9BBC2).copy(alpha = 0.018f),
                        Color.Transparent,
                    ),
                    center = Offset(size.width * 0.5f, size.height * 0.12f),
                    radius = size.width * 1.1f,
                )
                onDrawBehind {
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
                }
            },
    )
}

@Composable
private fun GlassWrappedButton(
    onClick: () -> Unit,
    palette: HomePalette,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        label = "wrappedButtonScale",
    )

    Surface(
        modifier = Modifier
            .height(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(CircleShape)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick),
        shape = CircleShape,
        color = Color.Transparent,
        border = BorderStroke(
            1.dp,
            Brush.horizontalGradient(
                listOf(
                    Color(0xFF67E8F9).copy(alpha = 0.45f),
                    Color(0xFFC084FC).copy(alpha = 0.45f),
                ),
            ),
        ),
    ) {
        Box(
            modifier = Modifier
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            Color(0xFF22D3EE).copy(alpha = 0.16f),
                            Color(0xFF8B5CF6).copy(alpha = 0.20f),
                            palette.pillBg,
                        ),
                    ),
                )
                .padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoAwesome,
                    contentDescription = "Wrapped",
                    tint = Color(0xFF93F5FF),
                    modifier = Modifier.size(15.dp),
                )
                Text(
                    text = "Wrapped",
                    color = palette.inkPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

@Composable
private fun WrappedStatsScreen(
    controller: ResolverController,
    recentSongs: List<Song>,
    onClose: () -> Unit,
    onPlaySong: (Song, List<Song>) -> Unit,
    onPlayAll: (List<Song>, Boolean) -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences("resolver_wrapped_time_v1", Context.MODE_PRIVATE)
    }

    val cal = remember { Calendar.getInstance() }
    val dayKey = remember { "${cal.get(Calendar.YEAR)}_${cal.get(Calendar.DAY_OF_YEAR)}" }
    val weekKey = remember { "${cal.get(Calendar.YEAR)}_W${cal.get(Calendar.WEEK_OF_YEAR)}" }
    val monthKey = remember { "${cal.get(Calendar.YEAR)}_M${cal.get(Calendar.MONTH)}" }
    val yearKey = remember { "${cal.get(Calendar.YEAR)}" }

    var todaySec by remember { mutableStateOf(prefs.getLong("sec_day_$dayKey", 0L)) }
    var weekSec by remember { mutableStateOf(prefs.getLong("sec_week_$weekKey", 0L)) }
    var monthSec by remember { mutableStateOf(prefs.getLong("sec_month_$monthKey", 0L)) }
    var yearSec by remember { mutableStateOf(prefs.getLong("sec_year_$yearKey", 0L)) }

    LaunchedEffect(controller.isPlaying, controller.currentSong?.id) {
        while (true) {
            delay(1_000L)
            if (controller.isPlaying && controller.currentSong != null) {
                todaySec += 1L
                weekSec += 1L
                monthSec += 1L
                yearSec += 1L
                prefs.edit()
                    .putLong("sec_day_$dayKey", todaySec)
                    .putLong("sec_week_$weekKey", weekSec)
                    .putLong("sec_month_$monthKey", monthSec)
                    .putLong("sec_year_$yearKey", yearSec)
                    .apply()
            }
        }
    }

    val history = controller.playbackHistory.filterNot { isLocalTrackId(it.id) }
    val pool = remember(history, recentSongs, controller.queue.toList()) {
        (history + recentSongs + controller.queue).distinctBy { it.id }
    }

    val rankedSongs = remember(history, pool) {
        val counts = LinkedHashMap<String, Int>()
        history.forEach { counts[it.id] = (counts[it.id] ?: 0) + 1 }
        val ranked = counts.entries
            .sortedByDescending { it.value }
            .mapNotNull { (id, count) -> pool.firstOrNull { it.id == id }?.let { it to count } }
        ranked.ifEmpty { pool.take(5).map { it to 1 } }
    }

    val firstPlace = rankedSongs.firstOrNull()
    val runnersUp = rankedSongs.drop(1).take(4)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF0A0D16),
                        Color(0xFF141128),
                        Color(0xFF091822),
                        Color(0xFF06080E),
                    ),
                ),
            )
            .statusBarsPadding(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val topGlow = Brush.radialGradient(
                        colors = listOf(Color(0xFFFBBF24).copy(alpha = 0.22f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.28f),
                        radius = size.width * 0.85f,
                    )
                    val cyanGlow = Brush.radialGradient(
                        colors = listOf(Color(0xFF22D3EE).copy(alpha = 0.20f), Color.Transparent),
                        center = Offset(size.width * 0.88f, size.height * 0.12f),
                        radius = size.width * 0.7f,
                    )
                    onDrawBehind {
                        drawRect(cyanGlow)
                        drawRect(topGlow)
                    }
                },
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 120.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "LISTENING TIME & STATS",
                            color = Color(0xFF93F5FF),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 2.2.sp,
                        )
                        Text(
                            text = "Wrapped",
                            color = Color(0xFFF7F8FC),
                            fontSize = 35.sp,
                            fontWeight = FontWeight.Black,
                            letterSpacing = (-0.8).sp,
                        )
                    }

                    Surface(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .clickable(onClick = onClose),
                        shape = CircleShape,
                        color = Color.White.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f)),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Close Wrapped",
                                tint = Color(0xFFF7F8FC),
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TimeGlassCard(
                            modifier = Modifier.weight(1f),
                            label = "TODAY",
                            value = formatDurationCompact(todaySec),
                            accent = Color(0xFF67E8F9),
                        )
                        TimeGlassCard(
                            modifier = Modifier.weight(1f),
                            label = "THIS WEEK",
                            value = formatDurationCompact(weekSec),
                            accent = Color(0xFFC084FC),
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TimeGlassCard(
                            modifier = Modifier.weight(1f),
                            label = "THIS MONTH",
                            value = formatDurationCompact(monthSec),
                            accent = Color(0xFF34D399),
                        )
                        TimeGlassCard(
                            modifier = Modifier.weight(1f),
                            label = "THIS YEAR",
                            value = formatDurationCompact(yearSec),
                            accent = Color(0xFFFBBF24),
                        )
                    }
                }
            }

            if (firstPlace != null) {
                val (topSong, topCount) = firstPlace
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(30.dp))
                            .clickable { onPlaySong(topSong, rankedSongs.map { it.first }) },
                        shape = RoundedCornerShape(30.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        border = BorderStroke(
                            1.5.dp,
                            Brush.linearGradient(
                                listOf(
                                    Color(0xFFFDE68A),
                                    Color(0xFFF59E0B),
                                    Color(0xFFC084FC).copy(alpha = 0.65f),
                                ),
                            ),
                        ),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(0xFFF59E0B).copy(alpha = 0.24f),
                                            Color(0xFF8B5CF6).copy(alpha = 0.16f),
                                            Color.Transparent,
                                        ),
                                    ),
                                )
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Surface(shape = CircleShape, color = Color(0xFFFBBF24)) {
                                    Text(
                                        text = "FIRST PLACE",
                                        color = Color(0xFF121008),
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Black,
                                        letterSpacing = 1.6.sp,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                    )
                                }
                                Text(
                                    text = "${topCount}× PLAYED",
                                    color = Color(0xFFFDE68A),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp,
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                CoverArt(
                                    videoId = topSong.id,
                                    artworkUrl = topSong.artworkUrl,
                                    contentDescription = topSong.title,
                                    modifier = Modifier.size(76.dp),
                                    radius = 20.dp,
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = topSong.title,
                                        color = Color(0xFFF7F8FC),
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Black,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = cleanArtistSubtitle(topSong.artistLine),
                                        color = Color(0xFFE5E7EB).copy(alpha = 0.78f),
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(15.dp))
                                        .clickable { onPlayAll(rankedSongs.map { it.first }, false) },
                                    shape = RoundedCornerShape(15.dp),
                                    color = Color(0xFFFBBF24),
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, null, tint = Color(0xFF121008))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Play Top Mix", color = Color(0xFF121008), fontWeight = FontWeight.Bold)
                                    }
                                }
                                Surface(
                                    modifier = Modifier
                                        .height(46.dp)
                                        .clip(RoundedCornerShape(15.dp))
                                        .clickable { onPlayAll(rankedSongs.map { it.first }, true) },
                                    shape = RoundedCornerShape(15.dp),
                                    color = Color.White.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.2f)),
                                ) {
                                    Box(
                                        modifier = Modifier.padding(horizontal = 16.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(Icons.Rounded.Shuffle, null, tint = Color(0xFFF7F8FC))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (runnersUp.isNotEmpty()) {
                item {
                    Text(
                        text = "MORE TOP TRACKS",
                        color = Color.White.copy(alpha = 0.64f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.sp,
                    )
                }

                itemsIndexed(runnersUp, key = { _, pair -> "wrapped_runner_${pair.first.id}" }) { idx, (song, count) ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable { onPlaySong(song, rankedSongs.map { it.first }) },
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.06f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "#${idx + 2}",
                                color = Color(0xFF93F5FF),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.ExtraBold,
                                modifier = Modifier.width(28.dp),
                            )
                            CoverArt(
                                videoId = song.id,
                                artworkUrl = song.artworkUrl,
                                contentDescription = song.title,
                                modifier = Modifier.size(48.dp),
                                radius = 13.dp,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = song.title,
                                    color = Color(0xFFF7F8FC),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = cleanArtistSubtitle(song.artistLine),
                                    color = Color(0xFFA2A3A6),
                                    fontSize = 11.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Text(
                                text = "${count}×",
                                color = Color(0xFFF7F8FC).copy(alpha = 0.8f),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeGlassCard(
    modifier: Modifier,
    label: String,
    value: String,
    accent: Color,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        color = Color.White.copy(alpha = 0.06f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.32f)),
    ) {
        Column(
            modifier = Modifier
                .background(Brush.verticalGradient(listOf(accent.copy(alpha = 0.14f), Color.Transparent)))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = label,
                color = accent,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.6.sp,
            )
            Text(
                text = value,
                color = Color(0xFFF7F8FC),
                fontSize = 23.sp,
                fontWeight = FontWeight.Black,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    controller: ResolverController,
    onOpenSearch: () -> Unit,
    onOpenMix: (title: String, tracks: List<Song>) -> Unit,
) {
    val context = LocalContext.current
    val palette = rememberHomePalette()
    val httpClient = remember { ResolverHttp.createClient() }

    var dismissedRecentIds by remember(context) {
        mutableStateOf(readDismissedRecentIds(context))
    }
    var playlistTargetSong by remember { mutableStateOf<Song?>(null) }
    var newPlaylistName by remember { mutableStateOf("") }
    var refreshTrigger by remember { mutableIntStateOf(0) }
    var isLoadingCategories by remember { mutableStateOf(false) }
    var showWrapped by remember { mutableStateOf(false) }

    var activeSheetSpec by remember { mutableStateOf<HomeCategorySpec?>(null) }
    val categoryTracks = remember { mutableStateMapOf<String, List<Song>>() }
    val seenCategoryIds = remember { LinkedHashSet<String>() }

    var greetingText by remember {
        mutableStateOf(resolverGreeting(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)))
    }
    var accountName by remember { mutableStateOf(readSavedAccountName(context)) }

    fun unhideSongInRecent(songId: String) {
        if (songId in dismissedRecentIds) {
            val updated = dismissedRecentIds - songId
            dismissedRecentIds = updated
            saveDismissedRecentIds(context, updated)
        }
    }

    fun dismissSongFromRecent(songId: String) {
        val updated = dismissedRecentIds + songId
        dismissedRecentIds = updated
        saveDismissedRecentIds(context, updated)
    }

    LaunchedEffect(controller.currentSong?.id, controller.isPlaying) {
        val activeId = controller.currentSong?.id
        if (activeId != null && controller.isPlaying && activeId in dismissedRecentIds) {
            unhideSongInRecent(activeId)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            greetingText = resolverGreeting(Calendar.getInstance().get(Calendar.HOUR_OF_DAY))
            accountName = readSavedAccountName(context)
            delay(30_000L)
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(AUTO_REFRESH_INTERVAL_MS)
            refreshTrigger += 1
        }
    }

    LaunchedEffect(refreshTrigger, dismissedRecentIds) {
        isLoadingCategories = true
        val usedThisCycle = HashSet<String>()
        try {
            for ((index, spec) in HomeCategories.withIndex()) {
                val offset = (refreshTrigger + index) % spec.queries.size
                val orderedQueries = spec.queries.drop(offset) + spec.queries.take(offset)

                val pool = ArrayList<Song>()
                for (query in orderedQueries.take(2)) {
                    val fetched = withContext(Dispatchers.IO) {
                        runCatching { ResolverController.searchYouTubeMusic(httpClient, query) }
                            .getOrDefault(emptyList())
                    }
                    pool.addAll(
                        fetched.filterNot {
                            isLocalTrackId(it.id) ||
                                it.id in dismissedRecentIds ||
                                PlaybackService.isDisliked(it.id)
                        }.filter(::isAudioOnlyTrack)
                            .filter { matchesCategory(spec.key, it) },
                    )
                }

                val distinctPool = pool.distinctBy { it.id }
                val freshFirst = distinctPool.filterNot { it.id in seenCategoryIds || it.id in usedThisCycle }
                val fallback = distinctPool.filterNot { it.id in usedThisCycle }
                val rng = Random(System.currentTimeMillis() xor (refreshTrigger * 31L + index))
                val picked = (freshFirst.shuffled(rng) + fallback.shuffled(rng)).take(12)

                usedThisCycle.addAll(picked.map { it.id })
                seenCategoryIds.addAll(picked.map { it.id })
                if (seenCategoryIds.size > 160) {
                    val toDrop = seenCategoryIds.take(60)
                    seenCategoryIds.removeAll(toDrop.toSet())
                }
                categoryTracks[spec.key] = picked
            }
        } finally {
            isLoadingCategories = false
        }
    }

    fun refreshAllCategories() {
        refreshTrigger += 1
        controller.refreshHomeMixes(forceFresh = true)
    }

    val headingGreeting = remember(greetingText, accountName) {
        if (accountName.isNotBlank()) "$greetingText, $accountName." else "$greetingText."
    }

    val likedSet = controller.likedIds.toSet()
    val recentPlayedSongs = remember(controller.playbackHistory.toList(), dismissedRecentIds, controller.currentSong?.id) {
        controller.playbackHistory
            .filterNot { isLocalTrackId(it.id) || it.id in dismissedRecentIds }
            .filter(::isAudioOnlyTrack)
            .distinctBy { it.id }
            .take(15)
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
                        if (newPlaylistName.isNotBlank()) {
                            controller.createUserPlaylist(newPlaylistName.trim())
                        }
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

    if (activeSheetSpec != null) {
        val spec = activeSheetSpec!!
        val sheetTracks = categoryTracks[spec.key].orEmpty()
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

        ModalBottomSheet(
            onDismissRequest = { activeSheetSpec = null },
            sheetState = sheetState,
            containerColor = Color(0xFF14161B),
            contentColor = Color(0xFFF5F5F3),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = spec.title,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFFF5F5F3),
                        )
                        Text(
                            text = "${spec.subtitle} • Ordered audio playlist",
                            fontSize = 12.sp,
                            color = Color(0xFFA2A3A6),
                        )
                    }

                    IconButton(
                        enabled = sheetTracks.isNotEmpty(),
                        onClick = {
                            sheetTracks.firstOrNull()?.let { unhideSongInRecent(it.id) }
                            controller.playPlaylistAll(sheetTracks, shuffle = false)
                            activeSheetSpec = null
                        },
                    ) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play in order")
                    }

                    IconButton(
                        enabled = sheetTracks.isNotEmpty(),
                        onClick = {
                            controller.playPlaylistAll(sheetTracks, shuffle = true)
                            activeSheetSpec = null
                        },
                    ) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "Shuffle")
                    }

                    IconButton(onClick = { activeSheetSpec = null }) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(480.dp),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(sheetTracks, key = { it.id }) { song ->
                        SongRowWithMenu(
                            song = song,
                            isActive = controller.currentSong?.id == song.id,
                            isLiked = song.id in likedSet,
                            palette = palette,
                            onPlay = {
                                unhideSongInRecent(song.id)
                                val startIdx = sheetTracks.indexOfFirst { it.id == song.id }.coerceAtLeast(0)
                                val orderedFromHere = sheetTracks.drop(startIdx) + sheetTracks.take(startIdx)
                                controller.playPlaylistAll(orderedFromHere, shuffle = false)
                            },
                            onPlayNext = { controller.enqueueNext(song) },
                            onToggleLike = { controller.toggleLike(song.id) },
                            onDownload = { OfflineDownloadManager.enqueue(song) },
                            onAddToPlaylist = { playlistTargetSong = song },
                            onDelete = {
                                dismissSongFromRecent(song.id)
                                categoryTracks[spec.key] = categoryTracks[spec.key].orEmpty().filterNot { it.id == song.id }
                                controller.deleteSongFromMix(AutoMixEngine.MIX_AI_FRESH, song.id)
                            },
                        )
                    }
                }
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        PremiumHomeBackdrop()

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 185.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            item(key = "header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "YOUR MUSIC SPACE",
                            color = palette.inkMuted,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 2.4.sp,
                        )
                        Text(
                            text = headingGreeting,
                            color = palette.inkPrimary,
                            fontSize = 23.sp,
                            lineHeight = 27.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = (-0.6).sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "Auto vibe queue on every play.",
                            color = palette.inkSecondary,
                            fontSize = 13.sp,
                        )
                    }

                    Spacer(Modifier.width(8.dp))

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Surface(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onOpenSearch),
                            shape = CircleShape,
                            color = palette.pillBg,
                            border = BorderStroke(1.dp, palette.pillBorder),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = palette.inkPrimary,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }

                        GlassWrappedButton(
                            onClick = { showWrapped = true },
                            palette = palette,
                        )
                    }
                }
            }

            item(key = "categories_row") {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionHeader(
                            title = "Categories",
                            subtitle = if (isLoadingCategories || controller.isRefreshingMixes) {
                                "Refreshing audio playlists..."
                            } else {
                                "Tap a card to open playlist"
                            },
                            palette = palette,
                        )

                        Surface(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .clickable { refreshAllCategories() },
                            shape = CircleShape,
                            color = palette.pillBg,
                            border = BorderStroke(1.dp, palette.pillBorder),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Refresh Categories",
                                    tint = palette.inkPrimary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(HomeCategories, key = { it.key }) { spec ->
                            val tracks = categoryTracks[spec.key].orEmpty()
                            LiquidMixCard(
                                badge = spec.badge,
                                title = spec.title,
                                subtitle = spec.subtitle,
                                tracks = tracks,
                                palette = palette,
                                onClick = {
                                    activeSheetSpec = spec
                                    if (tracks.isNotEmpty()) {
                                        onOpenMix(spec.title, tracks)
                                    }
                                },
                            )
                        }
                    }
                }
            }

            item(key = "recent_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    SectionHeader(
                        title = "Recent Played",
                        subtitle = "Your latest listening history",
                        palette = palette,
                    )
                    Spacer(modifier = Modifier.weight(1f))
                    if (recentPlayedSongs.isNotEmpty()) {
                        IconButton(
                            onClick = { controller.playPlaylistAll(recentPlayedSongs, shuffle = false) },
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Play Recent",
                                tint = palette.inkPrimary,
                            )
                        }
                    }
                }
            }

            if (recentPlayedSongs.isEmpty()) {
                item(key = "recent_empty") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = palette.rowBg,
                        border = BorderStroke(1.dp, palette.rowBorder),
                    ) {
                        Text(
                            text = "No recent played tracks yet. Open a category card above to start.",
                            color = palette.inkSecondary,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(18.dp),
                        )
                    }
                }
            } else {
                items(recentPlayedSongs, key = { "recent_${it.id}" }) { song ->
                    SongRowWithMenu(
                        song = song,
                        isActive = controller.currentSong?.id == song.id,
                        isLiked = song.id in likedSet,
                        palette = palette,
                        onPlay = {
                            unhideSongInRecent(song.id)
                            controller.playSong(song, playlist = recentPlayedSongs)
                        },
                        onPlayNext = { controller.enqueueNext(song) },
                        onToggleLike = { controller.toggleLike(song.id) },
                        onDownload = { OfflineDownloadManager.enqueue(song) },
                        onAddToPlaylist = { playlistTargetSong = song },
                        onDelete = { dismissSongFromRecent(song.id) },
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showWrapped,
            enter = fadeIn(tween(240)) + slideInVertically(tween(340)) { it / 8 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(260)) { it / 8 },
        ) {
            WrappedStatsScreen(
                controller = controller,
                recentSongs = recentPlayedSongs,
                onClose = { showWrapped = false },
                onPlaySong = { song, list ->
                    showWrapped = false
                    unhideSongInRecent(song.id)
                    controller.playSong(song, playlist = list)
                },
                onPlayAll = { list, shuffle ->
                    showWrapped = false
                    list.firstOrNull()?.let { unhideSongInRecent(it.id) }
                    controller.playPlaylistAll(list, shuffle = shuffle)
                },
            )
        }
    }
}

@Composable
private fun SongRowWithMenu(
    song: Song,
    isActive: Boolean,
    isLiked: Boolean,
    palette: HomePalette,
    onPlay: () -> Unit,
    onPlayNext: () -> Unit,
    onToggleLike: () -> Unit,
    onDownload: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onDelete: () -> Unit,
) {
    val interaction = remember(song.id) { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val rowScale by animateFloatAsState(
        targetValue = if (pressed) 0.985f else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "rowScale",
    )
    var menuExpanded by remember(song.id) { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = rowScale
                scaleY = rowScale
            }
            .clip(RoundedCornerShape(20.dp))
            .clickable(interactionSource = interaction, indication = null, onClick = onPlay),
        shape = RoundedCornerShape(20.dp),
        color = if (isActive) palette.rowActiveBg else palette.rowBg,
        border = BorderStroke(
            1.dp,
            if (isActive) palette.rowActiveBorder else palette.rowBorder,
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
                    color = palette.inkPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = cleanArtistSubtitle(song.artistLine),
                    color = palette.inkSecondary,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (isActive) {
                Text(
                    text = "PLAYING",
                    color = palette.inkPrimary.copy(alpha = 0.75f),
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
                        tint = palette.inkPrimary.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    DropdownMenuItem(
                        text = { Text("Play Next") },
                        onClick = {
                            menuExpanded = false
                            onPlayNext()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (isLiked) "Unlike" else "Like") },
                        onClick = {
                            menuExpanded = false
                            onToggleLike()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Download") },
                        onClick = {
                            menuExpanded = false
                            onDownload()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Add to Playlist") },
                        onClick = {
                            menuExpanded = false
                            onAddToPlaylist()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete") },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String,
    palette: HomePalette,
) {
    Column(modifier = Modifier.fillMaxWidth(0.76f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(
            text = title,
            color = palette.inkPrimary,
            fontSize = 19.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.35).sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = subtitle,
            color = palette.inkSecondary,
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun LiquidMixCard(
    badge: String,
    title: String,
    subtitle: String,
    tracks: List<Song>,
    palette: HomePalette,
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
        color = palette.mixCardBg,
        border = BorderStroke(
            1.dp,
            Brush.verticalGradient(
                colors = listOf(
                    palette.mixCardBorderTop,
                    palette.mixCardBorderMid,
                    palette.mixCardBorderBot,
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
                    color = Color.White.copy(alpha = 0.58f),
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.8.sp,
                )

                Text(
                    text = title,
                    color = Color(0xFFF7F7F5),
                    fontSize = 21.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.45).sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                Text(
                    text = subtitle,
                    color = Color(0xFFB4B7BE),
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
