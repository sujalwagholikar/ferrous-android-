package com.sujalwagholikar.ferrous

import android.os.Build
import android.os.Bundle
import android.view.Window
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sujalwagholikar.ferrous.bridge.PythonBridge
import com.sujalwagholikar.ferrous.model.Track
import com.sujalwagholikar.ferrous.playback.PlaybackUiState
import com.sujalwagholikar.ferrous.playback.PlayerController
import com.sujalwagholikar.ferrous.ui.components.FerrousBottomNav
import com.sujalwagholikar.ferrous.ui.components.FerrousDestination
import com.sujalwagholikar.ferrous.ui.screens.SplashScreen
import com.sujalwagholikar.ferrous.ui.screens.discover.DiscoverScreen
import com.sujalwagholikar.ferrous.ui.screens.home.HomeScreen
import com.sujalwagholikar.ferrous.ui.screens.home.HomeViewModel
import com.sujalwagholikar.ferrous.ui.screens.library.LibraryScreen
import com.sujalwagholikar.ferrous.ui.screens.library.LibraryUiState
import com.sujalwagholikar.ferrous.ui.screens.onboarding.OnboardingScreen
import com.sujalwagholikar.ferrous.ui.screens.onboarding.OnboardingViewModel
import com.sujalwagholikar.ferrous.ui.screens.player.MiniPlayer
import com.sujalwagholikar.ferrous.ui.screens.player.NowPlayingScreen
import com.sujalwagholikar.ferrous.ui.screens.search.SearchScreen
import com.sujalwagholikar.ferrous.ui.screens.search.SearchViewModel
import com.sujalwagholikar.ferrous.ui.screens.settings.AboutSettingsScreen
import com.sujalwagholikar.ferrous.ui.screens.settings.AppearanceSettingsScreen
import com.sujalwagholikar.ferrous.ui.screens.settings.DisplaySettingsScreen
import com.sujalwagholikar.ferrous.ui.screens.settings.PersonalizationSettingsScreen
import com.sujalwagholikar.ferrous.ui.screens.settings.PlaybackAudioSettingsScreen
import com.sujalwagholikar.ferrous.ui.screens.settings.SettingsDestination
import com.sujalwagholikar.ferrous.ui.screens.settings.SettingsScreen
import com.sujalwagholikar.ferrous.ui.screens.settings.SettingsViewModel
import com.sujalwagholikar.ferrous.ui.theme.FerrousTheme
import kotlinx.coroutines.launch

private sealed interface TopLevelRoute {
    data object Splash : TopLevelRoute
    data object Onboarding : TopLevelRoute
    data class Main(val destination: FerrousDestination = FerrousDestination.HOME) : TopLevelRoute
    data class SettingsSub(val destination: SettingsDestination) : TopLevelRoute
}

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestHighRefreshRate(window)

        setContent {
            val settingsViewModel = remember { SettingsViewModel(applicationContext) }
            val settingsState by settingsViewModel.uiState.collectAsState()

            FerrousTheme(themeMode = settingsState.themeMode) {
                FerrousApp(settingsViewModel = settingsViewModel)
            }
        }
    }

    /**
     * Product requirement: "support screens up to 120Hz." Compose/the
     * platform will often auto-negotiate the display's native refresh
     * rate once hardwareAccelerated is set (see AndroidManifest), but
     * explicitly requesting the highest available mode here guarantees
     * it on devices/OEM skins that don't auto-negotiate — this is the
     * standard Android approach (Display.getSupportedModes() + picking
     * the highest refreshRate) rather than a hardcoded "120" constant,
     * since not every device supports exactly 120Hz (90Hz, 144Hz, etc.
     * all exist) — we always want "whatever this screen's ceiling is."
     */
    private fun requestHighRefreshRate(window: Window) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        } ?: return

        val bestMode = display.supportedModes.maxByOrNull { it.refreshRate }
        if (bestMode != null) {
            window.attributes = window.attributes.apply {
                preferredDisplayModeId = bestMode.modeId
            }
        }
    }
}

