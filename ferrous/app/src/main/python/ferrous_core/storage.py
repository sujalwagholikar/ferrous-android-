"""
Ferrous — local storage layer.

SQLite, single file, on-device. No ORM: the schema is small and
stable enough that raw SQL stays more debuggable than an ORM layer,
and it keeps this importable in plain CPython for tests without
pulling in extra dependencies.

Design note for a future backend: every table here is written so a
sync job could later upload `playback_events` (append-only, has
`timestamp`) and `taste_seed` (one row) to a server and rebuild
everything else — `tracks` and `artists` are just a metadata cache,
not the source of truth for taste.
"""

from __future__ import annotations

import json
import sqlite3
from contextlib import contextmanager
from pathlib import Path
from typing import Iterator, Optional

from .models import Artist, PlaybackEvent, SignalType, Track, TasteSeed

SCHEMA = """
CREATE TABLE IF NOT EXISTS tracks (
    id TEXT PRIMARY KEY,
    title TEXT NOT NULL,
    artist_ids TEXT NOT NULL,        -- JSON list
    artist_names TEXT NOT NULL,      -- JSON list
    album TEXT,
    cover_url TEXT,
    duration_ms INTEGER NOT NULL,
    isrc TEXT,
    genres TEXT NOT NULL DEFAULT '[]'
);

CREATE TABLE IF NOT EXISTS artists (
    id TEXT PRIMARY KEY,
    name TEXT NOT NULL,
    image_url TEXT,
    genres TEXT NOT NULL DEFAULT '[]'
);

CREATE TABLE IF NOT EXISTS playback_events (
    event_id INTEGER PRIMARY KEY AUTOINCREMENT,
    track_id TEXT NOT NULL,
    signal TEXT NOT NULL,
    position_ms INTEGER NOT NULL,
    duration_ms INTEGER NOT NULL,
    timestamp REAL NOT NULL,
    session_id TEXT NOT NULL DEFAULT '',
    FOREIGN KEY (track_id) REFERENCES tracks (id)
);
CREATE INDEX IF NOT EXISTS idx_events_track ON playback_events (track_id);
CREATE INDEX IF NOT EXISTS idx_events_time ON playback_events (timestamp);

CREATE TABLE IF NOT EXISTS taste_seed (
    id INTEGER PRIMARY KEY CHECK (id = 1),   -- single row
    display_name TEXT NOT NULL,
    selected_genres TEXT NOT NULL,            -- JSON list
    selected_artist_ids TEXT NOT NULL,         -- JSON list
    created_at REAL NOT NULL
);

-- videoId resolution cache: short-lived, never used as taste signal.
CREATE TABLE IF NOT EXISTS resolution_cache (
    track_id TEXT PRIMARY KEY,
    yt_video_id TEXT NOT NULL,
    resolved_at REAL NOT NULL
);

CREATE TABLE IF NOT EXISTS library (
    track_id TEXT PRIMARY KEY,
    added_at REAL NOT NULL,
    downloaded INTEGER NOT NULL DEFAULT 0,    -- 0/1, offline cache present
    local_audio_path TEXT
);
"""


