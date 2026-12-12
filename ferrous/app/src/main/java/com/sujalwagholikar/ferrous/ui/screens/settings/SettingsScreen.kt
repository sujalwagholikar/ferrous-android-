package com.sujalwagholikar.ferrous.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.sujalwagholikar.ferrous.ui.theme.FerrousFonts

enum class SettingsDestination { APPEARANCE, PERSONALIZATION, PLAYBACK_AUDIO, DISPLAY_SCREEN, ABOUT }

private data class SettingsMenuEntry(
    val destination: SettingsDestination,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
)

private val MENU_ENTRIES = listOf(
    SettingsMenuEntry(SettingsDestination.APPEARANCE, "Appearance", "Theme, color, and layout", Icons.Default.Palette),
    SettingsMenuEntry(SettingsDestination.PERSONALIZATION, "Personalization", "Taste profile and recommendations", Icons.Default.Person),
    SettingsMenuEntry(SettingsDestination.PLAYBACK_AUDIO, "Playback & Audio", "Quality, crossfade, and downloads", Icons.Default.PlayCircle),
    SettingsMenuEntry(SettingsDestination.DISPLAY_SCREEN, "Display & Screen", "Refresh rate and screen behavior", Icons.Default.Smartphone),
    SettingsMenuEntry(SettingsDestination.ABOUT, "About", "App info and developer", Icons.Default.Info),
)

@Composable
fun SettingsScreen(onNavigate: (SettingsDestination) -> Unit) {
    Column2 {
        Text(
            text = "Settings",
            style = MaterialTheme.typography.headlineLarge,
            fontFamily = FerrousFonts.fraunces,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
        )
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            items(MENU_ENTRIES) { entry ->
                SettingsMenuRow(entry = entry, onClick = { onNavigate(entry.destination) })
            }
        }
    }
}

@Composable
private fun Column2(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    androidx.compose.foundation.layout.Column(modifier = Modifier.fillMaxSize(), content = content)
}

@Composable
private fun SettingsMenuRow(entry: SettingsMenuEntry, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(entry.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            androidx.compose.foundation.layout.Column(modifier = Modifier.padding(start = 16.dp)) {
                Text(entry.title, style = MaterialTheme.typography.titleMedium)
                Text(
                    entry.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
    }
}
