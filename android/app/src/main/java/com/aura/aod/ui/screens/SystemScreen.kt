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
import com.aura.aod.ui.components.AuraDivider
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
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 4.dp)) {
                Text(
                    text = "System",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Timing, Vector bridge, and diagnostics",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            AuraSectionLabel("Lifecycle Timing")
            AuraCard {
                AuraSliderRow(
                    title = "Off Debounce",
                    valueLabel = "${settings.offDebounceMs / 1000}s",
                    value = settings.offDebounceMs / 1000f,
                    valueRange = 0f..15f,
                    steps = 14,
                    onValueChange = { secs ->
                        onUpdateSettings { it.copy(offDebounceMs = secs.roundToInt() * 1000) }
                    }
                )
                AuraSliderRow(
                    title = "Pause Auto-Off",
                    valueLabel = if (settings.pauseTimeoutMinutes == 0) "Never" else "${settings.pauseTimeoutMinutes} min",
                    value = settings.pauseTimeoutMinutes.toFloat(),
                    valueRange = 0f..60f,
                    onValueChange = { mins ->
                        onUpdateSettings { it.copy(pauseTimeoutMinutes = mins.roundToInt()) }
                    }
                )
                AuraDivider()
                AuraSwitchRow(
                    title = "Wake-Then-Sleep Cycle",
                    subtitle = "Experimental: wakes briefly if screen-off doze doesn't start immediately",
                    checked = settings.wakeSleepCycle,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(wakeSleepCycle = v) } }
                )
                AuraSwitchRow(
                    title = "Verbose Logs",
                    subtitle = "Logs transitions under tag AuraAOD",
                    checked = settings.verboseLogs,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(verboseLogs = v) } }
                )
            }
        }

        item {
            AuraSectionLabel("Vector Status")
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
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (vectorStatus.connected && !vectorStatus.hasSystemUiScope) {
                        Button(
                            onClick = onRequestScope,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Text("Request Scope")
                        }
                    }
                    OutlinedButton(
                        onClick = onHotReload,
                        enabled = vectorStatus.connected,
                        modifier = Modifier.weight(1f).height(48.dp)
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
                DiagRow("AOD Config Flag", diagnostics.aodConfigAvailable.toString())
                DiagRow("doze_always_on", diagnostics.currentDozeAlwaysOn.toString())
                DiagRow("Private Lockscreen", if (diagnostics.lockscreenAllowPrivate) "Allowed" else "Hidden")
                if (!diagnostics.aodConfigAvailable) {
                    Text(
                        text = "Install the optional KernelSU overlay to enable config_dozeAlwaysOnDisplayAvailable.",
                        style = MaterialTheme.typography.bodySmall,
                        color = AuraColors.StatusWarn
                    )
                }
                OutlinedButton(
                    onClick = onRefreshDiagnostics,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Refresh Check")
                }
            }
        }

        item {
            AuraSectionLabel("Commands")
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
                    title = "Verify Dozing & DOZE display",
                    command = SystemDiagnostics.CMD_VERIFY_POWER,
                    onCopied = { onShowMessage("Copied: $it") }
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
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 12.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
