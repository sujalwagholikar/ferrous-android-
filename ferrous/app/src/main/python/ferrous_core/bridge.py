"""
Ferrous — Kotlin/Chaquopy bridge.

This is the ONLY module Kotlin code should call into directly. Every
function here takes and returns plain JSON-serializable types (str,
dict, list) — never a Ferrous dataclass or pandas object — because
those don't cross the Chaquopy boundary cleanly and keeping the
contract to plain JSON means the Kotlin side never needs to know
anything about Python object shapes.

Call pattern from Kotlin (see PythonBridge.kt):
    val py = Python.getInstance()
    val bridge = py.getModule("ferrous_core.bridge")
    val resultJson = bridge.callAttr("search_tracks", query, 20).toString()

Every function catches its own exceptions and returns a JSON envelope
of the form {"ok": true, "data": ...} or {"ok": false, "error": "..."}
so Kotlin never has to catch a raw Python/Java exception from across
the bridge — it always gets a normal JSON response to parse.
"""

from __future__ import annotations

import json
import logging
import os
import time
import uuid
from dataclasses import asdict
from typing import Any

from . import engine
from .metadata_source import MetadataSource
from .models import PlaybackEvent, SignalType, Track, TasteSeed
from .resolver import ResolutionError, StreamResolver
from .storage import Database

logger = logging.getLogger("ferrous.bridge")

# --- lazy singletons ---------------------------------------------------
#
# Chaquopy keeps the Python interpreter alive for the app's process
# lifetime, so module-level singletons here behave like a simple
# dependency-injection container without needing an actual framework.

_db: Database | None = None
_metadata: MetadataSource | None = None
_resolver: StreamResolver | None = None
_session_id: str = str(uuid.uuid4())
# Keep successfully fetched genre playlists in memory so cold-start
# recommendations don't repeatedly scrape the same public playlist.
_genre_seed_cache: dict[str, list[Track]] = {}


def _database() -> Database:
    global _db
    if _db is None:
        # Chaquopy's Python.getPlatform().getApplication().getFilesDir()
        # path is passed in from Kotlin at startup via init_app(); see below.
        db_path = os.environ.get("FERROUS_DB_PATH", "ferrous.db")
        _db = Database(db_path)
    return _db


def _metadata_source() -> MetadataSource:
    global _metadata
    if _metadata is None:
        _metadata = MetadataSource()
    return _metadata


def _resolver_instance() -> StreamResolver:
    global _resolver
    if _resolver is None:
        _resolver = StreamResolver(_database())
    return _resolver


def _ok(data: Any = None) -> str:
    return json.dumps({"ok": True, "data": data})


def _err(message: str) -> str:
    logger.error(message)
    return json.dumps({"ok": False, "error": message})


def _track_to_dict(track: Track) -> dict:
    d = asdict(track)
    return d


# =============================================================================
# Lifecycle
# =============================================================================


def init_app(db_path: str) -> str:
    """Call once from Application.onCreate() with context.filesDir path."""
    try:
        os.environ["FERROUS_DB_PATH"] = db_path
        _database()  # forces schema creation
        return _ok({"initialized": True})
    except Exception as exc:  # noqa: BLE001
        return _err(f"init_app failed: {exc}")


# =============================================================================
# Search / metadata
# =============================================================================


def search_tracks(query: str, limit: int = 20) -> str:
    try:
        tracks = _metadata_source().search_tracks(query, limit=limit)
        db = _database()
        for t in tracks:
            db.upsert_track(t)
        return _ok([_track_to_dict(t) for t in tracks])
    except Exception as exc:  # noqa: BLE001
        return _err(f"search_tracks failed: {exc}")


