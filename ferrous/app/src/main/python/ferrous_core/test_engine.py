"""
Ferrous — tests for the recommendation engine, storage layer, and
scoring rules. Runs in plain CPython (no Chaquopy/Android needed) so
the core logic can be validated before ever touching a device build.

Run with: python3 -m pytest ferrous_core/test_engine.py -v
"""

from __future__ import annotations

import tempfile
import time

import pytest

from ferrous_core import engine
from ferrous_core.models import PlaybackEvent, SignalType, Track
from ferrous_core.storage import Database


# ---------------------------------------------------------------------------
# storage
# ---------------------------------------------------------------------------


def test_storage_roundtrip_track():
    with tempfile.TemporaryDirectory() as tmp:
        db = Database(f"{tmp}/test.db")
        track = Track(
            id="t1", title="Test Song", artist_ids=["a1"], artist_names=["Artist One"],
            album="Album", cover_url="http://example.com/cover.jpg", duration_ms=200_000,
        )
        db.upsert_track(track)
        fetched = db.get_track("t1")
        assert fetched is not None
        assert fetched.title == "Test Song"
        assert fetched.artist_ids == ["a1"]


def test_storage_event_log_and_recently_played():
    with tempfile.TemporaryDirectory() as tmp:
        db = Database(f"{tmp}/test.db")
        now = time.time()
        db.record_event(PlaybackEvent("t1", SignalType.PLAY_START, 0, 200_000, timestamp=now - 100))
        db.record_event(PlaybackEvent("t1", SignalType.PLAY_COMPLETE, 190_000, 200_000, timestamp=now - 90))
        db.record_event(PlaybackEvent("t2", SignalType.PLAY_START, 0, 180_000, timestamp=now - 10))

        assert db.event_count() == 3
        recent = db.recently_played_track_ids(limit=10)
        assert recent[0] == "t2"  # most recent first
        assert "t1" in recent


def test_taste_seed_roundtrip():
    with tempfile.TemporaryDirectory() as tmp:
        db = Database(f"{tmp}/test.db")
        from ferrous_core.models import TasteSeed

        seed = TasteSeed(display_name="Sujal", selected_genres=["Rock", "Lo-Fi"], selected_artist_ids=["a1", "a2"])
        db.save_taste_seed(seed)
        fetched = db.get_taste_seed()
        assert fetched is not None
        assert fetched.display_name == "Sujal"
        assert fetched.selected_genres == ["Rock", "Lo-Fi"]


# ---------------------------------------------------------------------------
# engine: core scoring rules
# ---------------------------------------------------------------------------


def _event(track_id, signal, ratio=1.0, duration_ms=200_000, age_seconds=0, session=""):
    return PlaybackEvent(
        track_id=track_id,
        signal=signal,
        position_ms=int(duration_ms * ratio),
        duration_ms=duration_ms,
        timestamp=time.time() - age_seconds,
        session_id=session,
    )


def test_full_listen_plus_like_outscores_partial_listen():
    """Core product requirement: full listen + like = strong signal,
    partial listen = weak/no signal."""
    strong_events = [
        _event("liked_song", SignalType.PLAY_COMPLETE, 0.95),
        _event("liked_song", SignalType.LIKE, 1.0),
    ]
    weak_events = [
        _event("skimmed_song", SignalType.PLAY_START, ratio=0.3),
    ]
    frame = engine.build_affinity_frame(strong_events + weak_events)

    assert frame.loc["liked_song", "affinity"] > frame.loc["skimmed_song", "affinity"]
    # weak signal should be small, not comparable to a real full-listen+like
    assert frame.loc["skimmed_song", "affinity"] < 1.0
    assert frame.loc["liked_song", "affinity"] > 5.0


def test_early_skip_is_a_strong_negative():
    events = [
        _event("rejected_song", SignalType.SKIP_EARLY, ratio=0.05),
    ]
    frame = engine.build_affinity_frame(events)
    assert frame.loc["rejected_song", "affinity"] < 0


def test_replay_is_a_strong_positive_signal():
    events = [
        _event("replayed_song", SignalType.PLAY_COMPLETE, 1.0),
        _event("replayed_song", SignalType.REPLAY, 1.0),
    ]
    once_events = [
        _event("played_once", SignalType.PLAY_COMPLETE, 1.0),
    ]
    frame = engine.build_affinity_frame(events + once_events)
    assert frame.loc["replayed_song", "affinity"] > frame.loc["played_once", "affinity"]


def test_decay_reduces_old_event_influence():
    recent = [_event("recent_fav", SignalType.PLAY_COMPLETE, 1.0, age_seconds=0)]
    old = [_event("old_fav", SignalType.PLAY_COMPLETE, 1.0, age_seconds=60 * 86400)]  # 60 days old
    frame = engine.build_affinity_frame(recent + old)
    assert frame.loc["recent_fav", "affinity"] > frame.loc["old_fav", "affinity"]
    # old event should have decayed to well under half its original weight after ~3 half-lives
    assert frame.loc["old_fav", "affinity"] < frame.loc["recent_fav", "affinity"] * 0.3


# ---------------------------------------------------------------------------
# engine: anti-repetition
# ---------------------------------------------------------------------------


