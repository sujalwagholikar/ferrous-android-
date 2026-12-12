package com.sujalwagholikar.ferrous.bridge

import com.sujalwagholikar.ferrous.model.Artist
import com.sujalwagholikar.ferrous.model.FerrousBridgeException
import com.sujalwagholikar.ferrous.model.OnboardingArtist
import com.sujalwagholikar.ferrous.model.ResolvedStream
import com.sujalwagholikar.ferrous.model.ScoredTrack
import com.sujalwagholikar.ferrous.model.TasteSummary
import com.sujalwagholikar.ferrous.model.Track
import org.json.JSONArray
import org.json.JSONObject

/**
 * Every ferrous_core.bridge function returns {"ok": true, "data": ...}
 * or {"ok": false, "error": "..."}. This unwraps that envelope once,
 * in one place, so every call site gets either the parsed data or a
 * thrown [FerrousBridgeException] — never a half-handled error string.
 */
internal fun unwrapEnvelope(raw: String): JSONObject {
    val envelope = JSONObject(raw)
    if (!envelope.optBoolean("ok", false)) {
        throw FerrousBridgeException(envelope.optString("error", "Unknown Python bridge error"))
    }
    return envelope
}

internal fun JSONObject.dataObject(): JSONObject = getJSONObject("data")
internal fun JSONObject.dataArray(): JSONArray = getJSONArray("data")
internal fun JSONObject.dataOrNull(): JSONObject? = if (isNull("data")) null else getJSONObject("data")

internal fun JSONArray.toStringList(): List<String> = List(length()) { i -> getString(i) }

internal fun JSONObject.toTrack(): Track = Track(
    id = getString("id"),
    title = getString("title"),
    artistIds = getJSONArray("artist_ids").toStringList(),
    artistNames = getJSONArray("artist_names").toStringList(),
    album = optString("album", ""),
    coverUrl = if (isNull("cover_url")) null else getString("cover_url"),
    durationMs = getLong("duration_ms"),
    isrc = if (isNull("isrc")) null else getString("isrc"),
    genres = optJSONArray("genres")?.toStringList() ?: emptyList(),
    ytVideoId = if (has("yt_video_id") && !isNull("yt_video_id")) getString("yt_video_id") else null,
)

internal fun JSONArray.toTrackList(): List<Track> = List(length()) { i -> getJSONObject(i).toTrack() }

internal fun JSONObject.toArtist(): Artist = Artist(
    id = getString("id"),
    name = getString("name"),
    imageUrl = if (isNull("image_url")) null else getString("image_url"),
    genres = optJSONArray("genres")?.toStringList() ?: emptyList(),
)

internal fun JSONObject.toOnboardingArtist(): OnboardingArtist = OnboardingArtist(
    id = getString("id"),
    name = getString("name"),
    imageUrl = getString("image_url"),
)

internal fun JSONArray.toOnboardingArtistList(): List<OnboardingArtist> =
    List(length()) { i -> getJSONObject(i).toOnboardingArtist() }

internal fun JSONObject.toResolvedStream(): ResolvedStream = ResolvedStream(
    videoId = getString("video_id"),
    streamUrl = getString("stream_url"),
    clientUsed = getString("client_used"),
    itag = getInt("itag"),
    mimeType = getString("mime_type"),
)

internal fun JSONObject.toScoredTrack(): ScoredTrack = ScoredTrack(
    trackId = getString("track_id"),
    score = getDouble("score"),
    reasons = optJSONArray("reasons")?.toStringList() ?: emptyList(),
)

internal fun JSONArray.toScoredTrackList(): List<ScoredTrack> =
    List(length()) { i -> getJSONObject(i).toScoredTrack() }

internal fun JSONObject.toTasteSummary(): TasteSummary = TasteSummary(
    topTrackIds = getJSONArray("top_tracks").toStringList(),
    topGenres = getJSONArray("top_genres").toStringList(),
    topArtists = getJSONArray("top_artists").toStringList(),
)
