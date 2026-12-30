package com.example.resolver.ui.player

import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.resolver.player.PlaybackService
import kotlin.math.abs
import kotlin.math.roundToInt

private val EqBg = Color(0xFF0A0B10)
private val EqPanel = Color(0xFF131620)
private val EqPanel2 = Color(0xFF1B1F2D)
private val EqBorder = Color(0xFF2B3145)
private val EqPurple = Color(0xFF9B75FF)
private val EqPink = Color(0xFFFF5DA2)
private val EqCyan = Color(0xFF55E5FF)
private val EqText = Color(0xFFF7F5FF)
private val EqMuted = Color(0xFF9695AC)
private val EqGreen = Color(0xFF50E3B0)

private val EqHeaderBrush = Brush.verticalGradient(
    listOf(Color(0xFF141824), EqBg, Color(0xFF06070B)),
)

private val EqPresetShape = RoundedCornerShape(17.dp)
private val EqCardShape = RoundedCornerShape(20.dp)
private val EqBandShape = RoundedCornerShape(22.dp)
private val EqInfoShape = RoundedCornerShape(17.dp)
private val EqBtnShape = RoundedCornerShape(16.dp)

private data class EqBand(
    val index: Int,
    val frequency: Int,
    val level: Float,
    val minLevel: Float,
    val maxLevel: Float,
)

private data class EqPreset(
    val name: String,
    val description: String,
    val color: Color,
    val curve: List<Pair<Int, Float>>,
    val bass: Int,
    val spatial: Int,
    val loudness: Int,
)

private val eqPresets = listOf(
    EqPreset(
        "FLAT",
        "Original balanced sound",
        EqCyan,
        listOf(60 to 0f, 250 to 0f, 1000 to 0f, 4000 to 0f, 12000 to 0f),
        0, 0, 0,
    ),
    EqPreset(
        "VIBE ULTRA",
        "Enhanced detail and powerful presence",
        EqPurple,
        listOf(60 to 3f, 250 to 2f, 1000 to 0.5f, 4000 to 2.5f, 12000 to 3f),
        550, 350, 150,
    ),
    EqPreset(
        "DEEP BASS",
        "Deep low-end impact",
        EqPink,
        listOf(60 to 6f, 250 to 4f, 1000 to 0f, 4000 to -1f, 12000 to 1f),
        800, 180, 100,
    ),
    EqPreset(
        "VOCAL STUDIO",
        "Clear vocals and natural presence",
        EqGreen,
        listOf(60 to -2f, 250 to -1f, 1000 to 2f, 4000 to 4f, 12000 to 2f),
        100, 180, 100,
    ),
    EqPreset(
        "CINEMATIC",
        "Wide and immersive sound",
        EqCyan,
        listOf(60 to 4f, 250 to 1f, 1000 to -1f, 4000 to 2f, 12000 to 4f),
        450, 850, 200,
    ),
    EqPreset(
        "NIGHT MODE",
        "Softer listening balance",
        Color(0xFFFFC77A),
        listOf(60 to 1f, 250 to 1f, 1000 to 1f, 4000 to -1f, 12000 to -2f),
        180, 100, 350,
    ),
)

