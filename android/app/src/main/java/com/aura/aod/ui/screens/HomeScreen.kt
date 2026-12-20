package com.aura.aod.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.aura.aod.data.AuraUiSettings
import com.aura.aod.data.DeviceDiagnostics
import com.aura.aod.data.VectorStatus
import com.aura.aod.render.AuraBitmapRenderer
import com.aura.aod.render.AuraRenderRequest
import com.aura.aod.render.SampleTracks
import com.aura.aod.ui.components.AuraCard
import com.aura.aod.ui.components.AuraSectionLabel
import com.aura.aod.ui.components.AuraStatusPill
import com.aura.aod.ui.components.AuraSwitchRow
import com.aura.aod.ui.theme.AuraColors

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
    val track = SampleTracks.all[selectedTrackIndex]

    val previewBitmap: Bitmap = remember(track.id, settings.toRenderOptions(), previewRedacted) {
        AuraBitmapRenderer.render(
            AuraRenderRequest(
                title = track.title,
                artist = track.artist,
                packageName = "preview",
                durationMs = track.durationMs,
                positionMs = track.positionMs,
                isPlaying = true,
                width = 480,
                height = 960,
                redacted = previewRedacted,
                auraColors = track.colors,
                lyrics = track.sampleLyrics,
                options = settings.toRenderOptions()
            )
        )
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AuraColors.PureBlack),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Aura AOD",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "System Doze Controller",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                AuraStatusPill(
                    label = when {
                        !vectorStatus.connected -> "Vector Offline"
                        !vectorStatus.hasSystemUiScope -> "Scope Needed"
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

        // Hero OLED AOD Preview
        item {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    modifier = Modifier
                        .width(216.dp)
                        .aspectRatio(0.5f)
                        .clickable { previewRedacted = !previewRedacted },
                    shape = RoundedCornerShape(32.dp),
                    color = AuraColors.PureBlack,
                    border = BorderStroke(1.5.dp, Color.White.copy(alpha = 0.14f))
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "Aura AOD Live Preview",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(30.dp))
                        )
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 10.dp),
                            shape = RoundedCornerShape(50),
                            color = Color.Black.copy(alpha = 0.65f),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
                        ) {
                            Text(
                                text = if (previewRedacted) "PRIVATE LOCKSCREEN" else "TAP TO PREVIEW PRIVATE",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(SampleTracks.all) { index, item ->
                        FilterChip(
                            selected = selectedTrackIndex == index,
                            onClick = { selectedTrackIndex = index },
                            label = { Text(item.title, style = MaterialTheme.typography.bodySmall) }
                        )
                    }
                }
            }
        }

        item {
            AuraSectionLabel("Master Control")
            AuraCard {
                AuraSwitchRow(
                    title = "Enable Aura AOD",
                    subtitle = if (settings.masterEnabled) {
                        "Writes doze_always_on = 1 while allowlisted music is active"
                    } else {
                        "Kill switch ON — restores original doze_always_on immediately"
                    },
                    checked = settings.masterEnabled,
                    onCheckedChange = { enabled ->
                        onUpdateSettings { it.copy(masterEnabled = enabled) }
                    }
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "AOD Mode",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !settings.phase2CustomAod,
                        onClick = { onUpdateSettings { it.copy(phase2CustomAod = false) } },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2)
                    ) {
                        Text("Phase 1: Stock")
                    }
                    SegmentedButton(
                        selected = settings.phase2CustomAod,
                        onClick = { onUpdateSettings { it.copy(phase2CustomAod = true) } },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2)
                    ) {
                        Text("Phase 2: Aura")
                    }
                }
                Text(
                    text = if (settings.phase2CustomAod) {
                        "Replaces keyguard clock & notification icons while dozing using Aura's static OLED bitmap."
                    } else {
                        "Recommended first test: keeps ROM's stock AOD, only toggles doze_always_on during music."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            AuraSectionLabel("Live State")
            AuraCard {
                KeyValueRow("Allowlisted Players", "${settings.allowedPackages.size} apps" + if (settings.allowAllMediaApps) " (All allowed)" else "")
                KeyValueRow("Off Debounce", "${settings.offDebounceMs / 1000f}s")
                KeyValueRow("ROM AOD Available", if (diagnostics.aodConfigAvailable) "Yes" else "No (overlay needed)")
                KeyValueRow("Current doze_always_on", diagnostics.currentDozeAlwaysOn.toString())
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun KeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
