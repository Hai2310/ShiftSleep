package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.AmbientSoundEngine
import com.example.domain.AmbientSoundType
import com.example.domain.RosterParser
import com.example.domain.SleepAlgorithm
import com.example.ui.ShiftSleepUiState
import com.example.ui.components.MedicalDisclaimerFooter
import com.example.ui.components.OneLineWhyCallout
import com.example.ui.components.ShiftCard
import com.example.ui.components.ShiftFilterChip
import com.example.ui.components.shiftSliderColors
import com.example.ui.components.shiftSwitchColors
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.CardElevated
import com.example.ui.theme.NightSlate
import com.example.ui.theme.ShiftAmber
import com.example.ui.theme.SleepIce
import com.example.ui.theme.SleepTeal
import com.example.ui.theme.TabularSmallStyle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale
import java.util.TimeZone
import kotlin.math.sin

/**
 * Curated Shift Wind-Down Library + Live 44.1 kHz Stereo Acoustic Studio Mixer:
 * - Instant seamless crossfade across 4 studio-mastered soundscapes (Deep Brown, Velvet Pink, Air Fan, Soft Rain)
 * - Live Master Volume, Tone Warmth (Deep <-> Airy), and Breathing Dadd9 Ambient Pad toggle
 * - Strictly 12 short 5-20 min shift-timed sessions, every track with hard auto-stop
 */
