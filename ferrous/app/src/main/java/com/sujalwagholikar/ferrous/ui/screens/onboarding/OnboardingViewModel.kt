package com.sujalwagholikar.ferrous.ui.screens.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sujalwagholikar.ferrous.bridge.PythonBridge
import com.sujalwagholikar.ferrous.model.OnboardingArtist
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

enum class OnboardingStep { NAME, GENRES, ARTISTS, DONE }

data class OnboardingUiState(
    val step: OnboardingStep = OnboardingStep.NAME,
    val displayName: String = "",
    val availableGenres: List<String> = emptyList(),
    val selectedGenres: Set<String> = emptySet(),
    val artistsByGenre: Map<String, List<OnboardingArtist>> = emptyMap(),
    val selectedArtistIds: Set<String> = emptySet(),
    val isLoadingArtists: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
)

/**
 * Drives the four-step onboarding flow described in the product spec:
 * name -> curated genre picks -> dynamically-scraped artist picks per
 * selected genre -> save as a TasteSeed, which engine.py blends into
 * cold-start recommendations until enough real listening history
 * exists (see engine.py:COLD_START_EVENT_FLOOR).
 *
 * Artist images are fetched live through PythonBridge.getOnboardingGenreArtists,
 * which itself falls back to a generated monogram avatar (image_fallback.py)
 * when SpotifyScraper has no image for an artist — this ViewModel doesn't
 * need to know that fallback exists, it just always gets a usable image URL.
 */
class OnboardingViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()

    init {
        // Curated genre list is read from ferrous_core/onboarding_sources.py
        // (the single source of truth, shared with the artist-lookup logic)
        // rather than duplicated as a Kotlin constant — one round trip at
        // startup avoids ever having the two lists drift out of sync.
        viewModelScope.launch {
            val genres = runCatching { PythonBridge.getCuratedGenres() }.getOrDefault(FALLBACK_GENRES)
            _uiState.update { it.copy(availableGenres = genres) }
        }
    }

    fun onNameChanged(name: String) {
        _uiState.update { it.copy(displayName = name) }
    }

    fun confirmName() {
        if (_uiState.value.displayName.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Tell us what to call you") }
            return
        }
        _uiState.update { it.copy(step = OnboardingStep.GENRES, errorMessage = null) }
    }

    fun toggleGenre(genre: String) {
        _uiState.update { state ->
            val updated = state.selectedGenres.toMutableSet()
            if (!updated.add(genre)) updated.remove(genre)
            state.copy(selectedGenres = updated)
        }
    }

    fun confirmGenres() {
        val selected = _uiState.value.selectedGenres
        if (selected.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Pick at least one genre to continue") }
            return
        }
        _uiState.update { it.copy(step = OnboardingStep.ARTISTS, errorMessage = null, isLoadingArtists = true) }
        loadArtistsForSelectedGenres()
    }

    fun retryArtistLoading() {
        if (_uiState.value.selectedGenres.isEmpty() || _uiState.value.isLoadingArtists) return
        _uiState.update { it.copy(isLoadingArtists = true, errorMessage = null) }
        loadArtistsForSelectedGenres()
    }

    private fun loadArtistsForSelectedGenres() {
        viewModelScope.launch {
            val results = coroutineScope {
                _uiState.value.selectedGenres.toList().map { genre ->
                    async {
                        genre to runCatching {
                            PythonBridge.getOnboardingGenreArtists(genre, limit = 10)
                        }.getOrDefault(emptyList())
                    }
                }.awaitAll().toMap()
            }
            _uiState.update { it.copy(artistsByGenre = results, isLoadingArtists = false) }
        }
    }

    fun toggleArtist(artistId: String) {
        _uiState.update { state ->
            val updated = state.selectedArtistIds.toMutableSet()
            if (!updated.add(artistId)) updated.remove(artistId)
            state.copy(selectedArtistIds = updated)
        }
    }

    fun finishOnboarding(onComplete: () -> Unit) {
        val state = _uiState.value
        _uiState.update { it.copy(isSaving = true, errorMessage = null) }
        viewModelScope.launch {
            runCatching {
                PythonBridge.saveTasteSeed(
                    displayName = state.displayName,
                    genres = state.selectedGenres.toList(),
                    artistIds = state.selectedArtistIds.toList(),
                )
            }.onSuccess {
                _uiState.update { it.copy(isSaving = false, step = OnboardingStep.DONE) }
                onComplete()
            }.onFailure { exc ->
                _uiState.update {
                    it.copy(isSaving = false, errorMessage = exc.message ?: "Couldn't save your picks")
                }
            }
        }
    }

    companion object {
        // Used only if the Python bridge call fails (e.g. Chaquopy not yet
        // ready) — ferrous_core/onboarding_sources.py:ONBOARDING_GENRES is
        // the real source of truth; this is just a degrade-gracefully default.
        private val FALLBACK_GENRES = listOf(
            "Pop", "Hip-Hop", "R&B", "Rock", "Indie", "Electronic", "Dance",
            "K-Pop", "Lo-Fi", "Jazz", "Classical", "Country", "Latin",
            "Metal", "Folk & Acoustic", "Bollywood",
        )
    }
}