def get_track_by_id(track_id: str) -> str:
    """
    Resolve a single track by id from the LOCAL cache only (tracks are
    upserted there by search/playlist/artist calls). Deliberately does
    NOT fall back to a network re-scrape on a cache miss — callers that
    need a guaranteed-fresh fetch should use search_tracks or
    get_playlist_tracks instead. This exists for cheap re-reads (e.g.
    Home screen resolving ids it already saw this session).
    """
    try:
        track = _database().get_track(track_id)
        if track is None:
            return _err(f"Track not cached locally: {track_id}")
        return _ok(_track_to_dict(track))
    except Exception as exc:  # noqa: BLE001
        return _err(f"get_track_by_id failed: {exc}")


def get_artist(artist_id: str) -> str:
    try:
        artist = _metadata_source().get_artist(artist_id)
        if artist is None:
            return _err(f"Artist not found: {artist_id}")
        _database().upsert_artist(artist)
        return _ok(asdict(artist))
    except Exception as exc:  # noqa: BLE001
        return _err(f"get_artist failed: {exc}")


def get_artist_top_tracks(artist_id: str, limit: int = 10) -> str:
    try:
        tracks = _metadata_source().get_artist_top_tracks(artist_id, limit=limit)
        db = _database()
        for t in tracks:
            db.upsert_track(t)
        return _ok([_track_to_dict(t) for t in tracks])
    except Exception as exc:  # noqa: BLE001
        return _err(f"get_artist_top_tracks failed: {exc}")


def get_playlist_tracks(playlist_id: str) -> str:
    try:
        tracks = _metadata_source().get_playlist_tracks(playlist_id)
        db = _database()
        for t in tracks:
            db.upsert_track(t)
        return _ok([_track_to_dict(t) for t in tracks])
    except Exception as exc:  # noqa: BLE001
        return _err(f"get_playlist_tracks failed: {exc}")


# =============================================================================
# Playback resolution
# =============================================================================


def resolve_playable_url(track_id: str) -> str:
    """
    track_id must already be cached locally (via a prior search/
    get_playlist_tracks/etc. call, which upserts into `tracks`).
    """
    try:
        track = _database().get_track(track_id)
        if track is None:
            return _err(f"Unknown track_id (not cached): {track_id}")
        stream = _resolver_instance().get_playable_url(track)
        return _ok(
            {
                "video_id": stream.video_id,
                "stream_url": stream.stream_url,
                "client_used": stream.client_used,
                "itag": stream.itag,
                "mime_type": stream.mime_type,
            }
        )
    except ResolutionError as exc:
        return _err(str(exc))
    except Exception as exc:  # noqa: BLE001
        return _err(f"resolve_playable_url failed: {exc}")


# =============================================================================
# Playback events (taste signal)
# =============================================================================


def record_event(track_id: str, signal: str, position_ms: int, duration_ms: int) -> str:
    try:
        event = PlaybackEvent(
            track_id=track_id,
            signal=SignalType(signal),
            position_ms=position_ms,
            duration_ms=duration_ms,
            timestamp=time.time(),
            session_id=_session_id,
        )
        _database().record_event(event)
        return _ok({"recorded": True})
    except Exception as exc:  # noqa: BLE001
        return _err(f"record_event failed: {exc}")


# =============================================================================
# Onboarding
# =============================================================================


def save_taste_seed(display_name: str, genres_json: str, artist_ids_json: str) -> str:
    try:
        seed = TasteSeed(
            display_name=display_name,
            selected_genres=json.loads(genres_json),
            selected_artist_ids=json.loads(artist_ids_json),
        )
        _database().save_taste_seed(seed)
        return _ok({"saved": True})
    except Exception as exc:  # noqa: BLE001
        return _err(f"save_taste_seed failed: {exc}")


def has_completed_onboarding() -> str:
    try:
        seed = _database().get_taste_seed()
        return _ok({"completed": seed is not None})
    except Exception as exc:  # noqa: BLE001
        return _err(f"has_completed_onboarding failed: {exc}")


def get_curated_genres() -> str:
    """
    Single source of truth for the curated genre list, read from
    onboarding_sources.py. Kotlin calls this once (e.g. cached in
    OnboardingViewModel/HomeViewModel) rather than keeping its own
    hardcoded copy in sync by hand.
    """
    try:
        from .onboarding_sources import ONBOARDING_GENRES
        return _ok(ONBOARDING_GENRES)
    except Exception as exc:  # noqa: BLE001
        return _err(f"get_curated_genres failed: {exc}")


