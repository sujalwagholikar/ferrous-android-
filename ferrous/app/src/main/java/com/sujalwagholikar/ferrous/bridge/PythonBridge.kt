package com.sujalwagholikar.ferrous.bridge

import com.chaquo.python.PyObject
import com.chaquo.python.Python
import com.sujalwagholikar.ferrous.model.Artist
import com.sujalwagholikar.ferrous.model.OnboardingArtist
import com.sujalwagholikar.ferrous.model.PlaybackSignal
import com.sujalwagholikar.ferrous.model.ResolvedStream
import com.sujalwagholikar.ferrous.model.ScoredTrack
import com.sujalwagholikar.ferrous.model.TasteSummary
import com.sujalwagholikar.ferrous.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * The ONLY place in the Kotlin codebase that touches `Python.getInstance()`
 * directly. Every function here:
 *   1. is a suspend function that hops onto Dispatchers.IO, because every
 *      Python call is a blocking JNI call — some of them (search, stream
 *      resolution) do real network I/O and must never run on the main thread;
 *   2. calls exactly one `ferrous_core.bridge` function;
 *   3. unwraps the {"ok": ..., "data"/"error": ...} envelope via
 *      [unwrapEnvelope], so callers get a clean return value or a thrown
 *      [com.sujalwagholikar.ferrous.model.FerrousBridgeException].
 *
 * ViewModels depend on this object, never on `com.chaquo.python.*` types
 * directly — that keeps Chaquopy an implementation detail of this one file.
 */
object PythonBridge {

    private val bridgeModule: PyObject by lazy {
        Python.getInstance().getModule("ferrous_core.bridge")
    }

    fun init(dbPath: String) {
        val result = bridgeModule.callAttr("init_app", dbPath).toString()
        unwrapEnvelope(result) // throws on failure — a DB init failure should crash loudly, not hide
    }

    // ---- search / metadata ---------------------------------------------

    suspend fun searchTracks(query: String, limit: Int = 20): List<Track> = withContext(Dispatchers.IO) {
        val raw = bridgeModule.callAttr("search_tracks", query, limit).toString()
        unwrapEnvelope(raw).dataArray().toTrackList()
    }

    /** Reads from the local cache only — see get_track_by_id's docstring in bridge.py. */
    suspend fun getTrackById(trackId: String): Track? = withContext(Dispatchers.IO) {
        val raw = bridgeModule.callAttr("get_track_by_id", trackId).toString()
        val envelope = org.json.JSONObject(raw)
        if (!envelope.optBoolean("ok", false)) return@withContext null // cache miss is expected/benign here
        envelope.dataObject().toTrack()
    }

    suspend fun getArtist(artistId: String): Artist = withContext(Dispatchers.IO) {
        val raw = bridgeModule.callAttr("get_artist", artistId).toString()
        unwrapEnvelope(raw).dataObject().toArtist()
    }

    suspend fun getArtistTopTracks(artistId: String, limit: Int = 10): List<Track> =
        withContext(Dispatchers.IO) {
            val raw = bridgeModule.callAttr("get_artist_top_tracks", artistId, limit).toString()
            unwrapEnvelope(raw).dataArray().toTrackList()
        }

    suspend fun getPlaylistTracks(playlistId: String): List<Track> = withContext(Dispatchers.IO) {
        val raw = bridgeModule.callAttr("get_playlist_tracks", playlistId).toString()
        unwrapEnvelope(raw).dataArray().toTrackList()
    }

    // ---- playback resolution --------------------------------------------

    /**
     * Can throw [com.sujalwagholikar.ferrous.model.FerrousBridgeException]
     * when every pytubefix client fallback fails — callers (PlaybackViewModel)
     * are expected to catch this and show a "couldn't play this track"
     * state rather than crash, since this is the most failure-prone part
     * of the app by design (see resolver.py's module docstring).
     */
    suspend fun resolvePlayableUrl(trackId: String): ResolvedStream = withContext(Dispatchers.IO) {
        val raw = bridgeModule.callAttr("resolve_playable_url", trackId).toString()
        unwrapEnvelope(raw).dataObject().toResolvedStream()
    }

    // ---- playback events (taste signal) ---------------------------------

