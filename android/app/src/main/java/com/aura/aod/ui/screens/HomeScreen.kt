package com.aura.aod.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aura.aod.data.AuraUiSettings
import com.aura.aod.data.DeviceDiagnostics
import com.aura.aod.data.VectorStatus
import com.aura.aod.render.SampleTrack
import com.aura.aod.render.SampleTracks
import com.aura.aod.ui.components.AuraCard
import com.aura.aod.ui.components.AuraSectionLabel
import com.aura.aod.ui.components.AuraStatusPill
import com.aura.aod.ui.components.AuraSwitchRow
import com.aura.aod.ui.theme.AuraColors
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    settings: AuraUiSettings,
    vectorStatus: VectorStatus,
    diagnostics: DeviceDiagnostics,
    onUpdateSettings: ((AuraUiSettings) -> AuraUiSettings) -> Unit
) {
    var selectedTrackIndex by rememberSaveable { mutableIntStateOf(0) }
    var previewRedacted by rememberSaveable { mutableStateOf(false) }
    var isPreviewPlaying by rememberSaveable { mutableStateOf(true) }
    val track = SampleTracks.all[selectedTrackIndex]
    var previewPosMs by remember(selectedTrackIndex) { mutableLongStateOf(track.positionMs) }

    LaunchedEffect(selectedTrackIndex, isPreviewPlaying, settings.dynamicAodMode) {
        if (!isPreviewPlaying || !settings.dynamicAodMode) return@LaunchedEffect
        while (true) {
            delay(1000L)
            previewPosMs = if (previewPosMs + 1000L >= track.durationMs) 0L else previewPosMs + 1000L
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AuraColors.PureBlack),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Aura AOD",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Ambient music doze display",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AuraStatusPill(
                    label = when {
                        !vectorStatus.connected -> "Offline"
                        !vectorStatus.hasSystemUiScope -> "No Scope"
                        settings.masterEnabled -> "Active"
                        else -> "Standby"
                    },
                    dotColor = when {
                        !vectorStatus.connected -> AuraColors.StatusError
                        !vectorStatus.hasSystemUiScope -> AuraColors.StatusWarn
                        settings.masterEnabled -> AuraColors.StatusOk
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }

        // Hero Interactive Live Preview
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                InteractiveAodPreview(
                    track = track,
                    settings = settings,
                    positionMs = previewPosMs,
                    isPlaying = isPreviewPlaying,
                    redacted = previewRedacted,
                    onPrev = {
                        selectedTrackIndex = (selectedTrackIndex - 1 + SampleTracks.all.size) % SampleTracks.all.size
                    },
                    onPlayPause = { isPreviewPlaying = !isPreviewPlaying },
                    onNext = {
                        selectedTrackIndex = (selectedTrackIndex + 1) % SampleTracks.all.size
                    }
                )

                Spacer(modifier = Modifier.height(14.dp))

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 4.dp)
                ) {
                    item {
                        FilterChip(
                            selected = previewRedacted,
                            onClick = { previewRedacted = !previewRedacted },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("Private") }
                        )
                    }
                    itemsIndexed(SampleTracks.all) { index, item ->
                        FilterChip(
                            selected = selectedTrackIndex == index,
                            onClick = { selectedTrackIndex = index },
                            label = { Text(item.title) }
                        )
                    }
                }
            }
        }

        // Master Switch Hero Card
        item {
            AuraCard(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
                AuraSwitchRow(
                    title = "Enable Aura AOD",
                    subtitle = if (settings.masterEnabled) {
                        "Turns on system doze AOD while music is active"
                    } else {
                        "Off — original doze_always_on restored"
                    },
                    checked = settings.masterEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(masterEnabled = enabled) }
                    }
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !settings.phase2CustomAod,
                        onClick = { onUpdateSettings { it.copy(phase2CustomAod = false) } },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("Stock AOD", style = MaterialTheme.typography.labelLarge)
                    }
                    SegmentedButton(
                        selected = settings.phase2CustomAod,
                        onClick = { onUpdateSettings { it.copy(phase2CustomAod = true) } },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("Aura AOD", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        item {
            AuraSectionLabel("Quick Status")
            AuraCard {
                StatusStatRow("Allowlist", if (settings.allowAllMediaApps) "All media apps" else "${settings.allowedPackages.size} players")
                StatusStatRow("Mode", if (settings.dynamicAodMode) "Dynamic (live)" else "Static (minute tick)")
                StatusStatRow("ROM AOD Flag", if (diagnostics.aodConfigAvailable) "Supported" else "Overlay needed")
                StatusStatRow("doze_always_on", diagnostics.currentDozeAlwaysOn.toString())
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun InteractiveAodPreview(
    track: SampleTrack,
    settings: AuraUiSettings,
    positionMs: Long,
    isPlaying: Boolean,
    redacted: Boolean,
    onPrev: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit
) {
    val brightness = (settings.aodBrightnessPercent / 100f).coerceIn(0.25f, 1f)
    val c0 by animateColorAsState(Color(track.colors[0]), tween(700), label = "c0")
    val c1 by animateColorAsState(Color(track.colors[1]), tween(700), label = "c1")
    val c2 by animateColorAsState(Color(track.colors[2]), tween(700), label = "c2")

    val infinite = rememberInfiniteTransition(label = "aura_drift")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2.0).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 12_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "phase"
    )
    val effectivePhase = if (settings.dynamicAodMode && isPlaying) phase else 0f

    val clockText = remember(settings.clock24h) {
        val pattern = if (settings.clock24h) "HH:mm" else "h:mm"
        SimpleDateFormat(pattern, Locale.getDefault()).format(Date())
    }
    val dateText = remember {
        SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(Date()).uppercase(Locale.getDefault())
    }

    val lyricWeight = when (settings.lyricStrokeLevel.coerceIn(0, 4)) {
        0 -> FontWeight.Light
        1 -> FontWeight.Normal
        2 -> FontWeight.Medium
        3 -> FontWeight.SemiBold
        else -> FontWeight.Bold
    }

    Surface(
        modifier = Modifier
            .width(256.dp)
            .aspectRatio(0.47f),
        shape = RoundedCornerShape(36.dp),
        color = AuraColors.PureBlack,
        border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.16f))
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Dynamic moving ambient aura canvas
            if (settings.showBgAura && !settings.minimalMode && settings.auraIntensityPercent > 0) {
                val intensity = (settings.auraIntensityPercent / 100f) * brightness
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val minDim = min(size.width, size.height)
                    val cx = size.width * 0.5f
                    val cy = size.height * 0.48f
                    val baseR = minDim * 0.48f

                    val b1 = Offset(
                        cx - baseR * 0.2f + sin(effectivePhase) * baseR * 0.26f,
                        cy - baseR * 0.15f + cos(effectivePhase) * baseR * 0.22f
                    )
                    val b2 = Offset(
                        cx + baseR * 0.2f + cos(effectivePhase + 1.2f) * baseR * 0.28f,
                        cy + baseR * 0.18f + sin(effectivePhase + 0.8f) * baseR * 0.24f
                    )
                    val b3 = Offset(
                        cx + sin(effectivePhase * 1f + 2.4f) * baseR * 0.18f,
                        cy + cos(effectivePhase * 1f + 2.0f) * baseR * 0.18f
                    )

                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(c0.copy(alpha = 0.72f * intensity), Color.Transparent),
                            center = b1,
                            radius = baseR * 1.0f
                        ),
                        center = b1,
                        radius = baseR * 1.0f
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(c1.copy(alpha = 0.62f * intensity), Color.Transparent),
                            center = b2,
                            radius = baseR * 0.95f
                        ),
                        center = b2,
                        radius = baseR * 0.95f
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(c2.copy(alpha = 0.50f * intensity), Color.Transparent),
                            center = b3,
                            radius = baseR * 0.82f
                        ),
                        center = b3,
                        radius = baseR * 0.82f
                    )
                }
            }

            // Full-height structured content (top / center / bottom — never clipped!)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                // TOP
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (settings.showClock) {
                        Text(
                            text = clockText,
                            fontSize = 32.sp,
                            fontWeight = FontWeight.Light,
                            color = Color.White.copy(alpha = 0.92f * brightness)
                        )
                        if (settings.showDate) {
                            Text(
                                text = dateText,
                                fontSize = 9.sp,
                                letterSpacing = 1.6.sp,
                                color = Color.White.copy(alpha = 0.55f * brightness)
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    if (!redacted) {
                        Text(
                            text = track.title,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.95f * brightness),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = track.artist.uppercase(Locale.getDefault()),
                            fontSize = 9.5.sp,
                            letterSpacing = 1.8.sp,
                            color = Color.White.copy(alpha = 0.58f * brightness),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }

                // CENTER: narrower moving lyrics
                Box(
                    modifier = Modifier
                        .fillMaxWidth(settings.lyricWidthPercent / 100f)
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    if (redacted) {
                        Text(
                            text = "NOW PLAYING",
                            fontSize = 10.sp,
                            letterSpacing = 2.2.sp,
                            color = Color.White.copy(alpha = 0.62f * brightness)
                        )
                    } else if (!settings.minimalMode && settings.showLyrics && track.sampleLyrics.isNotEmpty()) {
                        val activeIdx = track.sampleLyrics.indexOfLast { it.timeMs <= positionMs }.coerceAtLeast(0)
                        val activeLine = track.sampleLyrics[activeIdx]
                        val prevLine = track.sampleLyrics.getOrNull(activeIdx - 1)
                        val nextLine = track.sampleLyrics.getOrNull(activeIdx + 1)

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            if (prevLine != null) {
                                Text(
                                    text = prevLine.text,
                                    fontSize = (settings.lyricTextSizeSp * 0.44f).sp,
                                    color = Color.White.copy(alpha = 0.30f * brightness),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                            }
                            AnimatedContent(
                                targetState = activeLine.text,
                                transitionSpec = {
                                    (fadeIn(tween(260)) + slideInVertically { it / 3 }) togetherWith
                                        (fadeOut(tween(180)) + slideOutVertically { -it / 3 })
                                },
                                label = "lyric_slide"
                            ) { text ->
                                Text(
                                    text = text,
                                    fontSize = (settings.lyricTextSizeSp * 0.64f).sp,
                                    lineHeight = (settings.lyricTextSizeSp * 0.78f).sp,
                                    fontWeight = lyricWeight,
                                    color = Color.White.copy(alpha = 0.96f * brightness),
                                    textAlign = TextAlign.Center
                                )
                            }
                            if (nextLine != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = nextLine.text,
                                    fontSize = (settings.lyricTextSizeSp * 0.44f).sp,
                                    color = Color.White.copy(alpha = 0.30f * brightness),
                                    textAlign = TextAlign.Center,
                                    maxLines = 2
                                )
                            }
                        }
                    }
                }

                // BOTTOM: progress bar + minimal controls (unobstructed!)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (!redacted && settings.showProgress && track.durationMs > 0L) {
                        val frac = (positionMs.toFloat() / track.durationMs.toFloat()).coerceIn(0f, 1f)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = formatMs(positionMs),
                                fontSize = 9.sp,
                                color = Color.White.copy(alpha = 0.62f * brightness)
                            )
                            Text(
                                text = formatMs(track.durationMs),
                                fontSize = 9.sp,
                                color = Color.White.copy(alpha = 0.62f * brightness)
                            )
                        }
                        Spacer(modifier = Modifier.height(5.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(alpha = 0.18f * brightness))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(frac)
                                    .height(3.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.92f * brightness))
                            )
                        }
                    }

                    if (!redacted && settings.showControls) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(20.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SkipPrevious,
                                contentDescription = "Previous",
                                tint = Color.White.copy(alpha = 0.72f * brightness),
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable { onPrev() }
                            )
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.12f * brightness))
                                    .clickable { onPlayPause() },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (isPlaying) "Pause" else "Play",
                                    tint = Color.White.copy(alpha = 0.96f * brightness),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Icon(
                                imageVector = Icons.Rounded.SkipNext,
                                contentDescription = "Next",
                                tint = Color.White.copy(alpha = 0.72f * brightness),
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .clickable { onNext() }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatusStatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun formatMs(ms: Long): String {
    val totalSec = (ms.coerceAtLeast(0L) / 1000L)
    return String.format(Locale.US, "%d:%02d", totalSec / 60L, totalSec % 60L)
}