@Composable
private fun FerrousApp(settingsViewModel: SettingsViewModel) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var route by remember { mutableStateOf<TopLevelRoute>(TopLevelRoute.Splash) }
    var isPlayerExpanded by remember { mutableStateOf(false) }

    val playerController = remember {
        PlayerController(context = context, scope = coroutineScope)
    }
    LaunchedEffect(Unit) { playerController.connect() }

    val playbackState by playerController.uiState.collectAsState()

    when (val currentRoute = route) {
        is TopLevelRoute.Splash -> SplashScreen(
            onFinished = {
                coroutineScope.launch {
                    val hasOnboarded = runCatching { PythonBridge.hasCompletedOnboarding() }.getOrDefault(false)
                    route = if (hasOnboarded) TopLevelRoute.Main() else TopLevelRoute.Onboarding
                }
            },
        )

        is TopLevelRoute.Onboarding -> {
            val onboardingViewModel = remember { OnboardingViewModel() }
            OnboardingScreen(
                viewModel = onboardingViewModel,
                onComplete = { route = TopLevelRoute.Main() },
            )
        }

        is TopLevelRoute.Main -> MainShell(
            destination = currentRoute.destination,
            onDestinationChange = { route = TopLevelRoute.Main(it) },
            onOpenSettingsSub = { route = TopLevelRoute.SettingsSub(it) },
            playerController = playerController,
            playbackState = playbackState,
            isPlayerExpanded = isPlayerExpanded,
            onPlayerExpandedChange = { isPlayerExpanded = it },
        )

        is TopLevelRoute.SettingsSub -> SettingsSubShell(
            destination = currentRoute.destination,
            settingsViewModel = settingsViewModel,
            onBack = { route = TopLevelRoute.Main(FerrousDestination.SETTINGS) },
        )
    }
}

@Composable
private fun MainShell(
    destination: FerrousDestination,
    onDestinationChange: (FerrousDestination) -> Unit,
    onOpenSettingsSub: (SettingsDestination) -> Unit,
    playerController: PlayerController,
    playbackState: PlaybackUiState,
    isPlayerExpanded: Boolean,
    onPlayerExpandedChange: (Boolean) -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            bottomBar = {
                Column {
                    val currentTrack = (playbackState as? PlaybackUiState.Playing)?.track
                        ?: (playbackState as? PlaybackUiState.Resolving)?.track
                    if (currentTrack != null && !isPlayerExpanded) {
                        MiniPlayer(
                            track = currentTrack,
                            isPlaying = (playbackState as? PlaybackUiState.Playing)?.isPlaying ?: false,
                            onTogglePlayPause = playerController::togglePlayPause,
                            onSkipNext = playerController::skipToNext,
                            onExpand = { onPlayerExpandedChange(true) },
                        )
                    }
                    FerrousBottomNav(current = destination, onSelect = onDestinationChange)
                }
            },
        ) { padding ->
            Box(modifier = Modifier.fillMaxSize()) {
                when (destination) {
                    FerrousDestination.HOME -> {
                        val homeViewModel = viewModel<HomeViewModel>()
                        val homeState by homeViewModel.uiState.collectAsState()
                        LaunchedEffect(Unit) {
                            homeViewModel.loadHome(newReleasesPlaylistId = NEW_RELEASES_PLAYLIST_ID)
                        }
                        HomeScreen(
                            state = homeState,
                            onTrackClick = { track ->
                                playerController.setQueueCandidates(homeState.sections.flatMap { it.tracks })
                                playerController.play(track)
                            },
                        )
                    }
                    FerrousDestination.SEARCH -> {
                        val searchViewModel = viewModel<SearchViewModel>()
                        SearchScreen(
                            viewModel = searchViewModel,
                            onTrackClick = { track ->
                                playerController.setQueueCandidates(searchViewModel.uiState.value.results)
                                playerController.play(track)
                            },
                        )
                    }
                    FerrousDestination.DISCOVER -> DiscoverScreen(onGenreClick = { /* navigate to genre detail — follow-on screen */ })
                    FerrousDestination.LIBRARY -> {
                        var libraryState by remember { mutableStateOf(LibraryUiState()) }
                        val scope = rememberCoroutineScope()
                        LaunchedEffect(Unit) {
                            val ids = runCatching { PythonBridge.getLibraryTrackIds() }.getOrDefault(emptyList())
                            val tracks = ids.mapNotNull { runCatching { PythonBridge.getTrackById(it) }.getOrNull() }
                            libraryState = libraryState.copy(tracks = tracks, isLoading = false)
                        }
                        LibraryScreen(
                            state = libraryState,
                            onTrackClick = { track ->
                                playerController.setQueueCandidates(libraryState.tracks)
                                playerController.play(track)
                            },
                            onDownloadClick = { /* wired in the offline-download follow-on module */ },
                        )
                    }
                    FerrousDestination.SETTINGS -> SettingsScreen(onNavigate = onOpenSettingsSub)
                }
            }
        }

        if (isPlayerExpanded) {
            val track = (playbackState as? PlaybackUiState.Playing)?.track
                ?: (playbackState as? PlaybackUiState.Resolving)?.track
            if (track != null) {
                NowPlayingScreen(
                    track = track,
                    isPlaying = (playbackState as? PlaybackUiState.Playing)?.isPlaying ?: false,
                    positionMs = (playbackState as? PlaybackUiState.Playing)?.positionMs ?: 0L,
                    isLiked = false, // liked-state tracking is a follow-on: read from a small liked-ids cache
                    onTogglePlayPause = playerController::togglePlayPause,
                    onSkipNext = playerController::skipToNext,
                    onSkipPrevious = { /* previous-track history stack — follow-on */ },
                    onSeek = playerController::seekTo,
                    onToggleLike = { playerController.toggleLike(track, isNowLiked = true) },
                    onCollapse = { onPlayerExpandedChange(false) },
                )
            }
        }
    }
}

