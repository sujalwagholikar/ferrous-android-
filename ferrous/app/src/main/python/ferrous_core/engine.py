"""
Ferrous — recommendation & play-next engine.

Design in one paragraph: every PlaybackEvent nudges a track's and an
artist's affinity score up or down. Scores are *derived fresh* from
the event log each time (see build_affinity_frame), never mutated in
place — that keeps the system debuggable (dump the events, see the
score) and makes it trivial to change the scoring function later
without a migration. Anti-repetition is a separate, orthogonal
penalty applied at *ranking* time, not baked into the stored score:
a track you love can still have a terrible instantaneous rank right
after you've just heard it, and recover a few hours later.

Numpy/pandas are used deliberately here (not just for speed): pandas
gives us groupby-based aggregation across thousands of events without
hand-rolled loops, and numpy vectorizes the time-decay and penalty
math over the whole candidate pool in one pass. For small libraries
this would run fine in pure Python too, but this is the one place in
the app where "a bit of real data science" was requested, so it lives
here rather than being spread across the codebase.
"""

from __future__ import annotations

import math
from dataclasses import dataclass
from time import time
from typing import Optional

import numpy as np
import pandas as pd

from .models import PlaybackEvent, SignalType, Track

# ---------------------------------------------------------------------------
# Tunable constants. Keeping these as named constants (not magic numbers
# scattered through the math) is what makes the scoring rules auditable.
# ---------------------------------------------------------------------------

FULL_LISTEN_RATIO = 0.85          # >= this fraction played counts as a full listen
EARLY_SKIP_RATIO = 0.20           # skip before this point = strong negative

# Point values per signal. Deliberately simple/linear — the *shape* of
# taste (what wins over time) comes from decay + volume, not from
# exotic weighting here.
SIGNAL_WEIGHTS: dict[SignalType, float] = {
    SignalType.PLAY_COMPLETE: 3.0,
    SignalType.LIKE: 4.0,
    SignalType.REPLAY: 2.5,          # replaying is one of the strongest organic signals
    SignalType.ADD_TO_LIBRARY: 2.0,
    SignalType.PLAY_START: 0.2,      # weak positive just for starting a track
    SignalType.SKIP_LATE: -0.5,      # heard most of it and still skipped
    SignalType.SKIP_EARLY: -1.5,     # rejected almost immediately
    SignalType.UNLIKE: -4.0,
}

# A "partial listen" (started, not completed, not explicitly skipped as
# early/late — e.g. app closed mid-track) contributes a small signal
# proportional to how far they got, but never reaches full-listen weight.
PARTIAL_LISTEN_MAX_WEIGHT = 1.0

# Half-life (in days) for taste decay: an event this old counts for half
# its original weight. Keeps the profile responsive to *current* taste
# rather than anchored forever to whatever you played in week one.
TASTE_HALF_LIFE_DAYS = 21.0

# Anti-repetition penalty: a track/artist played recently is suppressed
# from ranking, with the penalty decaying back to zero over this window.
REPEAT_PENALTY_HALF_LIFE_HOURS = 6.0
REPEAT_PENALTY_STRENGTH = 6.0      # score units subtracted immediately after play
ARTIST_REPEAT_PENALTY_STRENGTH = 2.5  # softer — hearing the same artist isn't as bad as the same song

# Below this many total events, the cold-start seed (genres/artists
# picked at onboarding) is blended in at full strength. Above it, the
# seed fades out in favor of real behavior.
COLD_START_EVENT_FLOOR = 40
COLD_START_FADE_EVENTS = 150       # seed influence reaches ~0 by this many events


def _signal_weight(event: PlaybackEvent) -> float:
    """Resolve a single event to a raw (pre-decay) score contribution."""
    if event.signal == SignalType.PLAY_START:
        ratio = event.completion_ratio
        # A play_start alone (no later complete/skip row) usually means
        # the session ended mid-track. Treat it as a partial listen
        # scaled by how far it got, capped well below a full listen.
        if ratio > 0:
            return min(PARTIAL_LISTEN_MAX_WEIGHT, ratio * PARTIAL_LISTEN_MAX_WEIGHT * 1.2)
        return SIGNAL_WEIGHTS[SignalType.PLAY_START]
    return SIGNAL_WEIGHTS.get(event.signal, 0.0)