private class ResolverAudioEffects(
    private val sessionId: Int,
) {
    var equalizer: Equalizer? = null
        private set
    var bassBoost: BassBoost? = null
        private set
    var virtualizer: Virtualizer? = null
        private set
    var loudness: LoudnessEnhancer? = null
        private set

    val supportedBands: Int
        get() = runCatching { equalizer?.numberOfBands?.toInt() ?: 0 }.getOrDefault(0)

    init {
        if (sessionId > 0) {
            equalizer = runCatching { Equalizer(0, sessionId).apply { enabled = true } }.getOrNull()
            bassBoost = runCatching { BassBoost(0, sessionId).apply { enabled = true } }.getOrNull()
            virtualizer = runCatching { Virtualizer(0, sessionId).apply { enabled = true } }.getOrNull()
            loudness = runCatching { LoudnessEnhancer(sessionId).apply { enabled = true } }.getOrNull()
        }
    }

    fun readBands(): List<EqBand> {
        val eq = equalizer ?: return emptyList()
        return runCatching {
            val count = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            (0 until count).map { index ->
                EqBand(
                    index = index,
                    frequency = eq.getCenterFreq(index.toShort()),
                    level = eq.getBandLevel(index.toShort()) / 100f,
                    minLevel = range[0] / 100f,
                    maxLevel = range[1] / 100f,
                )
            }
        }.getOrDefault(emptyList())
    }

    fun setBand(index: Int, db: Float) {
        val eq = equalizer ?: return
        runCatching {
            val range = eq.bandLevelRange
            val min = range[0] / 100f
            val max = range[1] / 100f
            val value = (db.coerceIn(min, max) * 100f).roundToInt().toShort()
            eq.setBandLevel(index.toShort(), value)
        }
    }

    fun setBass(value: Int) {
        runCatching { bassBoost?.setStrength(value.coerceIn(0, 1000).toShort()) }
    }

    fun setSpatial(value: Int) {
        runCatching { virtualizer?.setStrength(value.coerceIn(0, 1000).toShort()) }
    }

    fun setLoudness(value: Int) {
        runCatching { loudness?.setTargetGain(value.coerceIn(0, 1000)) }
    }

    fun setEnabled(enabled: Boolean) {
        runCatching { equalizer?.enabled = enabled }
        runCatching { bassBoost?.enabled = enabled }
        runCatching { virtualizer?.enabled = enabled }
        runCatching { loudness?.enabled = enabled }
    }

    fun release() {
        runCatching { equalizer?.release() }
        runCatching { bassBoost?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudness?.release() }
        equalizer = null
        bassBoost = null
        virtualizer = null
        loudness = null
    }
}

@Composable
private fun ThinDotSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    accent: Color,
    snapZero: Boolean = false,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)

    val trackColor = if (enabled) Color.White.copy(alpha = 0.14f) else EqMuted.copy(alpha = 0.2f)
    val activeColor = if (enabled) accent else EqMuted
    val dotColor = if (enabled) Color.White else EqMuted

    fun fractionToValue(f: Float): Float {
        val raw = valueRange.start + span * f.coerceIn(0f, 1f)
        return if (snapZero && abs(raw) < 0.18f) 0f else raw
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .pointerInput(enabled, valueRange) {
                if (!enabled) return@pointerInput
                detectTapGestures { offset ->
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val f = (offset.x / width).coerceIn(0f, 1f)
                    onValueChange(fractionToValue(f))
                    onValueChangeFinished()
                }
            }
            .pointerInput(enabled, valueRange) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = { onValueChangeFinished() },
                    onDragCancel = { onValueChangeFinished() },
                ) { change, _ ->
                    change.consume()
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    val f = (change.position.x / width).coerceIn(0f, 1f)
                    onValueChange(fractionToValue(f))
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val padX = 10.dp.toPx()
            val usableW = (size.width - padX * 2f).coerceAtLeast(1f)
            val centerY = size.height / 2f
            val thumbX = padX + usableW * fraction

            val zeroFraction = if (valueRange.start < 0f && valueRange.endInclusive > 0f) {
                ((0f - valueRange.start) / span).coerceIn(0f, 1f)
            } else {
                0f
            }
            val startX = if (valueRange.start < 0f) padX + usableW * zeroFraction else padX

            drawLine(
                color = trackColor,
                start = Offset(padX, centerY),
                end = Offset(padX + usableW, centerY),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
            )

            drawLine(
                color = activeColor,
                start = Offset(startX, centerY),
                end = Offset(thumbX, centerY),
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round,
            )

            drawCircle(
                color = activeColor.copy(alpha = if (enabled) 0.28f else 0.1f),
                radius = 7.dp.toPx(),
                center = Offset(thumbX, centerY),
            )
            drawCircle(
                color = dotColor,
                radius = 3.8.dp.toPx(),
                center = Offset(thumbX, centerY),
            )
        }
    }
}

