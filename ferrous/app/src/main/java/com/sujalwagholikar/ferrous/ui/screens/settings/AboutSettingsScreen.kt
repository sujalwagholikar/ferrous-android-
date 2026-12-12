package com.sujalwagholikar.ferrous.ui.screens.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sujalwagholikar.ferrous.ui.theme.FerrousFonts

@Composable
fun AboutSettingsScreen(versionName: String) {
    val uriHandler = LocalUriHandler.current

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "Ferrous",
            style = MaterialTheme.typography.displayMedium,
            fontFamily = FerrousFonts.instrumentSerif,
            color = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = "Version $versionName",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Text(
            text = "A personal music player project — Spotify-style metadata, " +
                "YouTube Music-sourced playback, and an on-device taste engine " +
                "that learns what you actually listen to.",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 20.dp),
        )

        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(top = 32.dp),
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text("Developer", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(
                    text = "Sujal Wagholikar",
                    style = MaterialTheme.typography.titleLarge,
                    fontFamily = FerrousFonts.fraunces,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 6.dp, bottom = 12.dp),
                )

                AboutLinkRow(
                    label = "Instagram",
                    value = "@sujalwagholikar",
                    onClick = { uriHandler.openUri("https://instagram.com/sujalwagholikar") },
                )
                AboutLinkRow(
                    label = "GitHub",
                    value = "sujalwagholikar",
                    onClick = { uriHandler.openUri("https://github.com/sujalwagholikar") },
                )
            }
        }

        Text(
            text = "Built for personal learning purposes. Not affiliated with " +
                "Spotify or YouTube. See the repository README for the full " +
                "disclosure on how this app sources data and audio.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 28.dp),
        )
    }
}

@Composable
private fun AboutLinkRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary)
    }
}