def get_genre_seed_playlist(genre: str) -> str:
    """Same source-of-truth principle as get_curated_genres, for the genre->playlist mapping."""
    try:
        from .onboarding_sources import GENRE_SEED_PLAYLISTS
        playlist_id = GENRE_SEED_PLAYLISTS.get(genre)
        if not playlist_id:
            return _err(f"No seed playlist configured for genre: {genre}")
        return _ok(playlist_id)
    except Exception as exc:  # noqa: BLE001
        return _err(f"get_genre_seed_playlist failed: {exc}")


def get_onboarding_genre_artists(genre: str, limit: int = 12) -> str:
    """
    For the onboarding artist-picker grid: given a selected genre,
    return artists (with images) to let the user pick a few. Backed
    by a playlist-per-genre lookup against the scraper, since
    SpotifyScraper has no first-class "top artists by genre" endpoint.
    See onboarding_genre_sources.py for the curated genre -> seed
    playlist mapping.
    """
    try:
        from .onboarding_sources import GENRE_SEED_PLAYLISTS
        from .image_fallback import best_artist_image

        playlist_id = GENRE_SEED_PLAYLISTS.get(genre)
        if not playlist_id:
            return _err(f"No seed source configured for genre: {genre}")

        tracks = _metadata_source().get_playlist_tracks(playlist_id)
        seen_artist_ids: set[str] = set()
        artists_out = []
        for t in tracks:
            for artist_id, artist_name in zip(t.artist_ids, t.artist_names):
                if artist_id in seen_artist_ids:
                    continue
                seen_artist_ids.add(artist_id)
                # Playlist tracks already contain the artist ID and name.
                # Avoid an additional network request for every artist: on
                # mobile connections this serial lookup made onboarding slow
                # and often left the picker empty. Use a deterministic
                # monogram avatar when a playlist image is not available.
                artists_out.append(
                    {
                        "id": artist_id,
                        "name": artist_name,
                        "image_url": best_artist_image(None, artist_name),
                    }
                )
                if len(artists_out) >= limit:
                    break
            if len(artists_out) >= limit:
                break

        return _ok(artists_out)
    except Exception as exc:  # noqa: BLE001
        return _err(f"get_onboarding_genre_artists failed: {exc}")


# =============================================================================
# Recommendations / play-next
# =============================================================================


def get_recommendations(candidate_track_ids_json: str, limit: int = 20) -> str:
    try:
        candidate_ids: list[str] = json.loads(candidate_track_ids_json)
        db = _database()

        events = db.recent_events()
        affinity = engine.build_affinity_frame(events)

        seed = db.get_taste_seed()
        if seed:
            seed_track_ids = _seed_to_track_ids(seed, db)
            affinity = engine.apply_cold_start_seed(
                affinity, seed_track_ids, total_event_count=db.event_count()
            )

        artist_of = {tid: _first_artist_id(db, tid) for tid in candidate_ids}
        recent_log = _recent_play_log(db)

        ranked = engine.rank_candidates(candidate_ids, affinity, artist_of, recent_log)
        top = ranked[:limit]
        return _ok(
            [
                {
                    "track_id": s.track_id,
                    "score": s.rank_score,
                    "reasons": s.reasons,
                }
                for s in top
            ]
        )
    except Exception as exc:  # noqa: BLE001
        return _err(f"get_recommendations failed: {exc}")