def _decay_factor(age_seconds: np.ndarray, half_life_days: float) -> np.ndarray:
    half_life_seconds = half_life_days * 86400.0
    # exp(-ln(2) * age / half_life) — standard exponential half-life decay
    return np.exp(-math.log(2) * age_seconds / half_life_seconds)


@dataclass(slots=True)
class ScoredTrack:
    track_id: str
    base_affinity: float        # long-run taste score, decayed but NOT repeat-penalized
    rank_score: float           # base_affinity minus current repeat penalties
    reasons: list[str]          # human-readable, for a "why this was recommended" debug view


def _events_to_frame(events: list[PlaybackEvent]) -> pd.DataFrame:
    if not events:
        return pd.DataFrame(
            columns=["track_id", "signal", "position_ms", "duration_ms", "timestamp", "weight"]
        )
    df = pd.DataFrame(
        {
            "track_id": [e.track_id for e in events],
            "signal": [e.signal.value for e in events],
            "position_ms": [e.position_ms for e in events],
            "duration_ms": [e.duration_ms for e in events],
            "timestamp": [e.timestamp for e in events],
        }
    )
    df["weight"] = [_signal_weight(e) for e in events]
    return df


def build_affinity_frame(events: list[PlaybackEvent], now: Optional[float] = None) -> pd.DataFrame:
    """
    Collapse raw events into one decayed affinity score per track_id.

    Returns a DataFrame indexed by track_id with columns:
      affinity        -- decayed, aggregated taste score
      last_played_at  -- most recent timestamp of any play-type event
      event_count     -- how many raw events fed this score (for confidence)
    """
    now = now if now is not None else time()
    df = _events_to_frame(events)
    if df.empty:
        return pd.DataFrame(columns=["affinity", "last_played_at", "event_count"])

    age_seconds = now - df["timestamp"].to_numpy()
    df["decayed_weight"] = df["weight"].to_numpy() * _decay_factor(age_seconds, TASTE_HALF_LIFE_DAYS)

    grouped = df.groupby("track_id").agg(
        affinity=("decayed_weight", "sum"),
        last_played_at=("timestamp", "max"),
        event_count=("signal", "count"),
    )
    return grouped


def _cold_start_blend_factor(total_events: int) -> float:
    """1.0 below the floor, fading linearly to 0.0 by COLD_START_FADE_EVENTS."""
    if total_events <= COLD_START_EVENT_FLOOR:
        return 1.0
    if total_events >= COLD_START_FADE_EVENTS:
        return 0.0
    span = COLD_START_FADE_EVENTS - COLD_START_EVENT_FLOOR
    return 1.0 - (total_events - COLD_START_EVENT_FLOOR) / span


def apply_cold_start_seed(
    affinity_frame: pd.DataFrame,
    seed_track_ids: list[str],
    total_event_count: int,
    seed_bonus: float = 2.0,
) -> pd.DataFrame:
    """
    Nudge affinity for tracks matching the onboarding seed (e.g. top
    tracks of artists the user picked at onboarding), fading out as
    real listening history accumulates. `affinity_frame` is mutated
    via a copy and returned.
    """
    frame = affinity_frame.copy()
    blend = _cold_start_blend_factor(total_event_count)
    if blend <= 0 or not seed_track_ids:
        return frame

    for track_id in seed_track_ids:
        bonus = seed_bonus * blend
        if track_id in frame.index:
            frame.loc[track_id, "affinity"] += bonus
        else:
            frame.loc[track_id] = {"affinity": bonus, "last_played_at": 0.0, "event_count": 0}
    return frame