class Database:
    """Thin wrapper; one instance per process, safe for single-writer use."""

    def __init__(self, db_path: str):
        Path(db_path).parent.mkdir(parents=True, exist_ok=True)
        self._db_path = db_path
        with self._connect() as conn:
            conn.executescript(SCHEMA)

    @contextmanager
    def _connect(self) -> Iterator[sqlite3.Connection]:
        conn = sqlite3.connect(self._db_path)
        conn.row_factory = sqlite3.Row
        try:
            yield conn
            conn.commit()
        finally:
            conn.close()

    # ---- tracks / artists (metadata cache) --------------------------

    def upsert_track(self, track: Track) -> None:
        with self._connect() as conn:
            conn.execute(
                """
                INSERT INTO tracks (id, title, artist_ids, artist_names, album,
                                     cover_url, duration_ms, isrc, genres)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    title=excluded.title, artist_ids=excluded.artist_ids,
                    artist_names=excluded.artist_names, album=excluded.album,
                    cover_url=excluded.cover_url, duration_ms=excluded.duration_ms,
                    isrc=excluded.isrc, genres=excluded.genres
                """,
                (
                    track.id, track.title, json.dumps(track.artist_ids),
                    json.dumps(track.artist_names), track.album, track.cover_url,
                    track.duration_ms, track.isrc, json.dumps(track.genres),
                ),
            )

    def get_track(self, track_id: str) -> Optional[Track]:
        with self._connect() as conn:
            row = conn.execute("SELECT * FROM tracks WHERE id = ?", (track_id,)).fetchone()
            return _row_to_track(row) if row else None

    def upsert_artist(self, artist: Artist) -> None:
        with self._connect() as conn:
            conn.execute(
                """
                INSERT INTO artists (id, name, image_url, genres)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    name=excluded.name, image_url=excluded.image_url, genres=excluded.genres
                """,
                (artist.id, artist.name, artist.image_url, json.dumps(artist.genres)),
            )

    # ---- playback events (the only taste source of truth) -----------

    def record_event(self, event: PlaybackEvent) -> None:
        with self._connect() as conn:
            conn.execute(
                """
                INSERT INTO playback_events
                    (track_id, signal, position_ms, duration_ms, timestamp, session_id)
                VALUES (?, ?, ?, ?, ?, ?)
                """,
                (
                    event.track_id, event.signal.value, event.position_ms,
                    event.duration_ms, event.timestamp, event.session_id,
                ),
            )

    def recent_events(self, limit: int = 5000) -> list[PlaybackEvent]:
        """Most recent first. The engine windows/decays over this itself."""
        with self._connect() as conn:
            rows = conn.execute(
                "SELECT * FROM playback_events ORDER BY timestamp DESC LIMIT ?",
                (limit,),
            ).fetchall()
            return [_row_to_event(r) for r in rows]

    def events_for_track(self, track_id: str) -> list[PlaybackEvent]:
        with self._connect() as conn:
            rows = conn.execute(
                "SELECT * FROM playback_events WHERE track_id = ? ORDER BY timestamp DESC",
                (track_id,),
            ).fetchall()
            return [_row_to_event(r) for r in rows]

    def recently_played_track_ids(self, limit: int = 50) -> list[str]:
        with self._connect() as conn:
            rows = conn.execute(
                """
                SELECT track_id, MAX(timestamp) as last_played
                FROM playback_events
                WHERE signal IN ('play_start', 'play_complete')
                GROUP BY track_id
                ORDER BY last_played DESC
                LIMIT ?
                """,
                (limit,),
            ).fetchall()
            return [r["track_id"] for r in rows]

    def event_count(self) -> int:
        with self._connect() as conn:
            return conn.execute("SELECT COUNT(*) AS c FROM playback_events").fetchone()["c"]

    # ---- taste seed (onboarding) --------------------------------------

    def save_taste_seed(self, seed: TasteSeed) -> None:
        with self._connect() as conn:
            conn.execute(
                """
                INSERT INTO taste_seed (id, display_name, selected_genres,
                                         selected_artist_ids, created_at)
                VALUES (1, ?, ?, ?, ?)
                ON CONFLICT(id) DO UPDATE SET
                    display_name=excluded.display_name,
                    selected_genres=excluded.selected_genres,
                    selected_artist_ids=excluded.selected_artist_ids
                """,
                (
                    seed.display_name, json.dumps(seed.selected_genres),
                    json.dumps(seed.selected_artist_ids), seed.created_at,
                ),
            )

    def get_taste_seed(self) -> Optional[TasteSeed]:
        with self._connect() as conn:
            row = conn.execute("SELECT * FROM taste_seed WHERE id = 1").fetchone()
            if not row:
                return None
            return TasteSeed(
                display_name=row["display_name"],
                selected_genres=json.loads(row["selected_genres"]),
                selected_artist_ids=json.loads(row["selected_artist_ids"]),
                created_at=row["created_at"],
            )

    # ---- resolution cache ------------------------------------------

    def cache_resolution(self, track_id: str, yt_video_id: str, resolved_at: float) -> None:
        with self._connect() as conn:
            conn.execute(
                """
                INSERT INTO resolution_cache (track_id, yt_video_id, resolved_at)
                VALUES (?, ?, ?)
                ON CONFLICT(track_id) DO UPDATE SET
                    yt_video_id=excluded.yt_video_id, resolved_at=excluded.resolved_at
                """,
                (track_id, yt_video_id, resolved_at),
            )

    def get_cached_video_id(self, track_id: str) -> Optional[tuple[str, float]]:
        with self._connect() as conn:
            row = conn.execute(
                "SELECT yt_video_id, resolved_at FROM resolution_cache WHERE track_id = ?",
                (track_id,),
            ).fetchone()
            return (row["yt_video_id"], row["resolved_at"]) if row else None

    # ---- library / offline ------------------------------------------

    def add_to_library(self, track_id: str, added_at: float) -> None:
        with self._connect() as conn:
            conn.execute(
                """
                INSERT INTO library (track_id, added_at, downloaded)
                VALUES (?, ?, 0)
                ON CONFLICT(track_id) DO NOTHING
                """,
                (track_id, added_at),
            )

    def mark_downloaded(self, track_id: str, local_path: str) -> None:
        with self._connect() as conn:
            conn.execute(
                "UPDATE library SET downloaded = 1, local_audio_path = ? WHERE track_id = ?",
                (local_path, track_id),
            )

    def library_track_ids(self) -> list[str]:
        with self._connect() as conn:
            rows = conn.execute("SELECT track_id FROM library ORDER BY added_at DESC").fetchall()
            return [r["track_id"] for r in rows]


def _row_to_track(row: sqlite3.Row) -> Track:
    return Track(
        id=row["id"],
        title=row["title"],
        artist_ids=json.loads(row["artist_ids"]),
        artist_names=json.loads(row["artist_names"]),
        album=row["album"],
        cover_url=row["cover_url"],
        duration_ms=row["duration_ms"],
        isrc=row["isrc"],
        genres=json.loads(row["genres"]),
    )


def _row_to_event(row: sqlite3.Row) -> PlaybackEvent:
    return PlaybackEvent(
        track_id=row["track_id"],
        signal=SignalType(row["signal"]),
        position_ms=row["position_ms"],
        duration_ms=row["duration_ms"],
        timestamp=row["timestamp"],
        session_id=row["session_id"],
    )