def test_recently_played_track_is_penalized_in_ranking():
    events = [
        _event("favorite_track", SignalType.PLAY_COMPLETE, 1.0),
        _event("favorite_track", SignalType.LIKE, 1.0),
    ]
    affinity = engine.build_affinity_frame(events)

    now = time.time()
    # favorite_track was JUST played
    recent_log = [("favorite_track", "artist_x", now - 30)]

    ranked = engine.rank_candidates(
        candidate_track_ids=["favorite_track", "unheard_track"],
        affinity_frame=affinity,
        artist_of={"favorite_track": "artist_x", "unheard_track": "artist_y"},
        recent_play_log=recent_log,
        now=now,
    )
    favorite_result = next(r for r in ranked if r.track_id == "favorite_track")
    # base affinity should still be high...
    assert favorite_result.base_affinity > 5.0
    # ...but rank_score should be suppressed by the repeat penalty
    assert favorite_result.rank_score < favorite_result.base_affinity


def test_repeat_penalty_decays_over_time():
    events = [_event("loved_song", SignalType.PLAY_COMPLETE, 1.0), _event("loved_song", SignalType.LIKE, 1.0)]
    affinity = engine.build_affinity_frame(events)
    now = time.time()

    just_played = engine.rank_candidates(
        ["loved_song"], affinity, {"loved_song": "a1"},
        recent_play_log=[("loved_song", "a1", now - 60)], now=now,
    )[0]

    played_long_ago = engine.rank_candidates(
        ["loved_song"], affinity, {"loved_song": "a1"},
        recent_play_log=[("loved_song", "a1", now - 12 * 3600)], now=now,  # 12h = 2 half-lives
    )[0]

    assert played_long_ago.rank_score > just_played.rank_score


def test_same_artist_different_song_gets_softer_penalty_than_exact_repeat():
    events = [
        _event("song_a", SignalType.PLAY_COMPLETE, 1.0),
        _event("song_b", SignalType.PLAY_COMPLETE, 1.0),
    ]
    affinity = engine.build_affinity_frame(events)
    now = time.time()
    # song_a was just played by artist_x; song_b is a DIFFERENT song by the SAME artist
    recent_log = [("song_a", "artist_x", now - 30)]

    ranked = engine.rank_candidates(
        ["song_a", "song_b"], affinity,
        artist_of={"song_a": "artist_x", "song_b": "artist_x"},
        recent_play_log=recent_log, now=now,
    )
    song_a_result = next(r for r in ranked if r.track_id == "song_a")
    song_b_result = next(r for r in ranked if r.track_id == "song_b")
    # exact repeat (song_a) should be penalized more than same-artist (song_b)
    penalty_a = song_a_result.base_affinity - song_a_result.rank_score
    penalty_b = song_b_result.base_affinity - song_b_result.rank_score
    assert penalty_a > penalty_b
    assert penalty_b > 0  # artist penalty should still apply, just softer


def test_pick_next_track_excludes_requested_ids():
    events = [_event("a", SignalType.PLAY_COMPLETE, 1.0)]
    affinity = engine.build_affinity_frame(events)
    ranked = engine.rank_candidates(["a", "b", "c"], affinity, {}, [])
    chosen = engine.pick_next_track(ranked, exclude_track_ids={"a", "b"})
    assert chosen is not None
    assert chosen.track_id == "c"


def test_pick_next_track_returns_none_when_all_excluded():
    events = [_event("a", SignalType.PLAY_COMPLETE, 1.0)]
    affinity = engine.build_affinity_frame(events)
    ranked = engine.rank_candidates(["a"], affinity, {}, [])
    chosen = engine.pick_next_track(ranked, exclude_track_ids={"a"})
    assert chosen is None


# ---------------------------------------------------------------------------
# engine: cold start
# ---------------------------------------------------------------------------


def test_cold_start_seed_boosts_unheard_track():
    affinity = engine.build_affinity_frame([])  # no history at all
    boosted = engine.apply_cold_start_seed(affinity, ["seed_track"], total_event_count=0)
    assert boosted.loc["seed_track", "affinity"] > 0


def test_cold_start_seed_fades_out_with_real_history():
    affinity = engine.build_affinity_frame([])
    early = engine.apply_cold_start_seed(affinity, ["seed_track"], total_event_count=10)
    faded = engine.apply_cold_start_seed(affinity, ["seed_track"], total_event_count=500)
    assert early.loc["seed_track", "affinity"] > 0
    # once fully faded, the seed contributes nothing — the track should not
    # be artificially present in the affinity frame at all (a track with
    # zero real plays and zero seed influence has no score to report)
    assert "seed_track" not in faded.index


def test_cold_start_seed_partial_fade_is_between_full_and_zero():
    affinity = engine.build_affinity_frame([])
    early = engine.apply_cold_start_seed(affinity, ["seed_track"], total_event_count=10)
    midway = engine.apply_cold_start_seed(
        affinity, ["seed_track"],
        total_event_count=(engine.COLD_START_EVENT_FLOOR + engine.COLD_START_FADE_EVENTS) // 2,
    )
    assert 0 < midway.loc["seed_track", "affinity"] < early.loc["seed_track", "affinity"]


if __name__ == "__main__":
    import sys
    sys.exit(pytest.main([__file__, "-v"]))