    suspend fun recordEvent(
        trackId: String,
        signal: PlaybackSignal,
        positionMs: Long,
        durationMs: Long,
    ) = withContext(Dispatchers.IO) {
        val raw = bridgeModule.callAttr(
            "record_event", trackId, signal.wireValue, positionMs, durationMs
        ).toString()
        unwrapEnvelope(raw)
    }

    // ---- onboarding -------------------------------------------------------

    suspend fun saveTasteSeed(displayName: String, genres: List<String>, artistIds: List<String>) =
        withContext(Dispatchers.IO) {
            val genresJson = JSONArray(genres).toString()
            val artistIdsJson = JSONArray(artistIds).toString()
            val raw = bridgeModule.callAttr(
                "save_taste_seed", displayName, genresJson, artistIdsJson
            ).toString()
            unwrapEnvelope(raw)
        }

    suspend fun hasCompletedOnboarding(): Boolean = withContext(Dispatchers.IO) {
        val raw = bridgeModule.callAttr("has_completed_onboarding").toString()
        unwrapEnvelope(raw).dataObject().getBoolean("completed")
    }

    /**
     * Single source of truth for the curated genre list — lives in
     * ferrous_core/onboarding_sources.py, read here rather than kept
     * as a second hardcoded copy on the Kotlin side.
     */
    suspend fun getCuratedGenres(): List<String> = withContext(Dispatchers.IO) {
        val raw = bridgeModule.callAttr("get_curated_genres").toString()
        unwrapEnvelope(raw).dataArray().toStringList()
    }

    /** Same source-of-truth principle as [getCuratedGenres], for the genre->seed-playlist mapping. */
    suspend fun getGenreSeedPlaylist(genre: String): String? = withContext(Dispatchers.IO) {
        val raw = bridgeModule.callAttr("get_genre_seed_playlist", genre).toString()
        val envelope = org.json.JSONObject(raw)
        if (!envelope.optBoolean("ok", false)) return@withContext null
        envelope.getString("data")
    }

    suspend fun getOnboardingGenreArtists(genre: String, limit: Int = 12): List<OnboardingArtist> =
        withContext(Dispatchers.IO) {
            val raw = bridgeModule.callAttr("get_onboarding_genre_artists", genre, limit).toString()
            unwrapEnvelope(raw).dataArray().toOnboardingArtistList()
        }

    // ---- recommendations / play-next ------------------------------------

    suspend fun getRecommendations(candidateTrackIds: List<String>, limit: Int = 20): List<ScoredTrack> =
        withContext(Dispatchers.IO) {
            val candidatesJson = JSONArray(candidateTrackIds).toString()
            val raw = bridgeModule.callAttr("get_recommendations", candidatesJson, limit).toString()
            unwrapEnvelope(raw).dataArray().toScoredTrackList()
        }

    /** Returns null when every candidate has been excluded (queue exhausted). */
    suspend fun getNextTrack(
        candidateTrackIds: List<String>,
        excludeTrackIds: Set<String> = emptySet(),
    ): ScoredTrack? = withContext(Dispatchers.IO) {
        val candidatesJson = JSONArray(candidateTrackIds).toString()
        val excludeJson = JSONArray(excludeTrackIds.toList()).toString()
        val raw = bridgeModule.callAttr("get_next_track", candidatesJson, excludeJson).toString()
        unwrapEnvelope(raw).dataOrNull()?.toScoredTrack()
    }

    suspend fun getTasteSummary(): TasteSummary = withContext(Dispatchers.IO) {
        val raw = bridgeModule.callAttr("get_taste_summary").toString()
        unwrapEnvelope(raw).dataObject().toTasteSummary()
    }

    // ---- library / offline ------------------------------------------------

    suspend fun addToLibrary(trackId: String) = withContext(Dispatchers.IO) {
        val raw = bridgeModule.callAttr("add_to_library", trackId).toString()
        unwrapEnvelope(raw)
    }

    suspend fun getLibraryTrackIds(): List<String> = withContext(Dispatchers.IO) {
        val raw = bridgeModule.callAttr("get_library_track_ids").toString()
        unwrapEnvelope(raw).dataArray().toStringList()
    }

    suspend fun getRecentlyPlayed(limit: Int = 30): List<String> = withContext(Dispatchers.IO) {
        val raw = bridgeModule.callAttr("get_recently_played", limit).toString()
        unwrapEnvelope(raw).dataArray().toStringList()
    }
}
