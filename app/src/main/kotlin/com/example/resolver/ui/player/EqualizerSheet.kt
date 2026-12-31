package com.example.resolver.ui.player

import android.content.Context
import android.media.audiofx.BassBoost
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.PresetReverb
import android.media.audiofx.Virtualizer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.resolver.player.PlaybackService
import kotlin.math.roundToInt

private const val PREFS = "resolver_eq_state_v2"
private val Bg = Color(0xFF07080D)
private val Surface = Color(0xFF111521)
private val Surface2 = Color(0xFF1A2030)
private val Stroke = Color(0xFF293247)
private val Cyan = Color(0xFF38E8FF)
private val Purple = Color(0xFF9B75FF)
private val Pink = Color(0xFFFF4D94)
private val Amber = Color(0xFFFFC15E)
private val White = Color(0xFFF4F6FB)
private val Muted = Color(0xFF8B92A8)

private data class StudioPreset(
    val name: String,
    val bands: List<Float>,
    val bass: Float,
    val reverb: Short,
    val speed: Float,
    val orbit: Boolean,
    val orbitSpeed: Float,
)

private val presets = listOf(
    StudioPreset("FLAT", listOf(0f, 0f, 0f, 0f, 0f), 0f, PresetReverb.PRESET_NONE, 1f, false, .22f),
    StudioPreset("8D DREAM", listOf(3f, 2f, 0f, 2f, 3f), 480f, PresetReverb.PRESET_LARGEHALL, .94f, true, .24f),
    StudioPreset("SLOWED", listOf(5f, 2f, -1f, -1f, -2f), 650f, PresetReverb.PRESET_LARGEHALL, .82f, false, .22f),
    StudioPreset("VIBE", listOf(3f, 2f, 0f, 2f, 3f), 550f, PresetReverb.PRESET_SMALLROOM, 1f, false, .22f),
    StudioPreset("DEEP BASS", listOf(6f, 4f, 0f, -1f, 1f), 850f, PresetReverb.PRESET_NONE, 1f, false, .22f),
    StudioPreset("VOCAL", listOf(-2f, -1f, 2f, 4f, 2f), 100f, PresetReverb.PRESET_MEDIUMROOM, 1f, false, .22f),
    StudioPreset("PHONK", listOf(7f, 3f, -1f, 2f, 4f), 900f, PresetReverb.PRESET_PLATE, .92f, false, .22f),
)

private data class BandUi(val frequency: Int, val min: Float, val max: Float)

private class HardwareFx(sessionId: Int) {
    val eq: Equalizer? = if (sessionId > 0) runCatching { Equalizer(0, sessionId) }.getOrNull() else null
    val bass: BassBoost? = if (sessionId > 0) runCatching { BassBoost(0, sessionId) }.getOrNull() else null
    val virtualizer: Virtualizer? = if (sessionId > 0) runCatching { Virtualizer(0, sessionId) }.getOrNull() else null
    val loudness: LoudnessEnhancer? = if (sessionId > 0) runCatching { LoudnessEnhancer(sessionId) }.getOrNull() else null
    val reverb: PresetReverb? = if (sessionId > 0) runCatching { PresetReverb(0, sessionId) }.getOrNull() else null

    val bands: List<BandUi> = runCatching {
        val e = eq ?: return@runCatching emptyList()
        val count = e.numberOfBands.toInt()
        val range = e.bandLevelRange
        (0 until count).map {
            BandUi(e.getCenterFreq(it.toShort()), range[0] / 100f, range[1] / 100f)
        }
    }.getOrDefault(emptyList())

    fun setBand(index: Int, db: Float) {
        val e = eq ?: return
        runCatching {
            val range = e.bandLevelRange
            e.setBandLevel(index.toShort(), (db.coerceIn(range[0] / 100f, range[1] / 100f) * 100).roundToInt().toShort())
        }
    }

