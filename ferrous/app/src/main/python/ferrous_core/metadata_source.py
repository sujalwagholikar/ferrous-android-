"""
Ferrous — metadata source (SpotifyScraper).

Wraps SpotifyScraper so the rest of the app depends on Ferrous's own
Track/Artist dataclasses, not on SpotifyScraper's return shape
directly. If that library's API changes, only this file should need
to change.

SpotifyScraper reads Spotify's public web-player data without OAuth.
Per its own README this is for educational/personal use — consistent
with this project's scope (sideloaded, personal APK, not distributed
via any store). No Spotify audio is ever played by this app; only
metadata and cover art are read here.
"""

from __future__ import annotations

import logging
from functools import lru_cache
from typing import Optional

from .models import Artist, Track

logger = logging.getLogger("ferrous.metadata_source")

try:
    from spotify_scraper import SpotifyClient
except ImportError:  # pragma: no cover - exercised only off-device
    SpotifyClient = None  # type: ignore[assignment, misc]


class MetadataSource:
    def __init__(self) -> None:
        if SpotifyClient is None:
            raise RuntimeError(
                "spotifyscraper is not installed. Add it to the Chaquopy "
                "pip requirements (see app/build.gradle)."
            )
        self._client = SpotifyClient()

    def close(self) -> None:
        self._client.close()

    # ---- tracks -------------------------------------------------------

    def get_track(self, spotify_url_or_id: str) -> Optional[Track]:
        url = _as_track_url(spotify_url_or_id)
        try:
            info = self._client.get_track_info(url)
        except Exception:
            logger.exception("Failed to fetch track metadata for %s", spotify_url_or_id)
            return None
        return _track_from_payload(info)

    def search_tracks(self, query: str, limit: int = 20) -> list[Track]:
        """
        SpotifyScraper's public surface is URL-oriented rather than a
        first-class search endpoint; search is implemented via the
        client's search helper where available, falling back to an
        empty result so callers can fall back to ytmusicapi search
        if needed. Kept isolated here so swapping the search strategy
        later doesn't ripple elsewhere.
        """
        try:
            results = self._client.search(query, search_type="track", limit=limit)
        except AttributeError:
            logger.warning("SpotifyClient.search unavailable in this version; returning no results")
            return []
        except Exception:
            logger.exception("Search failed for query=%r", query)
            return []

        tracks = []
        for item in results.get("tracks", []):
            track = _track_from_payload(item)
            if track:
                tracks.append(track)
        return tracks

    # ---- artists --------------------------------------------------------

    def get_artist(self, spotify_url_or_id: str) -> Optional[Artist]:
        url = _as_artist_url(spotify_url_or_id)
        try:
            info = self._client.get_artist_info(url)
        except Exception:
            logger.exception("Failed to fetch artist metadata for %s", spotify_url_or_id)
            return None
        return _artist_from_payload(info)

    def get_artist_top_tracks(self, spotify_artist_id: str, limit: int = 10) -> list[Track]:
        url = _as_artist_url(spotify_artist_id)
        try:
            info = self._client.get_artist_info(url)
        except Exception:
            logger.exception("Failed to fetch top tracks for artist %s", spotify_artist_id)
            return []
        tracks = []
        for item in info.get("top_tracks", [])[:limit]:
            track = _track_from_payload(item)
            if track:
                tracks.append(track)
        return tracks

    # ---- playlists / curated sections ------------------------------

    def get_playlist_tracks(self, spotify_playlist_url_or_id: str) -> list[Track]:
        url = _as_playlist_url(spotify_playlist_url_or_id)
        try:
            info = self._client.get_playlist_info(url)
        except Exception:
            logger.exception("Failed to fetch playlist %s", spotify_playlist_url_or_id)
            return []
        tracks = []
        for item in info.get("tracks", []):
            track = _track_from_payload(item)
            if track:
                tracks.append(track)
        return tracks


# --- URL helpers: SpotifyScraper's client methods accept full open.spotify.com
# URLs; callers elsewhere in the app pass around bare ids, so normalize here.


def _as_track_url(value: str) -> str:
    return value if value.startswith("http") else f"https://open.spotify.com/track/{value}"


def _as_artist_url(value: str) -> str:
    return value if value.startswith("http") else f"https://open.spotify.com/artist/{value}"


def _as_playlist_url(value: str) -> str:
    return value if value.startswith("http") else f"https://open.spotify.com/playlist/{value}"


# --- payload -> dataclass mapping ------------------------------------------
#
# SpotifyScraper returns plain dicts shaped after Spotify's web-player
# JSON. We defensively .get() everything because scraped payloads are
# more prone to shape drift than an official API response.


def _track_from_payload(payload: dict) -> Optional[Track]:
    if not payload or not payload.get("id"):
        return None
    artists = payload.get("artists", [])
    album = payload.get("album") or {}
    return Track(
        id=payload["id"],
        title=payload.get("name", "Unknown title"),
        artist_ids=[a.get("id", "") for a in artists if a.get("id")],
        artist_names=[a.get("name", "Unknown artist") for a in artists],
        album=album.get("name", "") if isinstance(album, dict) else str(album),
        cover_url=_best_cover_url(album if isinstance(album, dict) else payload),
        duration_ms=payload.get("duration_ms", 0),
        isrc=(payload.get("external_ids") or {}).get("isrc"),
        genres=payload.get("genres", []) or [],
    )


def _artist_from_payload(payload: dict) -> Optional[Artist]:
    if not payload or not payload.get("id"):
        return None
    return Artist(
        id=payload["id"],
        name=payload.get("name", "Unknown artist"),
        image_url=_best_image_url(payload),
        genres=payload.get("genres", []) or [],
    )


def _best_cover_url(container: dict) -> Optional[str]:
    images = container.get("images") or []
    if not images:
        return None
    # Spotify payloads list images largest-first; take the first as the
    # highest-res option, matching the "high-res cover art" requirement.
    return images[0].get("url")


def _best_image_url(container: dict) -> Optional[str]:
    return _best_cover_url(container)