@Composable
fun EqualizerSheet(
    onDismiss: () -> Unit,
    onApply: (bassDb: Float, midDb: Float, trebleDb: Float) -> Unit = { _, _, _ -> },
) {
    val sessionId = PlaybackService.audioSessionId
    val effects = remember(sessionId) { ResolverAudioEffects(sessionId) }
    val bands = remember(sessionId) {
        mutableStateListOf<EqBand>().apply { addAll(effects.readBands()) }
    }

    var selectedPreset by remember { mutableStateOf("VIBE ULTRA") }
    var bass by remember(sessionId) { mutableFloatStateOf(550f) }
    var spatial by remember(sessionId) { mutableFloatStateOf(350f) }
    var loudness by remember(sessionId) { mutableFloatStateOf(150f) }
    var masterEnabled by remember(sessionId) { mutableStateOf(true) }
    var showAdvanced by remember { mutableStateOf(false) }

    DisposableEffect(effects) {
        onDispose { effects.release() }
    }

    fun applyPreset(preset: EqPreset) {
        selectedPreset = preset.name
        bands.indices.forEach { index ->
            val frequencyHz = bands[index].frequency / 1000f
            val target = interpolateCurve(preset.curve, frequencyHz)
                .coerceIn(bands[index].minLevel, bands[index].maxLevel)
            bands[index] = bands[index].copy(level = target)
            if (masterEnabled) effects.setBand(index, target)
        }
        bass = preset.bass.toFloat()
        spatial = preset.spatial.toFloat()
        loudness = preset.loudness.toFloat()
        if (masterEnabled) {
            effects.setBass(preset.bass)
            effects.setSpatial(preset.spatial)
            effects.setLoudness(preset.loudness)
        }
    }

    fun applyFlat() {
        selectedPreset = "FLAT"
        bands.indices.forEach { index ->
            bands[index] = bands[index].copy(level = 0f)
            if (masterEnabled) effects.setBand(index, 0f)
        }
        bass = 0f
        spatial = 0f
        loudness = 0f
        if (masterEnabled) {
            effects.setBass(0)
            effects.setSpatial(0)
            effects.setLoudness(0)
        }
    }

    fun sendLegacyCallback() {
        val bassValue = bands.filter { it.frequency < 250_000 }
            .map { it.level }.average().takeIf { it.isFinite() }?.toFloat() ?: 0f
        val midValue = bands.filter { it.frequency in 250_000..4_000_000 }
            .map { it.level }.average().takeIf { it.isFinite() }?.toFloat() ?: 0f
        val trebleValue = bands.filter { it.frequency > 4_000_000 }
            .map { it.level }.average().takeIf { it.isFinite() }?.toFloat() ?: 0f
        onApply(bassValue, midValue, trebleValue)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
                .padding(horizontal = 10.dp)
                .graphicsLayer {
                    clip = true
                    shape = RoundedCornerShape(32.dp)
                }
                .background(EqHeaderBrush),
        ) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 22.dp, end = 18.dp, top = 20.dp, bottom = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "RESOLVER AUDIO LAB",
                            color = EqCyan,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 2.4.sp,
                        )
                        Text(
                            "Sound Studio",
                            color = EqText,
                            fontSize = 25.sp,
                            fontWeight = FontWeight.Black,
                        )
                        Text(
                            "Precision sound. Your signature.",
                            color = EqMuted,
                            fontSize = 11.sp,
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(EqPanel2)
                            .border(1.dp, EqBorder, CircleShape)
                            .clickable(onClick = onDismiss),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("×", color = EqText, fontSize = 24.sp)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(EqPanel)
                        .border(1.dp, EqBorder, RoundedCornerShape(18.dp)),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Text(
                                "VIBE ENGINE",
                                color = EqText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                            )
                            Text(
                                when {
                                    sessionId <= 0 -> "Waiting for audio session"
                                    effects.supportedBands > 0 ->
                                        "${effects.supportedBands} hardware EQ bands available"
                                    else -> "Equalizer unavailable on this device"
                                },
                                color = EqMuted,
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                        ) {
                            Box(
                                Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (sessionId > 0 && masterEnabled) EqGreen else EqMuted),
                            )
                            Text(
                                if (sessionId > 0 && masterEnabled) "ACTIVE" else "OFFLINE",
                                color = if (sessionId > 0 && masterEnabled) EqGreen else EqMuted,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                            )
                            Switch(
                                checked = masterEnabled,
                                onCheckedChange = { enabled ->
                                    masterEnabled = enabled
                                    effects.setEnabled(enabled)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = EqPurple,
                                ),
                            )
                        }
                    }
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "presets_header") {
                        EqSectionHeader("SIGNATURE PROFILES", "Choose your sound")
                    }

                    item(key = "presets_grid") {
                        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                            eqPresets.chunked(2).forEach { rowPresets ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(9.dp),
                                ) {
                                    rowPresets.forEach { preset ->
                                        val selected = selectedPreset == preset.name
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(EqPresetShape)
                                                .background(if (selected) preset.color.copy(alpha = 0.16f) else EqPanel)
                                                .border(
                                                    1.dp,
                                                    if (selected) preset.color.copy(alpha = 0.65f) else EqBorder,
                                                    EqPresetShape,
                                                )
                                                .clickable { applyPreset(preset) },
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(4.dp),
                                            ) {
                                                Text(
                                                    preset.name,
                                                    color = if (selected) preset.color else EqText,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                )
                                                Text(
                                                    preset.description,
                                                    color = EqMuted,
                                                    fontSize = 9.sp,
                                                    lineHeight = 13.sp,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    item(key = "eq_header") {
                        EqSectionHeader("PRECISION EQUALIZER", "Tap dB pill to zero a band")
                    }

                    if (bands.isEmpty()) {
                        item(key = "eq_empty") {
                            EqInfoCard(
                                "Equalizer not available",
                                "The current audio session does not expose an Android Equalizer effect. Start playback and reopen this screen.",
                            )
                        }
                    } else {
                        itemsIndexed(
                            items = bands,
                            key = { _, band -> "band_${band.index}_${band.frequency}" },
                        ) { index, band ->
                            val isPositive = band.level > 0.05f
                            val activeColor = if (isPositive) EqCyan else EqPurple

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(EqBandShape)
                                    .background(EqPanel)
                                    .border(1.dp, EqBorder, EqBandShape),
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            formatFrequency(band.frequency),
                                            color = EqText,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                        )

                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(EqPanel2)
                                                .clickable(enabled = masterEnabled && sessionId > 0) {
                                                    bands[index] = band.copy(level = 0f)
                                                    effects.setBand(index, 0f)
                                                    selectedPreset = "CUSTOM"
                                                },
                                        ) {
                                            Text(
                                                formatDb(band.level),
                                                color = activeColor,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }

                                    ThinDotSlider(
                                        value = band.level,
                                        valueRange = band.minLevel..band.maxLevel,
                                        enabled = masterEnabled && sessionId > 0,
                                        accent = activeColor,
                                        snapZero = true,
                                        onValueChange = { snapped ->
                                            bands[index] = band.copy(level = snapped)
                                        },
                                        onValueChangeFinished = {
                                            selectedPreset = "CUSTOM"
                                            if (masterEnabled) {
                                                effects.setBand(index, bands[index].level)
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }

                    item(key = "bass_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            EqSectionHeader("LOW FREQUENCY", "Bass enhancement")
                            EqControlCard(
                                title = "Deep Bass",
                                description = "Android hardware Bass Boost effect",
                                value = bass,
                                valueLabel = "${(bass / 10f).roundToInt()}%",
                                accent = EqPink,
                                enabled = masterEnabled && effects.bassBoost != null,
                                onValueChange = { bass = it },
                                onValueChangeFinished = {
                                    selectedPreset = "CUSTOM"
                                    effects.setBass(bass.roundToInt())
                                },
                            )
                        }
                    }

                    item(key = "spatial_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            EqSectionHeader("SPATIAL AUDIO", "Virtual surround experience")
                            EqControlCard(
                                title = "Virtual Surround",
                                description = "Android Virtualizer effect",
                                value = spatial,
                                valueLabel = "${(spatial / 10f).roundToInt()}%",
                                accent = EqCyan,
                                enabled = masterEnabled && effects.virtualizer != null,
                                onValueChange = { spatial = it },
                                onValueChangeFinished = {
                                    selectedPreset = "CUSTOM"
                                    effects.setSpatial(spatial.roundToInt())
                                },
                            )
                            EqInfoCard(
                                "Spatial audio note",
                                "Uses Android Virtualizer when supported. This is not a Dolby Atmos decoder and does not create true Atmos channels from ordinary stereo audio.",
                            )
                        }
                    }

                    item(key = "loudness_section") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            EqSectionHeader("OUTPUT CONTROL", "Listening level enhancement")
                            EqControlCard(
                                title = "Loudness Enhancer",
                                description = "Android target output gain",
                                value = loudness,
                                valueLabel = "${loudness.roundToInt()} mB",
                                accent = EqGreen,
                                enabled = masterEnabled && effects.loudness != null,
                                onValueChange = { loudness = it },
                                onValueChangeFinished = {
                                    selectedPreset = "CUSTOM"
                                    effects.setLoudness(loudness.roundToInt())
                                },
                            )
                            EqInfoCard(
                                "Volume protection",
                                "Higher output gain can cause clipping or distortion. Keep the level moderate, especially when using headphones.",
                            )
                        }
                    }

                    item(key = "engine_info") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(EqPanel)
                                .border(1.dp, EqBorder, RoundedCornerShape(18.dp))
                                .clickable { showAdvanced = !showAdvanced },
                        ) {
                            Column(
                                modifier = Modifier.padding(15.dp),
                                verticalArrangement = Arrangement.spacedBy(9.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Text(
                                        "ENGINE INFORMATION",
                                        color = EqText,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                    )
                                    Text(
                                        if (showAdvanced) "−" else "+",
                                        color = EqCyan,
                                        fontSize = 17.sp,
                                    )
                                }

                                if (showAdvanced) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        EqInfoLine("Audio session", sessionId.toString())
                                        EqInfoLine("EQ bands", effects.supportedBands.toString())
                                        EqInfoLine("Bass Boost", if (effects.bassBoost != null) "Supported" else "Unavailable")
                                        EqInfoLine("Virtualizer", if (effects.virtualizer != null) "Supported" else "Unavailable")
                                        EqInfoLine("Loudness", if (effects.loudness != null) "Supported" else "Unavailable")
                                        EqInfoLine("Master engine", if (masterEnabled) "Enabled" else "Disabled")
                                    }
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EqBg)
                        .padding(horizontal = 18.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .weight(0.8f)
                            .height(49.dp)
                            .clip(EqBtnShape)
                            .background(EqPanel2)
                            .border(1.dp, EqBorder, EqBtnShape)
                            .clickable { applyFlat() },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("RESET", color = EqMuted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }

                    Box(
                        modifier = Modifier
                            .weight(1.4f)
                            .height(49.dp)
                            .clip(EqBtnShape)
                            .background(EqPurple)
                            .border(1.dp, Color.White.copy(alpha = 0.25f), EqBtnShape)
                            .clickable {
                                sendLegacyCallback()
                                onDismiss()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "APPLY SOUND",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EqSectionHeader(title: String, subtitle: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(title, color = EqText, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
        Text(subtitle, color = EqMuted, fontSize = 10.sp)
    }
}

@Composable
private fun EqControlCard(
    title: String,
    description: String,
    value: Float,
    valueLabel: String,
    accent: Color,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(EqCardShape)
            .background(EqPanel)
            .border(1.dp, EqBorder, EqCardShape),
    ) {
        Column(
            modifier = Modifier.padding(15.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(title, color = EqText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    Text(description, color = EqMuted, fontSize = 10.sp)
                }
                Text(valueLabel, color = accent, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
            }

            ThinDotSlider(
                value = value,
                valueRange = 0f..1000f,
                enabled = enabled,
                accent = accent,
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                listOf(0f to "Off", 350f to "35%", 700f to "70%", 1000f to "Max").forEach { (presetVal, label) ->
                    val active = abs(value - presetVal) < 25f
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (active) accent.copy(alpha = 0.22f) else EqPanel2)
                            .border(0.8.dp, if (active) accent.copy(alpha = 0.6f) else EqBorder, RoundedCornerShape(8.dp))
                            .clickable(enabled = enabled) {
                                onValueChange(presetVal)
                                onValueChangeFinished()
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            label,
                            color = if (active) accent else EqMuted,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 5.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EqInfoCard(title: String, description: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(EqInfoShape)
            .background(EqPanel)
            .border(1.dp, EqBorder, EqInfoShape),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, color = EqCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(description, color = EqMuted, fontSize = 10.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun EqInfoLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = EqMuted, fontSize = 10.sp)
        Text(value, color = EqText, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

private fun interpolateCurve(curve: List<Pair<Int, Float>>, frequencyHz: Float): Float {
    if (curve.isEmpty()) return 0f
    if (frequencyHz <= curve.first().first) return curve.first().second
    if (frequencyHz >= curve.last().first) return curve.last().second

    for (index in 0 until curve.lastIndex) {
        val left = curve[index]
        val right = curve[index + 1]
        if (frequencyHz in left.first.toFloat()..right.first.toFloat()) {
            val fraction = (frequencyHz - left.first) / (right.first - left.first)
            return left.second + (right.second - left.second) * fraction
        }
    }
    return 0f
}

private fun formatFrequency(millihertz: Int): String {
    val hz = millihertz / 1000f
    return if (hz >= 1000f) {
        val khz = hz / 1000f
        if (khz % 1f == 0f) "${khz.toInt()} kHz" else String.format("%.1f kHz", khz)
    } else {
        "${hz.roundToInt()} Hz"
    }
}

private fun formatDb(value: Float): String {
    val rounded = (value * 10f).roundToInt() / 10f
    return if (rounded > 0f) "+${rounded} dB" else "${rounded} dB"
}
