package com.sujalwagholikar.ferrous.ui.screens.settings

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sujalwagholikar.ferrous.ui.theme.FerrousThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

val Context.settingsDataStore by preferencesDataStore(name = "ferrous_settings")

enum class StreamQuality { DATA_SAVER, STANDARD, HIGH }

data class SettingsUiState(
    val themeMode: FerrousThemeMode = FerrousThemeMode.SYSTEM,
    val dynamicColor: Boolean = false,
    val streamQuality: StreamQuality = StreamQuality.STANDARD,
    val downloadOnWifiOnly: Boolean = true,
    val crossfadeEnabled: Boolean = false,
    val gaplessPlayback: Boolean = true,
    val normalizeVolume: Boolean = true,
    val highRefreshRateEnabled: Boolean = true, // drives the 120Hz request in MainActivity
    val explicitContentAllowed: Boolean = true,
    val autoplayRelatedOnQueueEnd: Boolean = true,
)

/**
 * Settings is read/written through a single DataStore<Preferences>
 * rather than one file per sub-menu — the sub-menus (Appearance,
 * Personalization, Playback & Audio, Display & Screen, About) are a
 * NAVIGATION grouping only; the underlying storage is flat, which
 * keeps this ViewModel the single source of truth for every setting
 * instead of needing N view models that all have to agree on load order.
 */
class SettingsViewModel(private val context: Context) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            context.settingsDataStore.data.collect { prefs ->
                _uiState.value = SettingsUiState(
                    themeMode = FerrousThemeMode.valueOf(
                        prefs[Keys.THEME_MODE] ?: FerrousThemeMode.SYSTEM.name
                    ),
                    dynamicColor = prefs[Keys.DYNAMIC_COLOR] ?: false,
                    streamQuality = StreamQuality.valueOf(
                        prefs[Keys.STREAM_QUALITY] ?: StreamQuality.STANDARD.name
                    ),
                    downloadOnWifiOnly = prefs[Keys.DOWNLOAD_WIFI_ONLY] ?: true,
                    crossfadeEnabled = prefs[Keys.CROSSFADE] ?: false,
                    gaplessPlayback = prefs[Keys.GAPLESS] ?: true,
                    normalizeVolume = prefs[Keys.NORMALIZE_VOLUME] ?: true,
                    highRefreshRateEnabled = prefs[Keys.HIGH_REFRESH_RATE] ?: true,
                    explicitContentAllowed = prefs[Keys.EXPLICIT_CONTENT] ?: true,
                    autoplayRelatedOnQueueEnd = prefs[Keys.AUTOPLAY_RELATED] ?: true,
                )
            }
        }
    }

    fun setThemeMode(mode: FerrousThemeMode) = updatePref(Keys.THEME_MODE, mode.name)
    fun setDynamicColor(enabled: Boolean) = updatePref(Keys.DYNAMIC_COLOR, enabled)
    fun setStreamQuality(quality: StreamQuality) = updatePref(Keys.STREAM_QUALITY, quality.name)
    fun setDownloadOnWifiOnly(enabled: Boolean) = updatePref(Keys.DOWNLOAD_WIFI_ONLY, enabled)
    fun setCrossfadeEnabled(enabled: Boolean) = updatePref(Keys.CROSSFADE, enabled)
    fun setGaplessPlayback(enabled: Boolean) = updatePref(Keys.GAPLESS, enabled)
    fun setNormalizeVolume(enabled: Boolean) = updatePref(Keys.NORMALIZE_VOLUME, enabled)
    fun setHighRefreshRateEnabled(enabled: Boolean) = updatePref(Keys.HIGH_REFRESH_RATE, enabled)
    fun setExplicitContentAllowed(enabled: Boolean) = updatePref(Keys.EXPLICIT_CONTENT, enabled)
    fun setAutoplayRelatedOnQueueEnd(enabled: Boolean) = updatePref(Keys.AUTOPLAY_RELATED, enabled)

    private fun updatePref(key: androidx.datastore.preferences.core.Preferences.Key<String>, value: String) {
        viewModelScope.launch { context.settingsDataStore.edit { it[key] = value } }
    }

    private fun updatePref(key: androidx.datastore.preferences.core.Preferences.Key<Boolean>, value: Boolean) {
        viewModelScope.launch { context.settingsDataStore.edit { it[key] = value } }
    }

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val STREAM_QUALITY = stringPreferencesKey("stream_quality")
        val DOWNLOAD_WIFI_ONLY = booleanPreferencesKey("download_wifi_only")
        val CROSSFADE = booleanPreferencesKey("crossfade_enabled")
        val GAPLESS = booleanPreferencesKey("gapless_playback")
        val NORMALIZE_VOLUME = booleanPreferencesKey("normalize_volume")
        val HIGH_REFRESH_RATE = booleanPreferencesKey("high_refresh_rate")
        val EXPLICIT_CONTENT = booleanPreferencesKey("explicit_content_allowed")
        val AUTOPLAY_RELATED = booleanPreferencesKey("autoplay_related")
    }
}
