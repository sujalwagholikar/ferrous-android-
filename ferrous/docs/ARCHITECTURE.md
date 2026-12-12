# Architecture

## Data flow, end to end

```
 User searches/browses
        │
        ▼
 Kotlin UI (Compose)
        │  PythonBridge.searchTracks() / getPlaylistTracks() / etc.
        ▼
 ferrous_core.bridge  (JSON envelope in/out — the ONLY Python module
        │               Kotlin calls directly)
        ▼
 ferrous_core.metadata_source  (SpotifyScraper wrapper)
        │
        ▼
 Track/Artist cached in SQLite (ferrous_core.storage)
        │
        │  user taps a track
        ▼
 PlayerController.play(track)
        │  PythonBridge.resolvePlayableUrl(track.id)
        ▼
 ferrous_core.bridge → ferrous_core.resolver
        │  1. ytmusicapi: title+artist → YouTube Music videoId
        │  2. pytubefix:  videoId → googlevideo.com stream URL
        ▼
 Kotlin: MediaItem(uri = stream_url) → Media3 ExoPlayer
        │
        ▼
 Audio plays. Position updates feed PlayerController, which fires
 PythonBridge.recordEvent(...) at the right moments (play_start,
 play_complete at 85%+, skip_early/skip_late on manual skip).
        │
        ▼
 ferrous_core.storage.playback_events  (the ONLY taste data source)
        │
        ▼
 ferrous_core.engine.build_affinity_frame()  — re-derived on demand,
 never mutated in place. Used by get_recommendations / get_next_track.
```

## Why a JSON bridge instead of passing Python objects directly to Kotlin

Chaquopy *can* let Kotlin call Python object methods and read
attributes directly via its `PyObject` wrapper. This project
deliberately doesn't do that beyond the single `bridge.py` entry
point, because:

- every other Python module (`models.py`, `engine.py`, `storage.py`,
  `resolver.py`) is fully testable in plain CPython, with zero
  Android/Chaquopy dependency — see `test_engine.py`, which runs via
  plain `pytest`, no device or emulator needed
- the contract between Kotlin and Python is a stable, explicit JSON
  shape (`{"ok": ..., "data"/"error": ...}`), which makes the boundary
  easy to reason about, log, and debug — a failure is always "the JSON
  didn't parse" or "ok was false," never a cross-language stack trace
  threading through both runtimes
- if the Python side's internal structure changes (say, `engine.py`
  gets a totally different scoring algorithm), nothing on the Kotlin
  side needs to change as long as `bridge.py`'s JSON shapes stay the
  same

## Why playback events are append-only, never mutated

`ferrous_core/storage.py`'s `playback_events` table is insert-only.
`engine.py`'s `build_affinity_frame()` recomputes every score from
scratch each time it's called, by replaying the event log with decay
applied. This is slightly more CPU work than maintaining a running
score per track, but:

- it makes the system debuggable: if a recommendation looks wrong,
  dump `events_for_track(track_id)` and the score is fully explained
  by what's there — there's no hidden mutable state that drifted
- it makes the decay math (`TASTE_HALF_LIFE_DAYS`) and the scoring
  weights (`SIGNAL_WEIGHTS`) safe to change at any time without a data
  migration — the next read just computes differently
- it's the natural shape for a future backend sync: an append-only
  event log is exactly what you'd want to upload incrementally,
  versus a mutable "current score" table that has no history to sync

## Why the repeat-penalty is separate from the affinity score

`rank_candidates()` takes the long-run `affinity_frame` (what you
generally like) and applies a *separate*, short-horizon penalty based
on `recent_play_log` (what you *just* heard). These are kept
independent rather than folded into one score because they answer
different questions on different timescales:

- affinity: "does this user like this track, generally?" — changes
  slowly, decays over `TASTE_HALF_LIFE_DAYS` (21 days)
- repeat penalty: "did we just play this?" — decays over
  `REPEAT_PENALTY_HALF_LIFE_HOURS` (6 hours)

A track you love should have high affinity *and* still rank low in
the next 10 minutes of a session right after you heard it — that's
only representable if the two numbers are computed and combined
separately, not merged into a single persistent score.

## Why onboarding's cold-start seed fades out rather than being removed

`apply_cold_start_seed()` blends in a bonus for onboarding-selected
artists' top tracks, scaled by `_cold_start_blend_factor()`, which
is 1.0 below `COLD_START_EVENT_FLOOR` events and linearly fades to
0.0 by `COLD_START_FADE_EVENTS`. This is deliberately a *fade*, not a
hard cutoff or a permanent floor, because:

- a hard cutoff would cause a visible, jarring shift in
  recommendations at some arbitrary event count
- a permanent floor would mean onboarding picks the user later
  disliked (or whose taste changed) stay artificially boosted forever
- real listening behavior should earn its way to being the dominant
  signal gradually, which is exactly what a decaying blend achieves

## Known seams for future work (not built yet)

- **Backend sync**: `storage.py`'s module docstring notes this
  explicitly — `playback_events` (recent-first, timestamped) and
  `taste_seed` (single row) are the two tables a sync job would need;
  `tracks`/`artists` are a rebuildable metadata cache.
- **Offline downloads**: `library` table has a `downloaded`/
  `local_audio_path` column pair already; the actual download-to-disk
  + `mark_downloaded()` wiring and playback-from-local-file fallback
  in `PlayerController` is not yet implemented.
- **Liked-state tracking**: `MainActivity.kt`'s Now Playing wiring has
  a `isLiked = false` placeholder — a small liked-track-id cache
  (read once per session from `playback_events` where signal=LIKE,
  most recent per track) is the natural next piece.
- **Previous-track navigation**: `onSkipPrevious` is a no-op stub —
  needs a simple play-history stack in `PlayerController`.
