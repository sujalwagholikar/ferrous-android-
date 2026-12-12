# Legal & scope notes

This document exists so that this project's constraints are written
down explicitly, not left implicit in code comments where they're
easy to lose track of. Read it before changing the project's
distribution scope.

## What this project is

A personal, educational Android app. It is:
- built by one person, for their own device(s)
- distributed only as a sideloaded APK via this GitHub repository
- never submitted to the Google Play Store or any other app store
- never offered as a hosted service to other users

## Why that distinction matters

This app's core pipeline combines three things that, individually,
are fine, but together create real policy conflicts if distributed
more broadly:

### 1. Spotify metadata (via SpotifyScraper) feeding YouTube-sourced playback

Spotify's Developer Policy prohibits using data obtained through
Spotify (official API or otherwise) in a product whose actual audio
playback is sourced from a different service. This project's pipeline
— SpotifyScraper for metadata/art, pytubefix for the actual audio —
is exactly that combination. Spotify's policy is written to prevent
exactly this kind of app from existing as a public product.

**What keeps this acceptable at this project's scope:** nobody
outside the developer is using this as a Spotify-metadata-powered
product. It's one person's own listening tool. The moment this is
offered to others — a Play Store listing, a shared APK marketed as a
"Spotify alternative," a hosted web version — that reasoning no
longer holds, and the pipeline would need to be rebuilt around
licensed data sources.

### 2. SpotifyScraper itself

SpotifyScraper reads Spotify's public web-player data without going
through the official OAuth API. Spotify's Terms of Service generally
prohibit scraping, regardless of what's done with the data
afterward. SpotifyScraper's own documentation flags itself as
intended for educational/personal use for exactly this reason.

### 3. pytubefix / YouTube Music stream resolution

Resolving a direct audio stream URL from YouTube Music, outside
YouTube's own official API/SDK, violates YouTube's Terms of Service.
Google has a documented pattern of pursuing takedowns against
publicly distributed apps that do this (NewPipe and similar projects
are permanently excluded from the Play Store and exist only via
sideloading/F-Droid for this reason). This project accepts the same
constraint NewPipe accepts: sideload-only, never store-distributed.

### 4. Technical fragility (not a legal issue, but related)

Independent of the ToS question, `ferrous_core/resolver.py`'s
approach is inherently unstable: YouTube has repeatedly changed
server-side behavior in ways that break stream resolution (SABR-only
URLs, signature-cipher changes, per-client-profile reliability
shifts) throughout 2026. This is expected to require ongoing
maintenance — treat `resolver.py` as "needs periodic attention," not
"fixed once, works forever."

## If you're reading this because you want to distribute this more broadly

Don't, with this pipeline. A legally sound music app needs:
- a licensed metadata/catalog API (Spotify's official Web API under
  its actual terms, MusicBrainz, or a licensed content provider), and
- a licensed audio source (a proper streaming license, royalty-free
  catalog, or files the user legally owns/has rights to)

Those are fundamentally different projects from this one. This
repository is a learning exercise in building the surrounding
architecture — recommendation engines, Android/Python interop, Media3
playback, onboarding flows — not a template for a distributable
product.
