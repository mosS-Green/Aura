package com.aura.aod.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aura.aod.data.AuraUiSettings
import com.aura.aod.ui.components.AuraCard
import com.aura.aod.ui.components.AuraSectionLabel
import com.aura.aod.ui.components.AuraSliderRow
import com.aura.aod.ui.components.AuraSwitchRow
import com.aura.aod.ui.theme.AuraColors
import kotlin.math.roundToInt

@Composable
fun DesignScreen(
    settings: AuraUiSettings,
    onUpdateSettings: ((AuraUiSettings) -> AuraUiSettings) -> Unit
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
                    text = "AOD Appearance",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Pure OLED black canvas tuned for low average pixel level",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            AuraSectionLabel("Aura & Luminance")
            AuraCard {
                AuraSliderRow(
                    title = "AOD Brightness (APL)",
                    valueLabel = "${settings.aodBrightnessPercent}%",
                    value = settings.aodBrightnessPercent.toFloat(),
                    valueRange = 20f..85f,
                    onValueChange = { v -> onUpdateSettings { it.copy(aodBrightnessPercent = v.roundToInt()) } }
                )
                AuraSliderRow(
                    title = "Ambient Aura Intensity",
                    valueLabel = "${settings.auraIntensityPercent}%",
                    value = settings.auraIntensityPercent.toFloat(),
                    valueRange = 0f..100f,
                    enabled = !settings.minimalMode,
                    onValueChange = { v -> onUpdateSettings { it.copy(auraIntensityPercent = v.roundToInt()) } }
                )
                AuraSliderRow(
                    title = "Film Grain Texture",
                    valueLabel = "${settings.grainPercent}%",
                    value = settings.grainPercent.toFloat(),
                    valueRange = 0f..100f,
                    enabled = !settings.minimalMode,
                    onValueChange = { v -> onUpdateSettings { it.copy(grainPercent = v.roundToInt()) } }
                )
                AuraSwitchRow(
                    title = "Minimal Text-Only Mode",
                    subtitle = "Disables ambient aura & lyrics for minimum OLED power",
                    checked = settings.minimalMode,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(minimalMode = v) } }
                )
            }
        }

        item {
            AuraSectionLabel("Elements")
            AuraCard {
                AuraSwitchRow(
                    title = "Show Clock",
                    subtitle = "Static thin clock refreshed on minute tick",
                    checked = settings.showClock,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showClock = v) } }
                )
                AuraSwitchRow(
                    title = "24-Hour Format",
                    subtitle = "Uses HH:mm instead of h:mm",
                    checked = settings.clock24h,
                    enabled = settings.showClock,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(clock24h = v) } }
                )
                AuraSwitchRow(
                    title = "Show Date",
                    subtitle = "Subtle uppercase date beneath the clock",
                    checked = settings.showDate,
                    enabled = settings.showClock,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showDate = v) } }
                )
                AuraSwitchRow(
                    title = "Show Progress Bar",
                    subtitle = "Ultra-thin static bar updated on track change & minute tick",
                    checked = settings.showProgress,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showProgress = v) } }
                )
                AuraSwitchRow(
                    title = "Synced Lyrics Snapshot (lrclib.net)",
                    subtitle = "Opt-in HTTPS fetch once per track change; zero polling during doze",
                    checked = settings.showLyrics,
                    enabled = !settings.minimalMode,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showLyrics = v) } }
                )
            }
        }

        item {
            AuraSectionLabel("Burn-In & Privacy")
            AuraCard {
                AuraSliderRow(
                    title = "Max Horizontal Shift",
                    valueLabel = "±${settings.burnInMaxX} px",
                    value = settings.burnInMaxX.toFloat(),
                    valueRange = 0f..32f,
                    onValueChange = { v -> onUpdateSettings { it.copy(burnInMaxX = v.roundToInt()) } }
                )
                AuraSliderRow(
                    title = "Max Vertical Shift",
                    valueLabel = "±${settings.burnInMaxY} px",
                    value = settings.burnInMaxY.toFloat(),
                    valueRange = 0f..48f,
                    onValueChange = { v -> onUpdateSettings { it.copy(burnInMaxY = v.roundToInt()) } }
                )
                AuraSwitchRow(
                    title = "Hide Sensitive Content",
                    subtitle = "Redacts title, artist & lyrics on secure lockscreen when private notifications are hidden",
                    checked = settings.hideOnSensitive,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(hideOnSensitive = v) } }
                )
            }
        }

        item {
            AuraSectionLabel("Settings App Theme")
            AuraCard {
                AuraSwitchRow(
                    title = "Material You Dynamic Color",
                    subtitle = "Uses wallpaper accent colors on Android 12+ over pure OLED black",
                    checked = settings.useDynamicColor,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(useDynamicColor = v) } }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
