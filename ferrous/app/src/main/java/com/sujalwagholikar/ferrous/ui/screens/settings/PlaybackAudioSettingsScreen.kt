package com.sujalwagholikar.ferrous.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun PlaybackAudioSettingsScreen(
    state: SettingsUiState,
    onStreamQualityChange: (StreamQuality) -> Unit,
    onDownloadWifiOnlyChange: (Boolean) -> Unit,
    onCrossfadeChange: (Boolean) -> Unit,
    onGaplessChange: (Boolean) -> Unit,
    onNormalizeVolumeChange: (Boolean) -> Unit,
    onAutoplayRelatedChange: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        SettingsSectionLabel("Streaming quality")
        StreamQuality.entries.forEach { quality ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = state.streamQuality == quality, onClick = { onStreamQualityChange(quality) })
                    .padding(vertical = 8.dp),
            ) {
                RadioButton(selected = state.streamQuality == quality, onClick = { onStreamQualityChange(quality) })
                Text(
                    text = when (quality) {
                        StreamQuality.DATA_SAVER -> "Data saver"
                        StreamQuality.STANDARD -> "Standard"
                        StreamQuality.HIGH -> "High"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }

        SettingsSectionLabel("Downloads", modifier = Modifier.padding(top = 24.dp))
        SettingsSwitchRow(
            title = "Download on Wi-Fi only",
            checked = state.downloadOnWifiOnly,
            onCheckedChange = onDownloadWifiOnlyChange,
        )

        SettingsSectionLabel("Playback feel", modifier = Modifier.padding(top = 24.dp))
        SettingsSwitchRow(
            title = "Crossfade",
            subtitle = "Smoothly blend between tracks instead of a hard cut",
            checked = state.crossfadeEnabled,
            onCheckedChange = onCrossfadeChange,
        )
        SettingsSwitchRow(
            title = "Gapless playback",
            checked = state.gaplessPlayback,
            onCheckedChange = onGaplessChange,
        )
        SettingsSwitchRow(
            title = "Normalize volume",
            subtitle = "Keep loudness consistent across tracks",
            checked = state.normalizeVolume,
            onCheckedChange = onNormalizeVolumeChange,
        )

        SettingsSectionLabel("Queue", modifier = Modifier.padding(top = 24.dp))
        SettingsSwitchRow(
            title = "Autoplay related songs when queue ends",
            subtitle = "Let the recommendation engine keep the music going",
            checked = state.autoplayRelatedOnQueueEnd,
            onCheckedChange = onAutoplayRelatedChange,
        )
    }
}
