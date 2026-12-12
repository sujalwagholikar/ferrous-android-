package com.sujalwagholikar.ferrous.ui.screens.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun DisplaySettingsScreen(
    state: SettingsUiState,
    onHighRefreshRateChange: (Boolean) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().padding(20.dp)) {
        SettingsSectionLabel("Motion")
        SettingsSwitchRow(
            title = "High refresh rate (up to 120Hz)",
            subtitle = "Smoother scrolling and animations on supported displays. " +
                "Disabling this can save battery on long listening sessions.",
            checked = state.highRefreshRateEnabled,
            onCheckedChange = onHighRefreshRateChange,
        )
        Text(
            text = "Ferrous requests your display's maximum supported refresh rate " +
                "(up to 120Hz) automatically on devices that support it. This setting " +
                "only controls whether that request is made — the ceiling itself is " +
                "whatever your hardware supports.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}
