"""
Ferrous — core data models.

These are plain dataclasses shared across the scraping pipeline, the
local database layer, and the recommendation engine. Keeping them
framework-free (no Android/Kotlin types leak in here) means the same
Python package can be unit-tested on a desktop interpreter before it
ever touches Chaquopy.
"""

from __future__ import annotations

from dataclasses import dataclass, field
from enum import Enum
from time import time
from typing import Optional


class SignalType(str, Enum):
    """Every listening-related event we record for a track."""

    PLAY_START = "play_start"
    PLAY_COMPLETE = "play_complete"   # played past the "full listen" threshold
    SKIP_EARLY = "skip_early"         # skipped in the first ~20% of the track
    SKIP_LATE = "skip_late"           # skipped after 20%, before the full-listen threshold
    LIKE = "like"
    UNLIKE = "unlike"
    REPLAY = "replay"                 # same track started again within one session
    ADD_TO_LIBRARY = "add_to_library"


@dataclass(slots=True)
class Artist:
    id: str                       # Spotify artist id (from SpotifyScraper URL/slug)
    name: str
    image_url: Optional[str] = None
    genres: list[str] = field(default_factory=list)


@dataclass(slots=True)
class Track:
    """
    A track's identity is anchored to Spotify's id (stable, canonical).
    The YouTube Music videoId and resolved stream URL are resolved
    lazily and cached — they are NOT part of the track's identity,
    because a stream URL expires and a videoId mapping can change.
    """

    id: str                       # Spotify track id
    title: str
    artist_ids: list[str]
    artist_names: list[str]       # denormalized for display without a join
    album: str
    cover_url: Optional[str]
    duration_ms: int
    isrc: Optional[str] = None
    genres: list[str] = field(default_factory=list)

    # Resolved lazily by the ytmusicapi -> pytubefix pipeline. Never
    # persisted to the taste-profile DB; these live in a short-TTL
    # resolution cache only (see resolver.py).
    yt_video_id: Optional[str] = None


@dataclass(slots=True)
class PlaybackEvent:
    """
    One row of raw listening history. This is the only thing the
    recommendation engine ever learns from — every score is derived
    by replaying/aggregating these events, never by mutating a
    track's "score" in place. That makes the engine re-derivable and
    easy to debug: if a recommendation looks wrong, you can dump the
    events for that track and see exactly why.
    """

    track_id: str
    signal: SignalType
    position_ms: int              # playback position when the event fired
    duration_ms: int              # track's total duration, for ratio calc
    timestamp: float = field(default_factory=time)
    session_id: str = ""

    @property
    def completion_ratio(self) -> float:
        if self.duration_ms <= 0:
            return 0.0
        return min(1.0, self.position_ms / self.duration_ms)


@dataclass(slots=True)
class TasteSeed:
    """
    Captured once, at onboarding. Feeds the cold-start scorer until
    enough real PlaybackEvents exist to take over (see
    engine.py:COLD_START_EVENT_FLOOR).
    """

    display_name: str
    selected_genres: list[str] = field(default_factory=list)
    selected_artist_ids: list[str] = field(default_factory=list)
    created_at: float = field(default_factory=time)
