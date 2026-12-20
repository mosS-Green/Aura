package com.aura.aod.ui.screens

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aura.aod.data.AuraUiSettings
import com.aura.aod.data.DeviceDiagnostics
import com.aura.aod.data.SystemDiagnostics
import com.aura.aod.data.VectorStatus
import com.aura.aod.ui.components.AuraCard
import com.aura.aod.ui.components.AuraCommandRow
import com.aura.aod.ui.components.AuraSectionLabel
import com.aura.aod.ui.components.AuraSliderRow
import com.aura.aod.ui.components.AuraSwitchRow
import com.aura.aod.ui.theme.AuraColors
import kotlin.math.roundToInt

@Composable
fun SystemScreen(
    settings: AuraUiSettings,
    vectorStatus: VectorStatus,
    diagnostics: DeviceDiagnostics,
    onUpdateSettings: ((AuraUiSettings) -> AuraUiSettings) -> Unit,
    onRequestScope: () -> Unit,
    onHotReload: () -> Unit,
    onRefreshDiagnostics: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(AuraColors.PureBlack),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                Text(
                    text = "Controller & Diagnostics",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Phase 1/2 timing, Vector IPC, and device verification",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            AuraSectionLabel("Phase 1 Lifecycle Timing")
            AuraCard {
                AuraSliderRow(
                    title = "Off-Transition Debounce",
                    valueLabel = "${settings.offDebounceMs / 1000f}s",
                    value = (settings.offDebounceMs / 1000f),
                    valueRange = 0f..15f,
                    steps = 14,
                    onValueChange = { secs ->
                        onUpdateSettings { it.copy(offDebounceMs = (secs.roundToInt() * 1000)) }
                    }
                )
                AuraSliderRow(
                    title = "Turn Off After Paused",
                    valueLabel = if (settings.pauseTimeoutMinutes == 0) "Never" else "${settings.pauseTimeoutMinutes} min",
                    value = settings.pauseTimeoutMinutes.toFloat(),
                    valueRange = 0f..60f,
                    onValueChange = { mins ->
                        onUpdateSettings { it.copy(pauseTimeoutMinutes = mins.roundToInt()) }
                    }
                )
                AuraSwitchRow(
                    title = "Wake-Then-Sleep Cycle",
                    subtitle = "Experimental: briefly wakes & sleeps if setting doze_always_on=1 while screen is already off leaves wakefulness Asleep",
                    checked = settings.wakeSleepCycle,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(wakeSleepCycle = v) } }
                )
                AuraSwitchRow(
                    title = "Verbose Debug Logs",
                    subtitle = "Logs media transitions and hook resolution under tag AuraAOD",
                    checked = settings.verboseLogs,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(verboseLogs = v) } }
                )
            }
        }

        item {
            AuraSectionLabel("Vector / LibXposed Status")
            AuraCard {
                DiagRow("Connected", if (vectorStatus.connected) "Yes" else "No")
                if (vectorStatus.connected) {
                    DiagRow("Framework", "${vectorStatus.frameworkName} v${vectorStatus.frameworkVersion}")
                    DiagRow("API Version", vectorStatus.apiVersion.toString())
                    DiagRow("SystemUI Scope", if (vectorStatus.hasSystemUiScope) "Granted" else "Missing")
                    DiagRow("Remote Prefs", if (vectorStatus.hasRemoteCap) "Supported" else "Unavailable")
                }
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (vectorStatus.connected && !vectorStatus.hasSystemUiScope) {
                        Button(onClick = onRequestScope, modifier = Modifier.weight(1f)) {
                            Text("Request Scope")
                        }
                    }
                    OutlinedButton(
                        onClick = onHotReload,
                        enabled = vectorStatus.connected,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Hot Reload")
                    }
                }
            }
        }

        item {
            AuraSectionLabel("Device Readiness")
            AuraCard {
                DiagRow("Device", diagnostics.deviceModel)
                DiagRow("Android", "${diagnostics.androidVersion} (API ${diagnostics.apiLevel})")
                DiagRow("config_dozeAlwaysOnDisplayAvailable", diagnostics.aodConfigAvailable.toString())
                DiagRow("Current doze_always_on", diagnostics.currentDozeAlwaysOn.toString())
                DiagRow("Lockscreen Private Allowed", diagnostics.lockscreenAllowPrivate.toString())
                if (!diagnostics.aodConfigAvailable) {
                    Text(
                        text = "Tip: Install the optional ksu-overlay KernelSU module to set config_dozeAlwaysOnDisplayAvailable=true.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AuraColors.StatusWarn
                    )
                }
                OutlinedButton(onClick = onRefreshDiagnostics, modifier = Modifier.fillMaxWidth()) {
                    Text("Refresh Device Check")
                }
            }
        }

        item {
            AuraSectionLabel("Dev Loop & Verification")
            AuraCard {
                AuraCommandRow(
                    title = "Reload SystemUI hooks",
                    command = SystemDiagnostics.CMD_RELOAD_SYSTEMUI,
                    onCopied = { onShowMessage("Copied: $it") }
                )
                AuraCommandRow(
                    title = "Stream AuraAOD logs",
                    command = SystemDiagnostics.CMD_LOGCAT,
                    onCopied = { onShowMessage("Copied: $it") }
                )
                AuraCommandRow(
                    title = "Verify Dozing & DOZE display state",
                    command = SystemDiagnostics.CMD_VERIFY_POWER,
                    onCopied = { onShowMessage("Copied: $it") }
                )
                AuraCommandRow(
                    title = "Root fallback (AOD off)",
                    command = SystemDiagnostics.CMD_FALLBACK_AOD_OFF,
                    onCopied = { onShowMessage("Copied: $it") }
                )
            }
        }

        item {
            AuraSectionLabel("Safety & Roadmap")
            AuraCard {
                Text(
                    text = "System Rules Respected",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Aura only toggles Settings.Secure.doze_always_on for the current user. Battery saver, low battery, AOD schedules, pocket/face-down sensors, and charging-only options stay in full control.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Phase 3 (Optional): SurfaceControlViewHost live UI will be added only after Phase 1 & Phase 2 are verified on AxionOS 16 / POCO X7 Pro. KernelSU safe mode disables all modules as last-resort recovery.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}

@Composable
private fun DiagRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
