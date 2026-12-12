"""
Ferrous — onboarding genre seed sources.

Per the product decision: onboarding genres are a curated core list
(stable, always shown), but the ARTISTS shown per genre are fetched
dynamically through the scraper rather than hardcoded — so the actual
faces/names on screen stay fresh without needing an app update.

The mechanism: each genre maps to a well-known public Spotify playlist
that's genre-representative (editorial "This Is ___" style playlists
work well for this). We scrape that playlist's tracklist and surface
the distinct artists found in it. This is a pragmatic stand-in for a
real "top artists by genre" endpoint, which SpotifyScraper's public-data
surface doesn't expose directly.

Replace these playlist IDs with ones you've verified still resolve —
Spotify occasionally retires/renames editorial playlists, so this list
is meant to be the single place to update when that happens.
"""

from __future__ import annotations

# Curated core genre list shown in onboarding, in display order.
ONBOARDING_GENRES: list[str] = [
    "Pop",
    "Hip-Hop",
    "R&B",
    "Rock",
    "Indie",
    "Electronic",
    "Dance",
    "K-Pop",
    "Lo-Fi",
    "Jazz",
    "Classical",
    "Country",
    "Latin",
    "Metal",
    "Folk & Acoustic",
    "Bollywood",
]

# genre display name -> a Spotify playlist id whose tracklist is
# representative of that genre. These are placeholders using Spotify's
# well-known editorial playlist slugs; verify/update periodically.
GENRE_SEED_PLAYLISTS: dict[str, str] = {
    "Pop": "37i9dQZF1DXcBWIGoYBM5M",          # Today's Top Hits
    "Hip-Hop": "37i9dQZF1DX0XUsuxWHRQd",       # RapCaviar
    "R&B": "37i9dQZF1DX4SBhb3fqCJd",           # Are & Be
    "Rock": "37i9dQZF1DXcF6B6QPhFDv",          # Rock This
    "Indie": "37i9dQZF1DX2Nc3B70tvx0",         # Indie Pop
    "Electronic": "37i9dQZF1DX4dyzvuaRJ0n",    # mint
    "Dance": "37i9dQZF1DXaXB8fQg7xif",         # Dance Party
    "K-Pop": "37i9dQZF1DX9tPFwDMOaN1",         # K-Pop Daebak
    "Lo-Fi": "37i9dQZF1DWWQRwui0ExPn",         # Lofi Beats
    "Jazz": "37i9dQZF1DXbITWG1ZJKYt",          # Jazz Vibes
    "Classical": "37i9dQZF1DWWEJlAGA9gs0",     # Classical Essentials
    "Country": "37i9dQZF1DX1lVhptIYRda",       # Hot Country
    "Latin": "37i9dQZF1DX10zKzsJ2jva",         # Viva Latino
    "Metal": "37i9dQZF1DWWOaP4H0w5b0",         # Kickass Metal
    "Folk & Acoustic": "37i9dQZF1DX504r1DvyvxG",  # Fresh Folk
    "Bollywood": "37i9dQZF1DX0XUfTFmNBRM",     # Bollywood Butter
}
