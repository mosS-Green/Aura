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
import com.aura.aod.ui.components.AuraDivider
import com.aura.aod.ui.components.AuraSectionLabel
import com.aura.aod.ui.components.AuraSliderRow
import com.aura.aod.ui.components.AuraSwitchRow
import com.aura.aod.ui.theme.AuraColors
import kotlin.math.roundToInt

private val STROKE_LABELS = listOf("Thin", "Regular", "Medium", "SemiBold", "Bold+")

@Composable
fun DesignScreen(
    settings: AuraUiSettings,
    onUpdateSettings: ((AuraUiSettings) -> AuraUiSettings) -> Unit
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
                    text = "Design",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Tune aura motion, lyrics, and safe margins",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            AuraSectionLabel("Aura & Motion")
            AuraCard {
                AuraSwitchRow(
                    title = "Dynamic AOD Mode",
                    subtitle = "Live moving aura, synced lyrics, ticking progress & controls (uses more battery than static mode)",
                    checked = settings.dynamicAodMode,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(dynamicAodMode = v) } }
                )
                AuraDivider()
                AuraSwitchRow(
                    title = "Background Aura",
                    subtitle = "Animated ambient glow tinted from album art",
                    checked = settings.showBgAura,
                    enabled = !settings.minimalMode,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showBgAura = v) } }
                )
                AuraSliderRow(
                    title = "Aura Intensity",
                    valueLabel = "${settings.auraIntensityPercent}%",
                    value = settings.auraIntensityPercent.toFloat(),
                    valueRange = 0f..100f,
                    enabled = settings.showBgAura && !settings.minimalMode,
                    onValueChange = { v -> onUpdateSettings { it.copy(auraIntensityPercent = v.roundToInt()) } }
                )
                AuraSliderRow(
                    title = "Film Grain",
                    valueLabel = "${settings.grainPercent}%",
                    value = settings.grainPercent.toFloat(),
                    valueRange = 0f..100f,
                    enabled = settings.showBgAura && !settings.minimalMode,
                    onValueChange = { v -> onUpdateSettings { it.copy(grainPercent = v.roundToInt()) } }
                )
                AuraSliderRow(
                    title = "Overall Brightness",
                    valueLabel = "${settings.aodBrightnessPercent}%",
                    value = settings.aodBrightnessPercent.toFloat(),
                    valueRange = 20f..100f,
                    onValueChange = { v -> onUpdateSettings { it.copy(aodBrightnessPercent = v.roundToInt()) } }
                )
                AuraDivider()
                AuraSwitchRow(
                    title = "Minimal Text-Only Mode",
                    subtitle = "Hides aura and lyrics for lowest OLED draw",
                    checked = settings.minimalMode,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(minimalMode = v) } }
                )
            }
        }

        item {
            AuraSectionLabel("Lyrics")
            AuraCard {
                AuraSwitchRow(
                    title = "Show Synced Lyrics",
                    subtitle = "Fetched via lrclib.net once per track change",
                    checked = settings.showLyrics,
                    enabled = !settings.minimalMode,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showLyrics = v) } }
                )
                AuraSliderRow(
                    title = "Font Size",
                    valueLabel = "${settings.lyricTextSizeSp} sp",
                    value = settings.lyricTextSizeSp.toFloat(),
                    valueRange = 16f..34f,
                    enabled = settings.showLyrics && !settings.minimalMode,
                    onValueChange = { v -> onUpdateSettings { it.copy(lyricTextSizeSp = v.roundToInt()) } }
                )
                AuraSliderRow(
                    title = "Font Stroke / Weight",
                    valueLabel = STROKE_LABELS[settings.lyricStrokeLevel.coerceIn(0, 4)],
                    value = settings.lyricStrokeLevel.toFloat(),
                    valueRange = 0f..4f,
                    steps = 3,
                    enabled = settings.showLyrics && !settings.minimalMode,
                    onValueChange = { v -> onUpdateSettings { it.copy(lyricStrokeLevel = v.roundToInt()) } }
                )
                AuraSliderRow(
                    title = "Line Width",
                    valueLabel = "${settings.lyricWidthPercent}%",
                    value = settings.lyricWidthPercent.toFloat(),
                    valueRange = 50f..90f,
                    enabled = settings.showLyrics && !settings.minimalMode,
                    onValueChange = { v -> onUpdateSettings { it.copy(lyricWidthPercent = v.roundToInt()) } }
                )
            }
        }

        item {
            AuraSectionLabel("Layout & Controls")
            AuraCard {
                AuraSwitchRow(
                    title = "Clock",
                    checked = settings.showClock,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showClock = v) } }
                )
                AuraSwitchRow(
                    title = "24-Hour Format",
                    checked = settings.clock24h,
                    enabled = settings.showClock,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(clock24h = v) } }
                )
                AuraSwitchRow(
                    title = "Show Date",
                    checked = settings.showDate,
                    enabled = settings.showClock,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showDate = v) } }
                )
                AuraDivider()
                AuraSwitchRow(
                    title = "Progress Bar",
                    checked = settings.showProgress,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showProgress = v) } }
                )
                AuraSwitchRow(
                    title = "Playback Buttons",
                    subtitle = "Minimal Previous / Play-Pause / Next controls",
                    checked = settings.showControls,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(showControls = v) } }
                )
                AuraDivider()
                AuraSliderRow(
                    title = "Top Safe Padding",
                    valueLabel = "${settings.topOffsetDp} dp",
                    value = settings.topOffsetDp.toFloat(),
                    valueRange = 0f..96f,
                    onValueChange = { v -> onUpdateSettings { it.copy(topOffsetDp = v.roundToInt()) } }
                )
                AuraSliderRow(
                    title = "Bottom Safe Padding",
                    valueLabel = "${settings.bottomOffsetDp} dp",
                    value = settings.bottomOffsetDp.toFloat(),
                    valueRange = 0f..140f,
                    onValueChange = { v -> onUpdateSettings { it.copy(bottomOffsetDp = v.roundToInt()) } }
                )
            }
        }

        item {
            AuraSectionLabel("Burn-In, Privacy & Theme")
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
                AuraDivider()
                AuraSwitchRow(
                    title = "Hide Sensitive Content",
                    subtitle = "Redacts track & lyrics on secure lockscreen when private notifications are hidden",
                    checked = settings.hideOnSensitive,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(hideOnSensitive = v) } }
                )
                AuraSwitchRow(
                    title = "Material You Accent",
                    subtitle = "Uses wallpaper colors on Android 12+",
                    checked = settings.useDynamicColor,
                    onCheckedChange = { v -> onUpdateSettings { it.copy(useDynamicColor = v) } }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(12.dp)) }
    }
}
