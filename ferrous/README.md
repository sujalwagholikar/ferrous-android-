# Ferrous

A personal music player project: Spotify-style browsing and metadata,
playback sourced through YouTube Music, and an on-device recommendation
engine that learns from what you actually listen to — not what you
click.

Built as a personal learning project by **Sujal Wagholikar**
([@sujalwagholikar](https://instagram.com/sujalwagholikar) on Instagram,
[sujalwagholikar](https://github.com/sujalwagholikar) on GitHub).

> **This project is for personal/educational use only.** It is not
> published or distributed via any app store, and is not affiliated
> with Spotify, YouTube, or Google. See [`docs/LEGAL_AND_SCOPE.md`](docs/LEGAL_AND_SCOPE.md)
> for a full, honest accounting of why that matters and what the
> actual constraints are.

## What this is

- **Kotlin + Jetpack Compose** frontend — native Android UI, Media3/
  ExoPlayer for actual audio playback, Material3 theming.
- **Python backend, embedded in the APK via Chaquopy** — handles
  metadata lookup, YouTube Music resolution, and all recommendation-
  engine logic. Ships as part of the app; no backend server.
- **A real recommendation/play-next engine** (`ferrous_core/engine.py`)
  built on pandas/numpy, scoring tracks from listening behavior
  (full listens, skips, likes, replays) with time-decay and an
  anti-repetition penalty system — not a static "liked songs" list.

## Repository layout

```
Ferrous/
├── README.md
├── docs/                     ← documentation only, nothing executable
│   ├── LEGAL_AND_SCOPE.md
│   ├── ARCHITECTURE.md
│   ├── FONTS.md
│   └── branding/
├── settings.gradle.kts
├── build.gradle.kts
└── app/                      ← everything else lives here
    ├── build.gradle.kts
    ├── proguard-rules.pro
    ├── src/main/
    │   ├── AndroidManifest.xml
    │   ├── assets/            ← splash SVG
    │   ├── java/...            ← all Kotlin source
    │   ├── python/ferrous_core/  ← all Python source
    │   └── res/                ← icons, themes, fonts
```

Per the project's own scope constraint: everything that isn't a doc or
build-config file lives inside `app/`, with no sprawl of extra
top-level folders.

## Building

1. Install Android Studio (Ladybug/Koala or newer) with the NDK
   component — Chaquopy needs it.
2. Download the three font families into `app/src/main/res/font/` —
   see [`docs/FONTS.md`](docs/FONTS.md) for exact files and sources.
3. Open the project in Android Studio; let Gradle sync (first sync
   will download a full Python distribution for `arm64-v8a` via
   Chaquopy — this takes a while and needs a real network connection).
4. Build → Generate Signed Bundle / APK, or just Run on a connected
   device (sideloading only — this is not meant for the Play Store;
   see the legal doc above).

## Running the Python core's tests standalone

The recommendation engine and storage layer are plain CPython — no
Android/Chaquopy needed to test them:

```bash
cd app/src/main/python
pip install -r requirements-dev.txt
python3 -m pytest ferrous_core/test_engine.py -v
```

## Known fragile point

`ferrous_core/resolver.py` (YouTube Music → playable stream URL) is,
by design and by YouTube's own repeated behavior changes, the single
most likely thing to break over time. Read that file's module
docstring before filing anything as a "bug" — it documents the
specific failure modes and why a fallback-chain approach was chosen
over trusting any one method.

## Documentation

- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — how the pieces fit together, and why
- [`docs/LEGAL_AND_SCOPE.md`](docs/LEGAL_AND_SCOPE.md) — the ToS/policy conflicts this project
  knowingly accepts, and the boundaries that keeps it personal-use-only
- [`docs/FONTS.md`](docs/FONTS.md) — exact font files and sources
