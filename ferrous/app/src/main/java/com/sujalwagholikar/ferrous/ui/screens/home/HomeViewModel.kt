package com.sujalwagholikar.ferrous.ui.screens.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sujalwagholikar.ferrous.bridge.PythonBridge
import com.sujalwagholikar.ferrous.model.Track
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeSection(
    val title: String,
    val tracks: List<Track>,
)

data class HomeUiState(
    val greetingName: String? = null,
    val recentlyPlayed: List<Track> = emptyList(),
    val madeForYou: List<Track> = emptyList(),
    val topArtistsTracks: List<Track> = emptyList(),
    val newReleases: List<Track> = emptyList(),
    val quickPicks: List<Track> = emptyList(),
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
) {
    /** Flattened for easy iteration in the screen; order matches the product spec. */
    val sections: List<HomeSection>
        get() = listOfNotNull(
            HomeSection("Quick Picks", quickPicks).takeIf { it.tracks.isNotEmpty() },
            HomeSection("Recently Played", recentlyPlayed).takeIf { it.tracks.isNotEmpty() },
            HomeSection("Made For You", madeForYou).takeIf { it.tracks.isNotEmpty() },
            HomeSection("Your Top Artists", topArtistsTracks).takeIf { it.tracks.isNotEmpty() },
            HomeSection("New Releases", newReleases).takeIf { it.tracks.isNotEmpty() },
        )
}

/**
 * "Made For You" and "Quick Picks" are both powered by the SAME
 * recommendation engine call (PythonBridge.getRecommendations) — the
 * difference is purely which candidate pool is ranked:
 *   - Made For You: ranked across the user's taste-summary top genres'
 *     seed playlists (broader discovery pool)
 *   - Quick Picks: ranked across tracks the user already has cached
 *     locally (their own library + recently seen tracks) — a tighter,
 *     "things you'll probably want right now" pool
 *
 * Recently Played and New Releases are NOT engine-ranked: recently
 * played is a straight recency read (storage.recently_played_track_ids),
 * and new releases is a direct scrape (no personalization needed there).
 */
class HomeViewModel : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    fun loadHome(newReleasesPlaylistId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            try {
                val recentlyPlayedIds = PythonBridge.getRecentlyPlayed(limit = 20)
                val libraryIds = PythonBridge.getLibraryTrackIds()
                val tasteSummary = runCatching { PythonBridge.getTasteSummary() }.getOrNull()

                val recentlyPlayedTracks = recentlyPlayedIds.mapNotNull { resolveCachedTrack(it) }
                val libraryTracks = libraryIds.mapNotNull { resolveCachedTrack(it) }

                val newReleases = runCatching { PythonBridge.getPlaylistTracks(newReleasesPlaylistId) }
                    .getOrDefault(emptyList())

                // "Made For You" candidate pool: top genre seed playlists blended together.
                // Playlist ids are resolved per-genre via PythonBridge.getGenreSeedPlaylist,
                // which reads ferrous_core/onboarding_sources.py:GENRE_SEED_PLAYLISTS — the
                // single source of truth also used by onboarding's artist picker, rather
                // than a second hardcoded Kotlin copy that could drift out of sync.
                val madeForYouCandidates = tasteSummary?.topGenres
                    ?.mapNotNull { genre -> runCatching { PythonBridge.getGenreSeedPlaylist(genre) }.getOrNull() }
                    ?.flatMap { playlistId -> runCatching { PythonBridge.getPlaylistTracks(playlistId) }.getOrDefault(emptyList()) }
                    ?: emptyList()

                val madeForYouRanked = rankIfPossible(madeForYouCandidates)
                val quickPicksRanked = rankIfPossible(libraryTracks + recentlyPlayedTracks)

                val topArtistTracks = tasteSummary?.topArtists
                    ?.take(5)
                    ?.flatMap { artistName ->
                        // tasteSummary gives us names (for display); resolve via the
                        // first matching cached track's artist id rather than a second
                        // network round trip, since we already have these tracks cached.
                        (recentlyPlayedTracks + libraryTracks)
                            .firstOrNull { it.artistNames.contains(artistName) }
                            ?.artistIds?.firstOrNull()
                            ?.let { artistId -> runCatching { PythonBridge.getArtistTopTracks(artistId, limit = 5) }.getOrDefault(emptyList()) }
                            ?: emptyList()
                    }
                    ?: emptyList()

                _uiState.update {
                    it.copy(
                        recentlyPlayed = recentlyPlayedTracks,
                        madeForYou = madeForYouRanked,
                        topArtistsTracks = topArtistTracks,
                        newReleases = newReleases,
                        quickPicks = quickPicksRanked,
                        isLoading = false,
                    )
                }
            } catch (exc: Exception) {
                _uiState.update { it.copy(isLoading = false, errorMessage = exc.message ?: "Couldn't load your home screen") }
            }
        }
    }

    private suspend fun rankIfPossible(candidates: List<Track>): List<Track> {
        if (candidates.isEmpty()) return emptyList()
        val distinctCandidates = candidates.distinctBy { it.id }
        val ranked = runCatching {
            PythonBridge.getRecommendations(distinctCandidates.map { it.id }, limit = 15)
        }.getOrNull() ?: return distinctCandidates.take(15)

        val byId = distinctCandidates.associateBy { it.id }
        return ranked.mapNotNull { byId[it.trackId] }
    }

    /**
     * Tracks are upserted into the local cache by every search/playlist/
     * artist bridge call; resolving by id here just re-reads that cache
     * (get_track_by_id) rather than re-scraping, which is why this stays
     * a cheap call even though it crosses the Python bridge.
     */
    private suspend fun resolveCachedTrack(trackId: String): Track? =
        runCatching { PythonBridge.getTrackById(trackId) }.getOrNull()
}