def rank_candidates(
    candidate_track_ids: list[str],
    affinity_frame: pd.DataFrame,
    artist_of: dict[str, str],
    recent_play_log: list[tuple[str, str, float]],
    now: Optional[float] = None,
) -> list[ScoredTrack]:
    """
    Produce a ranked list of candidates for "what to play next" /
    recommendations, applying the anti-repetition penalty on top of
    base affinity.

    recent_play_log: list of (track_id, artist_id, played_at_timestamp)
    tuples, most-recent plays — used purely for the repeat penalty, kept
    separate from the long-run affinity calculation so the two concerns
    (what you like vs. what you just heard) stay independently tunable.
    """
    now = now if now is not None else time()
    if not candidate_track_ids:
        return []

    # Precompute decaying penalties from recent plays, per track and per artist.
    track_penalty: dict[str, float] = {}
    artist_penalty: dict[str, float] = {}
    half_life_seconds = REPEAT_PENALTY_HALF_LIFE_HOURS * 3600.0
    for played_track_id, played_artist_id, played_at in recent_play_log:
        age = max(0.0, now - played_at)
        decay = math.exp(-math.log(2) * age / half_life_seconds)
        track_penalty[played_track_id] = track_penalty.get(played_track_id, 0.0) + (
            REPEAT_PENALTY_STRENGTH * decay
        )
        if played_artist_id:
            artist_penalty[played_artist_id] = artist_penalty.get(played_artist_id, 0.0) + (
                ARTIST_REPEAT_PENALTY_STRENGTH * decay
            )

    scored: list[ScoredTrack] = []
    for track_id in candidate_track_ids:
        base = float(affinity_frame.loc[track_id, "affinity"]) if track_id in affinity_frame.index else 0.0
        penalty = track_penalty.get(track_id, 0.0)
        artist_id = artist_of.get(track_id, "")
        penalty += artist_penalty.get(artist_id, 0.0)

        reasons = []
        if base > 3.0:
            reasons.append("Frequently played / liked")
        elif base > 0:
            reasons.append("Matches your taste profile")
        else:
            reasons.append("New / exploratory pick")
        if penalty > 0.1:
            reasons.append("Recently heard — temporarily lowered")

        scored.append(
            ScoredTrack(
                track_id=track_id,
                base_affinity=base,
                rank_score=base - penalty,
                reasons=reasons,
            )
        )

    scored.sort(key=lambda s: s.rank_score, reverse=True)
    return scored


def pick_next_track(
    scored_candidates: list[ScoredTrack],
    exclude_track_ids: Optional[set[str]] = None,
) -> Optional[ScoredTrack]:
    """
    Final play-next selection. Deliberately NOT pure argmax: a small
    amount of weighted randomness among the top band of candidates
    avoids the queue feeling robotic/predictable while still strongly
    favoring high-affinity, low-penalty tracks.
    """
    exclude_track_ids = exclude_track_ids or set()
    pool = [c for c in scored_candidates if c.track_id not in exclude_track_ids]
    if not pool:
        return None

    top_band = pool[: min(5, len(pool))]
    # Shift scores so the softmax weights are stable even when scores are negative.
    scores = np.array([c.rank_score for c in top_band], dtype=np.float64)
    shifted = scores - scores.max()
    weights = np.exp(shifted / 2.0)  # temperature=2.0 softens the distribution
    probabilities = weights / weights.sum()

    choice_index = np.random.choice(len(top_band), p=probabilities)
    return top_band[choice_index]


def build_taste_summary(
    affinity_frame: pd.DataFrame,
    tracks_by_id: dict[str, Track],
    top_n: int = 10,
) -> dict:
    """
    Human-facing summary for a "Your taste" / debug settings screen:
    top tracks and the genre/artist distribution behind them.
    """
    if affinity_frame.empty:
        return {"top_tracks": [], "top_genres": [], "top_artists": []}

    ranked = affinity_frame.sort_values("affinity", ascending=False)
    top_track_ids = [tid for tid in ranked.index[:top_n] if tid in tracks_by_id]

    genre_totals: dict[str, float] = {}
    artist_totals: dict[str, float] = {}
    for track_id, row in ranked.iterrows():
        track = tracks_by_id.get(track_id)
        if not track:
            continue
        for genre in track.genres:
            genre_totals[genre] = genre_totals.get(genre, 0.0) + row["affinity"]
        for artist_name in track.artist_names:
            artist_totals[artist_name] = artist_totals.get(artist_name, 0.0) + row["affinity"]

    top_genres = sorted(genre_totals.items(), key=lambda kv: kv[1], reverse=True)[:8]
    top_artists = sorted(artist_totals.items(), key=lambda kv: kv[1], reverse=True)[:8]

    return {
        "top_tracks": top_track_ids,
        "top_genres": [g for g, _ in top_genres],
        "top_artists": [a for a, _ in top_artists],
    }
