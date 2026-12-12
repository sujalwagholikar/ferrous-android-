package com.sujalwagholikar.ferrous.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sujalwagholikar.ferrous.ui.theme.FerrousThemeMode

@Composable
fun AppearanceSettingsScreen(
    state: SettingsUiState,
    onThemeModeChange: (FerrousThemeMode) -> Unit,
    onDynamicColorChange: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        SettingsSectionLabel("Theme")
        FerrousThemeMode.entries.forEach { mode ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = state.themeMode == mode, onClick = { onThemeModeChange(mode) })
                    .padding(vertical = 10.dp),
            ) {
                RadioButton(selected = state.themeMode == mode, onClick = { onThemeModeChange(mode) })
                Text(
                    text = when (mode) {
                        FerrousThemeMode.LIGHT -> "Light"
                        FerrousThemeMode.DARK -> "Dark"
                        FerrousThemeMode.SYSTEM -> "Follow system"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }

        SettingsSectionLabel("Color", modifier = Modifier.padding(top = 24.dp))
        SettingsSwitchRow(
            title = "Use dynamic color (Material You)",
            subtitle = "Derive accents from your wallpaper instead of the Ferrous orange",
            checked = state.dynamicColor,
            onCheckedChange = onDynamicColorChange,
        )
    }
}

@Composable
internal fun SettingsSectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(bottom = 8.dp),
    )
}

@Composable
internal fun SettingsSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
