package com.sujalwagholikar.ferrous.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sujalwagholikar.ferrous.bridge.PythonBridge
import com.sujalwagholikar.ferrous.model.TasteSummary

/**
 * Surfaces exactly what the recommendation engine has learned — this
 * is the "why am I seeing these recommendations" transparency screen,
 * reading directly from engine.build_taste_summary via the bridge.
 */
@Composable
fun PersonalizationSettingsScreen(
    explicitContentAllowed: Boolean,
    onExplicitContentChange: (Boolean) -> Unit,
) {
    var summary by remember { mutableStateOf<TasteSummary?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        summary = runCatching { PythonBridge.getTasteSummary() }.getOrNull()
        isLoading = false
    }

    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        SettingsSectionLabel("Content")
        SettingsSwitchRow(
            title = "Allow explicit content",
            checked = explicitContentAllowed,
            onCheckedChange = onExplicitContentChange,
        )

        SettingsSectionLabel("Your taste profile", modifier = Modifier.padding(top = 24.dp))
        when {
            isLoading -> CircularProgressIndicator(
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(16.dp),
            )
            summary == null || summary!!.topGenres.isEmpty() -> Text(
                "Keep listening and we'll build your taste profile here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            else -> {
                Text("Top genres", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                ChipRow(items = summary!!.topGenres)
                Text("Top artists", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp))
                ChipRow(items = summary!!.topArtists)
            }
        }
    }
}

@Composable
private fun ChipRow(items: List<String>) {
    LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp),
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp),
    ) {
        items(items) { label ->
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(50),
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
            }
        }
    }
}