@Composable
fun LibraryScreen(
    state: ShiftSleepUiState,
    soundEngine: AmbientSoundEngine,
    onOpenPaywall: (String) -> Unit
) {
    val tz = remember { TimeZone.getDefault() }
    val categories = listOf("After 12h Night", "Pre-Shift Nap", "Off-Day Reset")
    var selectedCategory by remember { mutableStateOf(categories.first()) }
    var activeTrackId by remember { mutableStateOf<String?>(null) }

    val isPlaying by soundEngine.isPlaying.collectAsState()
    val activeSound by soundEngine.activeSound.collectAsState()
    val remainingSec by soundEngine.remainingHardStopSec.collectAsState()
    val volume by soundEngine.volume.collectAsState()
    val warmPadEnabled by soundEngine.warmPadEnabled.collectAsState()
    val brightness by soundEngine.brightness.collectAsState()
    val liveLevel by soundEngine.liveLevel.collectAsState()
    val isPro = state.profile.planTier != "free"

    val filtered = remember(selectedCategory) {
        RosterParser.curatedWindDownLibrary.filter { it.category == selectedCategory }
    }

    val realSleepTime = state.plan?.let { SleepAlgorithm.formatTime(it.mainSleep.startEpochMs, tz) } ?: "08:30"
    val formattedRemaining = remember(remainingSec) {
        val m = remainingSec / 60
        val s = remainingSec % 60
        String.format(Locale.US, "%02d:%02d", m, s)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(NightSlate),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("Shift Audio Studio", style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "44.1 kHz stereo soundscapes timed for your real bedtime ($realSleepTime) — zero harsh static.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        // STUDIO STEREO SOUNDSCAPE MIXER DECK
        item {
            ShiftCard(
                containerColor = CardElevated,
                borderColor = if (isPlaying) SleepTeal.copy(alpha = 0.65f) else BorderHairline,
                glowColor = if (isPlaying) SleepTeal else SleepIce
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = "Audio studio",
                                tint = if (isPlaying) SleepTeal else SleepIce,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = if (isPlaying) "NOW PLAYING • ${activeSound.label.uppercase()}" else "STEREO SOUNDSCAPE MIXER",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isPlaying) SleepTeal else SleepIce
                                )
                                Text(
                                    text = if (isPlaying) "Hard auto-stop in $formattedRemaining • Click-free fade"
                                    else "Tap any soundscape to preview instantly",
                                    style = TabularSmallStyle,
                                    color = TextSecondary
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (isPlaying) {
                                    soundEngine.stop()
                                    activeTrackId = null
                                } else {
                                    activeTrackId = null
                                    soundEngine.start(activeSound, hardStopMinutes = 20)
                                }
                            },
                            modifier = Modifier.testTag("studio_play_toggle_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isPlaying) ShiftAmber else SleepTeal,
                                contentColor = NightSlate
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlaying) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = if (isPlaying) "Stop audio" else "Play audio",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(if (isPlaying) "Stop" else "Play", fontWeight = FontWeight.Bold)
                        }
                    }

                    // Live Reactive Audio Wave Visualizer
                    AcousticWaveformBar(
                        isPlaying = isPlaying,
                        level = liveLevel,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(34.dp)
                    )

                    // Seamless 1-Tap Soundscape Crossfade Bar
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(AmbientSoundType.entries) { sound ->
                            ShiftFilterChip(
                                selected = activeSound == sound,
                                onClick = {
                                    if (isPlaying) {
                                        soundEngine.switchSoundLive(sound)
                                    } else {
                                        soundEngine.start(sound, hardStopMinutes = 20)
                                    }
                                },
                                label = sound.label,
                                accentColor = SleepTeal,
                                modifier = Modifier.testTag("studio_sound_${sound.id}")
                            )
                        }
                    }

                    Text(
                        text = activeSound.description,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )

                    // Warm Ambient Pad Layer Toggle (Lush Breathing Dadd9 Chord)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(NightSlate, RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Warm Breathing Ambient Pad", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                            Text(
                                text = "Blends a soft Dadd9 sleep chord pulsing at a calm 10s breath rhythm.",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Switch(
                            checked = warmPadEnabled,
                            onCheckedChange = { soundEngine.setWarmPadEnabled(it) },
                            colors = shiftSwitchColors(),
                            modifier = Modifier.testTag("warm_pad_toggle")
                        )
                    }

                    // Master Volume & Tone Warmth Sliders
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.VolumeUp, contentDescription = null, tint = SleepIce, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Volume", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            }
                            Text("${(volume * 100).toInt()}%", style = TabularSmallStyle, color = SleepIce)
                        }
                        Slider(
                            value = volume,
                            onValueChange = { soundEngine.setVolume(it) },
                            valueRange = 0.05f..1.0f,
                            colors = shiftSliderColors()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Tone Warmth", style = MaterialTheme.typography.labelMedium, color = TextPrimary)
                            Text(
                                text = when {
                                    brightness < 0.30f -> "Deep Cozy"
                                    brightness < 0.70f -> "Warm Velvet"
                                    else -> "Airy Crisp"
                                },
                                style = TabularSmallStyle,
                                color = SleepTeal
                            )
                        }
                        Slider(
                            value = brightness,
                            onValueChange = { soundEngine.setBrightness(it) },
                            valueRange = 0.0f..1.0f,
                            colors = shiftSliderColors()
                        )
                    }
                }
            }
        }

        // Category Filter Row
        item {
            Text("CURATED SHIFT SESSIONS (12 TRACKS)", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
            Spacer(Modifier.height(8.dp))
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(categories) { cat ->
                    ShiftFilterChip(
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        label = cat,
                        accentColor = SleepIce,
                        modifier = Modifier.testTag("library_cat_$cat")
                    )
                }
            }
        }

        items(filtered, key = { it.id }) { track ->
            val playingThis = isPlaying && activeTrackId == track.id
            val unlocked = isPro || track.isFreeDailyPick

            ShiftCard(
                borderColor = if (playingThis) SleepIce else BorderHairline
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(track.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                                if (track.isFreeDailyPick && !isPro) {
                                    Spacer(Modifier.width(8.dp))
                                    Surface(shape = RoundedCornerShape(6.dp), color = SleepTeal.copy(alpha = 0.16f)) {
                                        Text(
                                            text = "FREE PICK",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SleepTeal,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            Text(
                                text = "${track.durationMin} min • ${track.soundType.label} • Auto-stop armed",
                                style = TabularSmallStyle,
                                color = TextSecondary
                            )
                        }

                        if (unlocked) {
                            Button(
                                onClick = {
                                    if (playingThis) {
                                        soundEngine.stop()
                                        activeTrackId = null
                                    } else {
                                        activeTrackId = track.id
                                        soundEngine.start(track.soundType, track.durationMin, withWarmPad = true)
                                    }
                                },
                                modifier = Modifier.testTag("play_track_${track.id}"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (playingThis) ShiftAmber else SleepIce,
                                    contentColor = NightSlate
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(
                                    imageVector = if (playingThis) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = if (playingThis) "Stop" else "Play",
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (playingThis) "${remainingSec / 60}m" else "Play",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            Button(
                                onClick = { onOpenPaywall("library_track") },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = CardElevated,
                                    contentColor = TextSecondary
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = "Pro track", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Pro")
                            }
                        }
                    }

                    OneLineWhyCallout(text = track.oneLineWhy, accentColor = SleepIce)

                    AnimatedVisibility(visible = playingThis) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(NightSlate, RoundedCornerShape(10.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("SESSION CUES", style = MaterialTheme.typography.labelSmall, color = SleepTeal)
                            track.guidanceSteps.forEachIndexed { i, stepText ->
                                Text("${i + 1}. $stepText", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            }
                        }
                    }
                }
            }
        }

        item { MedicalDisclaimerFooter() }
    }
}

@Composable
private fun AcousticWaveformBar(
    isPlaying: Boolean,
    level: Float,
    modifier: Modifier = Modifier
) {
    val infinite = rememberInfiniteTransition(label = "audio_wave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * Math.PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "audio_wave_phase"
    )

    Canvas(modifier = modifier) {
        val bars = 28
        val slotW = size.width / bars
        val barW = (slotW * 0.52f).coerceAtLeast(3.dp.toPx())
        val midY = size.height / 2f
        val maxHalfH = size.height * 0.44f

        for (i in 0 until bars) {
            val norm = i.toFloat() / (bars - 1)
            val edgeWindow = sin(norm * Math.PI).toFloat()
            val amp = if (isPlaying) {
                val wave = 0.45f + 0.55f * kotlin.math.abs(sin(phase + i * 0.42f))
                val reactive = (0.35f + level * 1.15f).coerceIn(0.35f, 1.0f)
                (maxHalfH * edgeWindow * wave * reactive).coerceAtLeast(3.dp.toPx())
            } else {
                (3.dp.toPx() + 3.dp.toPx() * edgeWindow)
            }
            val x = i * slotW + (slotW - barW) / 2f
            drawRoundRect(
                color = if (isPlaying) {
                    if (i % 3 == 0) SleepTeal else SleepIce.copy(alpha = 0.85f)
                } else BorderHairline,
                topLeft = Offset(x, midY - amp),
                size = Size(barW, amp * 2f),
                cornerRadius = CornerRadius(barW / 2f)
            )
        }
    }
}