    fun setBass(value: Float) {
        runCatching { bass?.setStrength(value.coerceIn(0f, 1000f).roundToInt().toShort()) }
    }

    fun setSpatial(value: Float) {
        runCatching { virtualizer?.setStrength(value.coerceIn(0f, 1000f).roundToInt().toShort()) }
    }

    fun setLoudness(value: Float) {
        runCatching { loudness?.setTargetGain(value.coerceIn(0f, 1000f).roundToInt()) }
    }

    fun setReverb(value: Short) {
        runCatching {
            reverb?.preset = value
            reverb?.enabled = value != PresetReverb.PRESET_NONE
        }
    }

    fun enabled(value: Boolean) {
        runCatching { eq?.enabled = value }
        runCatching { bass?.enabled = value }
        runCatching { virtualizer?.enabled = value }
        runCatching { loudness?.enabled = value }
        runCatching { reverb?.enabled = value && (reverb?.preset ?: PresetReverb.PRESET_NONE) != PresetReverb.PRESET_NONE }
    }

    fun release() {
        runCatching { eq?.release() }
        runCatching { bass?.release() }
        runCatching { virtualizer?.release() }
        runCatching { loudness?.release() }
        runCatching { reverb?.release() }
    }
}

@Composable
fun EqualizerSheet(
    onDismiss: () -> Unit,
    onApply: (bassDb: Float, midDb: Float, trebleDb: Float) -> Unit = { _, _, _ -> },
    onSpeedChange: (Float) -> Unit = {},
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    val session = PlaybackService.audioSessionId
    val fx = remember(session) { HardwareFx(session) }
    val values = remember(session) {
        mutableStateListOf<Float>().apply {
            fx.bands.forEachIndexed { index, _ ->
                add(prefs.getFloat("band_$index", 0f))
            }
        }
    }
    var master by remember(session) { mutableStateOf(prefs.getBoolean("master_enabled", false)) }
    var presetName by remember { mutableStateOf(prefs.getString("selected_preset", "FLAT") ?: "FLAT") }
    var bass by remember(session) { mutableFloatStateOf(prefs.getFloat("bass_val", 0f)) }
    var spatial by remember(session) { mutableFloatStateOf(prefs.getFloat("spatial_val", 0f)) }
    var loudness by remember(session) { mutableFloatStateOf(prefs.getFloat("loudness_val", 0f)) }
    var speed by remember { mutableFloatStateOf(prefs.getFloat("playback_speed", 1f)) }
    var reverb by remember { mutableIntStateOf(prefs.getInt("reverb_preset", 0)) }
    var orbit by remember { mutableStateOf(prefs.getBoolean("eight_d_enabled", false)) }
    var orbitSpeed by remember { mutableFloatStateOf(prefs.getFloat("eight_d_speed", .22f)) }
    var tab by remember { mutableIntStateOf(0) }

    fun setSpeed(value: Float) {
        speed = value.coerceIn(.70f, 1.25f)
        PlaybackService.setPlaybackSpeed(speed)
        onSpeedChange(speed)
    }

    fun applyHardware() {
        fx.enabled(master && session > 0)
        if (master && session > 0) {
            values.forEachIndexed { i, v -> fx.setBand(i, v) }
            fx.setBass(bass)
            fx.setSpatial(spatial)
            fx.setLoudness(loudness)
            fx.setReverb(reverb.toShort())
            setSpeed(speed)
        } else {
            setSpeed(1f)
            PlaybackService.set8DEnabled(false)
        }
    }

    fun save() {
        val edit = prefs.edit()
            .putBoolean("master_enabled", master)
            .putString("selected_preset", presetName)
            .putFloat("bass_val", bass)
            .putFloat("spatial_val", spatial)
            .putFloat("loudness_val", loudness)
            .putFloat("playback_speed", speed)
            .putInt("reverb_preset", reverb)
            .putBoolean("eight_d_enabled", orbit)
            .putFloat("eight_d_speed", orbitSpeed)
        values.forEachIndexed { i, v -> edit.putFloat("band_$i", v) }
        edit.apply()
    }

    fun applyPreset(p: StudioPreset) {
        presetName = p.name
        val count = minOf(values.size, fx.bands.size)
        for (i in 0 until count) {
            values[i] = p.bands.getOrElse(i) { 0f }.coerceIn(fx.bands[i].min, fx.bands[i].max)
        }
        bass = p.bass
        reverb = p.reverb.toInt()
        orbit = p.orbit
        orbitSpeed = p.orbitSpeed
        speed = p.speed
        if (master) {
            applyHardware()
            PlaybackService.set8DEnabled(orbit)
            PlaybackService.set8DSpeed(orbitSpeed)
        }
        save()
    }

    DisposableEffect(fx) { onDispose { fx.release() } }
    DisposableEffect(master, orbit, orbitSpeed) {
        PlaybackService.set8DEnabled(master && orbit)
        PlaybackService.set8DSpeed(orbitSpeed)
        onDispose { }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            Modifier
                .fillMaxWidth(.96f)
                .fillMaxHeight(.88f)
                .clip(RoundedCornerShape(28.dp))
                .background(Brush.verticalGradient(listOf(Color(0xFF171D2B), Bg, Color(0xFF05060A))))
                .border(1.dp, Color.White.copy(.09f), RoundedCornerShape(28.dp))
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(11.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column {
                    Text("AUDIO LAB · ${if (master && session > 0) "LIVE" else "BYPASS"}", color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                    Text("Sound Studio", color = White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Switch(
                        checked = master,
                        onCheckedChange = {
                            master = it
                            applyHardware()
                            save()
                        },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Cyan),
                    )
                    Box(Modifier.size(34.dp).clip(CircleShape).background(Surface2).clickable { onDismiss() }, contentAlignment = Alignment.Center) {
                        Text("×", color = White, fontSize = 21.sp)
                    }
                }
            }

            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Surface).padding(3.dp)) {
                listOf("EQ", "FX", "LAB").forEachIndexed { i, label ->
                    Box(
                        Modifier
                            .weight(1f)
                            .height(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (tab == i) Cyan.copy(.18f) else Color.Transparent)
                            .clickable { tab = i },
                        contentAlignment = Alignment.Center,
                    ) { Text(label, color = if (tab == i) Cyan else Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                }
            }

            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                presets.forEach { p ->
                    val selected = presetName == p.name
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (selected) Purple.copy(.22f) else Surface)
                            .border(1.dp, if (selected) Purple else Stroke, RoundedCornerShape(10.dp))
                            .clickable { applyPreset(p) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) { Text(p.name, color = if (selected) Purple else White, fontSize = 9.sp, fontWeight = FontWeight.ExtraBold) }
                }
            }

            when (tab) {
                0 -> {
                    Text("FREQUENCY EQUALIZER", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                    if (values.isEmpty() || fx.bands.size != values.size) {
                        Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Surface), contentAlignment = Alignment.Center) {
                            Text("Play a track, then reopen Sound Studio.", color = Muted, fontSize = 12.sp)
                        }
                    } else {
                        Row(
                            Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Surface).padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            values.forEachIndexed { i, v ->
                                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Text("${v.roundToInt()} dB", color = Cyan, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                    Slider(
                                        value = v,
                                        onValueChange = { values[i] = it },
                                        onValueChangeFinished = {
                                            presetName = "CUSTOM"
                                            if (master) fx.setBand(i, values[i])
                                            save()
                                        },
                                        valueRange = fx.bands[i].min..fx.bands[i].max,
                                        enabled = master && session > 0,
                                        modifier = Modifier.weight(1f).graphicsRotateVertical(),
                                    )
                                    Text(formatHz(fx.bands[i].frequency), color = Muted, fontSize = 8.sp)
                                }
                            }
                        }
                    }
                }
                1 -> {
                    Column(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FxCard("8D STEREO ORBIT", "Real-time PCM stereo panning", Cyan) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(if (orbit) "ON" else "OFF", color = if (orbit) Cyan else Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.weight(1f))
                                Switch(
                                    checked = orbit,
                                    enabled = master,
                                    onCheckedChange = {
                                        orbit = it
                                        presetName = "CUSTOM"
                                        PlaybackService.set8DEnabled(it)
                                        save()
                                    },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = Cyan),
                                )
                            }
                            Text("Orbit speed · ${String.format("%.2f", orbitSpeed)} Hz", color = Muted, fontSize = 10.sp)
                            Slider(
                                value = orbitSpeed,
                                onValueChange = {
                                    orbitSpeed = it
                                    PlaybackService.set8DSpeed(it)
                                },
                                onValueChangeFinished = { save() },
                                valueRange = .05f.. .8f,
                                enabled = master && orbit,
                            )
                        }
                        FxCard("SLOW / SPEED", "Changes actual ExoPlayer playback speed", Purple) {
                            Text("${String.format("%.2f", speed)}×", color = Purple, fontSize = 18.sp, fontWeight = FontWeight.Black)
                            Slider(
                                value = speed,
                                onValueChange = { speed = it },
                                onValueChangeFinished = {
                                    presetName = "CUSTOM"
                                    if (master) setSpeed(speed)
                                    save()
                                },
                                valueRange = .70f..1.25f,
                                enabled = master,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                listOf(.75f, .85f, 1f, 1.1f).forEach { v ->
                                    SmallChoice("${v}×", speed == v, Purple) {
                                        speed = v
                                        if (master) setSpeed(v)
                                        save()
                                    }
                                }
                            }
                        }
                        FxCard("REVERB", "Room · Studio · Hall · Plate", Cyan) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(
                                    PresetReverb.PRESET_NONE to "Off",
                                    PresetReverb.PRESET_SMALLROOM to "Room",
                                    PresetReverb.PRESET_MEDIUMROOM to "Studio",
                                    PresetReverb.PRESET_MEDIUMHALL to "Hall",
                                    PresetReverb.PRESET_LARGEHALL to "Dream",
                                    PresetReverb.PRESET_PLATE to "Plate",
                                ).forEach { (id, name) ->
                                    SmallChoice(name, reverb == id.toInt(), Cyan) {
                                        reverb = id.toInt()
                                        if (master) fx.setReverb(id)
                                        save()
                                    }
                                }
                            }
                        }
                        FxCard("DEEP BASS", "${(bass / 10).roundToInt()}%", Pink) {
                            Slider(
                                value = bass,
                                onValueChange = { bass = it },
                                onValueChangeFinished = {
                                    presetName = "CUSTOM"
                                    if (master) fx.setBass(bass)
                                    save()
                                },
                                valueRange = 0f..1000f,
                                enabled = master,
                            )
                        }
                        FxCard("SPATIAL 3D", "Device Virtualizer · not the 8D orbit", Cyan) {
                            Slider(
                                value = spatial,
                                onValueChange = { spatial = it },
                                onValueChangeFinished = {
                                    presetName = "CUSTOM"
                                    if (master) fx.setSpatial(spatial)
                                    save()
                                },
                                valueRange = 0f..1000f,
                                enabled = master,
                            )
                        }
                        FxCard("LOUDNESS", "${loudness.roundToInt()} mB", Amber) {
                            Slider(
                                value = loudness,
                                onValueChange = { loudness = it },
                                onValueChangeFinished = {
                                    presetName = "CUSTOM"
                                    if (master) fx.setLoudness(loudness)
                                    save()
                                },
                                valueRange = 0f..1000f,
                                enabled = master,
                            )
                        }
                    }
                }
                else -> {
                    Column(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Surface).padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("AUDIO DIAGNOSTICS", color = Cyan, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                        Info("Audio session", session.toString())
                        Info("EQ bands", fx.bands.size.toString())
                        Info("8D processor", "Media3 PCM stereo processor")
                        Info("8D mode", if (PlaybackService.is8DEnabled()) "Enabled" else "Disabled")
                        Info("Bass Boost", if (fx.bass != null) "Available" else "Unavailable")
                        Info("Reverb", if (fx.reverb != null) "Available" else "Unavailable")
                        Info("Virtualizer", if (fx.virtualizer != null) "Available" else "Unavailable")
                        Text("8D needs stereo PCM output. Encoded passthrough/offload and mono streams cannot be processed by this effect.", color = Amber, fontSize = 10.sp, lineHeight = 15.sp)
                    }
                }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                Box(
                    Modifier.weight(.8f).height(46.dp).clip(RoundedCornerShape(14.dp)).background(Surface2).clickable {
                        presetName = "FLAT"
                        values.indices.forEach {
                            values[it] = 0f
                            if (master) fx.setBand(it, 0f)
                        }
                        bass = 0f
                        spatial = 0f
                        loudness = 0f
                        reverb = 0
                        orbit = false
                        orbitSpeed = .22f
                        speed = 1f
                        fx.setBass(0f)
                        fx.setSpatial(0f)
                        fx.setLoudness(0f)
                        fx.setReverb(PresetReverb.PRESET_NONE)
                        PlaybackService.set8DEnabled(false)
                        setSpeed(1f)
                        save()
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("RESET", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
                Box(
                    Modifier.weight(1.5f).height(46.dp).clip(RoundedCornerShape(14.dp))
                        .background(Brush.horizontalGradient(listOf(Cyan, Purple)))
                        .clickable {
                            applyHardware()
                            save()
                            val count = minOf(values.size, fx.bands.size)
                            val indices = (0 until count).toList()
                            val bassDb = indices.filter { fx.bands[it].frequency < 250_000 }.map { values[it] }.average().toFloatOrZero()
                            val midDb = indices.filter { fx.bands[it].frequency in 250_000..4_000_000 }.map { values[it] }.average().toFloatOrZero()
                            val trebleDb = indices.filter { fx.bands[it].frequency > 4_000_000 }.map { values[it] }.average().toFloatOrZero()
                            onApply(if (master) bassDb else 0f, if (master) midDb else 0f, if (master) trebleDb else 0f)
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("APPLY SOUND", color = Color(0xFF06070B), fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp)
                }
            }
        }
    }
}