@Composable
private fun SettingsSubShell(
    destination: SettingsDestination,
    settingsViewModel: SettingsViewModel,
    onBack: () -> Unit,
) {
    val state by settingsViewModel.uiState.collectAsState()
    androidx.activity.compose.BackHandler(onBack = onBack)

    when (destination) {
        SettingsDestination.APPEARANCE -> AppearanceSettingsScreen(
            state = state,
            onThemeModeChange = settingsViewModel::setThemeMode,
            onDynamicColorChange = settingsViewModel::setDynamicColor,
        )
        SettingsDestination.PERSONALIZATION -> PersonalizationSettingsScreen(
            explicitContentAllowed = state.explicitContentAllowed,
            onExplicitContentChange = settingsViewModel::setExplicitContentAllowed,
        )
        SettingsDestination.PLAYBACK_AUDIO -> PlaybackAudioSettingsScreen(
            state = state,
            onStreamQualityChange = settingsViewModel::setStreamQuality,
            onDownloadWifiOnlyChange = settingsViewModel::setDownloadOnWifiOnly,
            onCrossfadeChange = settingsViewModel::setCrossfadeEnabled,
            onGaplessChange = settingsViewModel::setGaplessPlayback,
            onNormalizeVolumeChange = settingsViewModel::setNormalizeVolume,
            onAutoplayRelatedChange = settingsViewModel::setAutoplayRelatedOnQueueEnd,
        )
        SettingsDestination.DISPLAY_SCREEN -> DisplaySettingsScreen(
            state = state,
            onHighRefreshRateChange = settingsViewModel::setHighRefreshRateEnabled,
        )
        SettingsDestination.ABOUT -> AboutSettingsScreen(versionName = BuildConfig.VERSION_NAME)
    }
}

// Spotify's editorial "New Music Friday" style playlist id — see docs/BRANDING_AND_SOURCES.md
// for how to verify/replace this if it's retired.
private const val NEW_RELEASES_PLAYLIST_ID = "37i9dQZF1DX4JAvHpjipBk"
