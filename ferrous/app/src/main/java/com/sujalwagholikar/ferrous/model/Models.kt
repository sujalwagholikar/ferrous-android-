package com.sujalwagholikar.ferrous.model

/**
 * These mirror ferrous_core/models.py and the JSON shapes returned by
 * ferrous_core/bridge.py. Kept as plain data classes with manual JSON
 * parsing (see JsonParsing.kt) rather than pulling in a reflection-based
 * JSON library — the shapes are small, stable, and fully controlled by
 * us on both ends, so hand-written parsing is both lighter (no extra
 * dependency / APK size) and immediately obvious when a field is missing.
 */

data class Track(
    val id: String,
    val title: String,
    val artistIds: List<String>,
    val artistNames: List<String>,
    val album: String,
    val coverUrl: String?,
    val durationMs: Long,
    val isrc: String?,
    val genres: List<String>,
    val ytVideoId: String? = null,
) {
    val artistDisplay: String get() = artistNames.joinToString(", ")
}

data class Artist(
    val id: String,
    val name: String,
    val imageUrl: String?,
    val genres: List<String>,
)

data class ResolvedStream(
    val videoId: String,
    val streamUrl: String,
    val clientUsed: String,
    val itag: Int,
    val mimeType: String,
)

data class ScoredTrack(
    val trackId: String,
    val score: Double,
    val reasons: List<String>,
)

data class OnboardingArtist(
    val id: String,
    val name: String,
    val imageUrl: String,
)

data class TasteSummary(
    val topTrackIds: List<String>,
    val topGenres: List<String>,
    val topArtists: List<String>,
)

/** Signals recorded via PythonBridge.recordEvent — mirrors SignalType in models.py. */
enum class PlaybackSignal(val wireValue: String) {
    PLAY_START("play_start"),
    PLAY_COMPLETE("play_complete"),
    SKIP_EARLY("skip_early"),
    SKIP_LATE("skip_late"),
    LIKE("like"),
    UNLIKE("unlike"),
    REPLAY("replay"),
    ADD_TO_LIBRARY("add_to_library"),
}

/** Thrown by PythonBridge when the Python side returns {"ok": false, ...}. */
class FerrousBridgeException(message: String) : Exception(message)