@Composable
private fun FxCard(title: String, subtitle: String, accent: Color, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Surface).border(1.dp, Stroke, RoundedCornerShape(18.dp)).padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, color = accent, fontSize = 10.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = .7.sp)
        Text(subtitle, color = Muted, fontSize = 9.sp)
        content()
    }
}

@Composable
private fun SmallChoice(label: String, selected: Boolean, accent: Color, onClick: () -> Unit) {
    Box(Modifier.width(48.dp).clip(RoundedCornerShape(8.dp)).background(if (selected) accent.copy(.18f) else Surface2).clickable(onClick = onClick).padding(horizontal = 5.dp, vertical = 7.dp), contentAlignment = Alignment.Center) {
        Text(label, color = if (selected) accent else Muted, fontSize = 8.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Info(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Muted, fontSize = 10.sp)
        Text(value, color = White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

private fun formatHz(millihz: Int): String {
    val hz = millihz / 1000f
    return if (hz >= 1000f) "${(hz / 1000f).let { String.format("%.1f", it) }}k" else hz.roundToInt().toString()
}

private fun Double.toFloatOrZero(): Float = if (isFinite()) toFloat() else 0f

/** Rotates a standard slider into a compact vertical fader. */
private fun Modifier.graphicsRotateVertical(): Modifier =
    this.graphicsLayer(
        rotationZ = -90f,
        transformOrigin = TransformOrigin.Center,
    ).width(145.dp).height(26.dp)
