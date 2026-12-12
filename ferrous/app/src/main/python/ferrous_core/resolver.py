"""
Ferrous — stream resolver (ytmusicapi -> pytubefix).

Two-step pipeline:
  1. ytmusicapi: "Title - Artist" -> a clean YouTube Music videoId,
     searched against WEB_REMIX with filter="songs" so we match official
     audio tracks rather than music videos, live versions, or fan uploads.
  2. pytubefix: videoId -> a direct googlevideo.com stream URL.

IMPORTANT — this is the single most fragile part of the whole app.
Through 2026, YouTube has repeatedly changed server-side behavior in
ways that break stream resolution out from under pytubefix:
  - some clients now return SABR-only URLs (carry `sabr=1`) that LOOK
    valid (no 403) but are not directly playable
  - signature-cipher / "n-parameter" decoding breaks whenever YouTube
    ships a new player build, until pytubefix catches up upstream
  - different pytubefix client profiles (WEB, ANDROID_MUSIC, WEB_MUSIC,
    ANDROID_VR, IOS) go in and out of working order independently

So this resolver never trusts a single client blindly: it tries a short
ordered list of client profiles, validates each URL by checking it
isn't SABR-tagged, and only on total failure does it propagate an
error for the UI to show as "couldn't play this track right now."
This is expected to need periodic maintenance as pytubefix/YouTube
shift — it is not a "fix once, forget forever" component.
"""

from __future__ import annotations

import logging
import time
from dataclasses import dataclass
from typing import Optional
from urllib.parse import urlparse, parse_qs

from .models import Track
from .storage import Database

logger = logging.getLogger("ferrous.resolver")

try:
    from ytmusicapi import YTMusic
except ImportError:  # pragma: no cover
    YTMusic = None  # type: ignore[assignment, misc]

try:
    from pytubefix import YouTube
except ImportError:  # pragma: no cover
    YouTube = None  # type: ignore[assignment, misc]

# Ordered by current (late-2026) observed reliability for audio-only
# resolution. WEB_MUSIC first per community findings that it's the one
# client profile still returning directly playable (non-SABR) audio
# streams; ANDROID_MUSIC and IOS kept as fallbacks since reliability
# shifts under us without warning.
CLIENT_FALLBACK_ORDER: tuple[str, ...] = ("WEB_MUSIC", "ANDROID_MUSIC", "IOS")

RESOLUTION_CACHE_TTL_SECONDS = 4 * 3600  # googlevideo URLs expire; don't cache long


class ResolutionError(RuntimeError):
    """Raised when no client profile could produce a playable stream."""


@dataclass(slots=True)
class ResolvedStream:
    video_id: str
    stream_url: str
    client_used: str
    itag: int
    mime_type: str


class StreamResolver:
    def __init__(self, db: Database):
        if YTMusic is None or YouTube is None:
            raise RuntimeError(
                "ytmusicapi/pytubefix not installed. Add them to the Chaquopy "
                "pip requirements (see app/build.gradle)."
            )
        self._db = db
        # No OAuth needed for search-only usage against the public catalog.
        self._yt_music = YTMusic()

    # ---- step 1: Spotify track -> YouTube Music videoId -----------------

    def find_video_id(self, track: Track) -> Optional[str]:
        if track.yt_video_id:
            return track.yt_video_id

        query = f"{track.title} - {', '.join(track.artist_names)}"
        try:
            results = self._yt_music.search(query, filter="songs", limit=5)
        except Exception:
            logger.exception("ytmusicapi search failed for %r", query)
            return None

        if not results:
            return None

        best = _best_song_match(results, track)
        return best.get("videoId") if best else None

    # ---- step 2: videoId -> playable stream URL --------------------------

    def resolve_stream(self, video_id: str) -> ResolvedStream:
        last_error: Optional[Exception] = None
        for client in CLIENT_FALLBACK_ORDER:
            try:
                stream = self._try_client(video_id, client)
                if stream is not None:
                    return stream
            except Exception as exc:  # noqa: BLE001 - deliberately broad: any
                # client profile can fail in different ways (network, parse,
                # cipher); we want to try the next one regardless of cause.
                logger.warning("pytubefix client %s failed for %s: %s", client, video_id, exc)
                last_error = exc
                continue

        raise ResolutionError(
            f"Could not resolve a playable stream for video {video_id} "
            f"after trying {CLIENT_FALLBACK_ORDER}. This usually means "
            f"YouTube changed something pytubefix hasn't caught up to yet "
            f"— check for a pytubefix update."
        ) from last_error

    def _try_client(self, video_id: str, client: str) -> Optional[ResolvedStream]:
        yt = YouTube(f"https://www.youtube.com/watch?v={video_id}", client=client)
        audio_stream = yt.streams.get_audio_only()
        if audio_stream is None:
            return None

        url = audio_stream.url
        if _is_sabr_tagged(url):
            logger.warning("Client %s returned a SABR-only URL for %s; skipping", client, video_id)
            return None

        return ResolvedStream(
            video_id=video_id,
            stream_url=url,
            client_used=client,
            itag=audio_stream.itag,
            mime_type=audio_stream.mime_type,
        )

    # ---- cached end-to-end resolution -----------------------------------

    def get_playable_url(self, track: Track) -> ResolvedStream:
        """
        End-to-end: use a cached videoId/URL if fresh, else re-resolve.
        Stream URLs are time-limited by YouTube, so we cache briefly
        (see RESOLUTION_CACHE_TTL_SECONDS) rather than treating this
        like stable metadata.
        """
        cached = self._db.get_cached_video_id(track.id)
        now = time.time()
        if cached:
            video_id, resolved_at = cached
            if now - resolved_at < RESOLUTION_CACHE_TTL_SECONDS:
                stream = self._try_client(video_id, CLIENT_FALLBACK_ORDER[0])
                if stream:
                    return stream
                # cache was stale/invalid; fall through to full re-resolve

        video_id = self.find_video_id(track)
        if not video_id:
            raise ResolutionError(f"No YouTube Music match found for '{track.title}'")

        stream = self.resolve_stream(video_id)
        self._db.cache_resolution(track.id, video_id, now)
        return stream


def _is_sabr_tagged(url: str) -> bool:
    query = parse_qs(urlparse(url).query)
    return query.get("sabr", ["0"])[0] == "1"


def _best_song_match(results: list[dict], track: Track) -> Optional[dict]:
    """
    ytmusicapi's filter="songs" search already biases toward official
    audio over music videos, but we still prefer a result whose
    duration roughly matches Spotify's (catches cases where the top
    hit is a remix/extended/live version with the same title).
    """
    target_seconds = track.duration_ms / 1000.0
    best = results[0]
    best_delta = float("inf")

    for item in results:
        duration_seconds = _parse_duration_seconds(item.get("duration"))
        if duration_seconds is None:
            continue
        delta = abs(duration_seconds - target_seconds)
        if delta < best_delta:
            best_delta = delta
            best = item

    return best


def _parse_duration_seconds(duration_str: Optional[str]) -> Optional[float]:
    if not duration_str:
        return None
    parts = duration_str.split(":")
    try:
        parts_int = [int(p) for p in parts]
    except ValueError:
        return None
    seconds = 0
    for part in parts_int:
        seconds = seconds * 60 + part
    return float(seconds)