def get_next_track(candidate_track_ids_json: str, exclude_ids_json: str = "[]") -> str:
    try:
        candidate_ids: list[str] = json.loads(candidate_track_ids_json)
        exclude_ids: set[str] = set(json.loads(exclude_ids_json))
        db = _database()

        events = db.recent_events()
        affinity = engine.build_affinity_frame(events)
        seed = db.get_taste_seed()
        if seed:
            seed_track_ids = _seed_to_track_ids(seed, db)
            affinity = engine.apply_cold_start_seed(
                affinity, seed_track_ids, total_event_count=db.event_count()
            )

        artist_of = {tid: _first_artist_id(db, tid) for tid in candidate_ids}
        recent_log = _recent_play_log(db)
        ranked = engine.rank_candidates(candidate_ids, affinity, artist_of, recent_log)

        chosen = engine.pick_next_track(ranked, exclude_track_ids=exclude_ids)
        if chosen is None:
            return _ok(None)
        return _ok({"track_id": chosen.track_id, "score": chosen.rank_score, "reasons": chosen.reasons})
    except Exception as exc:  # noqa: BLE001
        return _err(f"get_next_track failed: {exc}")


def get_taste_summary() -> str:
    try:
        db = _database()
        events = db.recent_events()
        affinity = engine.build_affinity_frame(events)
        track_ids = list(affinity.index)
        tracks_by_id = {tid: t for tid in track_ids if (t := db.get_track(tid)) is not None}
        summary = engine.build_taste_summary(affinity, tracks_by_id)
        return _ok(summary)
    except Exception as exc:  # noqa: BLE001
        return _err(f"get_taste_summary failed: {exc}")


# =============================================================================
# Library / offline
# =============================================================================


def add_to_library(track_id: str) -> str:
    try:
        _database().add_to_library(track_id, time.time())
        return _ok({"added": True})
    except Exception as exc:  # noqa: BLE001
        return _err(f"add_to_library failed: {exc}")


def get_library_track_ids() -> str:
    try:
        return _ok(_database().library_track_ids())
    except Exception as exc:  # noqa: BLE001
        return _err(f"get_library_track_ids failed: {exc}")


def get_recently_played(limit: int = 30) -> str:
    try:
        return _ok(_database().recently_played_track_ids(limit=limit))
    except Exception as exc:  # noqa: BLE001
        return _err(f"get_recently_played failed: {exc}")


# =============================================================================
# internal helpers
# =============================================================================


def _first_artist_id(db: Database, track_id: str) -> str:
    track = db.get_track(track_id)
    return track.artist_ids[0] if track and track.artist_ids else ""


def _recent_play_log(db: Database, limit: int = 100) -> list[tuple[str, str, float]]:
    events = db.recent_events(limit=limit)
    log = []
    for e in events:
        if e.signal in (SignalType.PLAY_START, SignalType.PLAY_COMPLETE):
            artist_id = _first_artist_id(db, e.track_id)
            log.append((e.track_id, artist_id, e.timestamp))
    return log


def _seed_to_track_ids(seed: TasteSeed, db: Database) -> list[str]:
    """Resolve optional artist picks and selected genres into cold-start tracks."""
    track_ids: list[str] = []

    # Genres remain useful even when the user skips the optional artist step.
    try:
        from .onboarding_sources import GENRE_SEED_PLAYLISTS

        for genre in seed.selected_genres:
            try:
                tracks = _genre_seed_cache.get(genre)
                if tracks is None:
                    playlist_id = GENRE_SEED_PLAYLISTS.get(genre)
                    if not playlist_id:
                        continue
                    tracks = _metadata_source().get_playlist_tracks(playlist_id)
                    if tracks:
                        _genre_seed_cache[genre] = tracks
                for track in tracks[:12]:
                    db.upsert_track(track)
                    track_ids.append(track.id)
            except Exception:  # noqa: BLE001
                logger.exception("Failed to resolve genre seed tracks for %s", genre)
                continue
    except Exception:  # noqa: BLE001
        logger.exception("Failed to load genre seed playlist mapping")

    for artist_id in seed.selected_artist_ids:
        try:
            top_tracks = _metadata_source().get_artist_top_tracks(artist_id, limit=3)
            for track in top_tracks:
                db.upsert_track(track)
                track_ids.append(track.id)
        except Exception:  # noqa: BLE001
            logger.exception("Failed to resolve seed tracks for artist %s", artist_id)
            continue

    return list(dict.fromkeys(track_ids))
