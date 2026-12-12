"""
Ferrous — artist image fallback.

When SpotifyScraper returns no image for an artist (sparse profile,
scrape miss, or a regional catalog gap), the onboarding grid still
needs *something* to show. Rather than skipping the artist entirely
(which would make the genre picker feel thin) or showing a broken
image, we generate a deterministic, good-looking monogram avatar —
same idea as Slack/Discord's default avatars.

Deterministic means: the same artist always gets the same color,
so it doesn't flicker between a different placeholder on every
onboarding run.
"""

from __future__ import annotations

import hashlib

# A small, curated palette consistent with the app's dark/orange brand
# identity rather than fully random hues — keeps placeholders feeling
# "designed" rather than arbitrary.
_PALETTE: list[str] = [
    "#C25E0D",  # brand orange
    "#1F2937",  # slate
    "#7C2D12",  # burnt sienna
    "#374151",  # charcoal
    "#92400E",  # amber-brown
    "#111827",  # near-black
]


def _color_for(seed_text: str) -> str:
    digest = hashlib.sha256(seed_text.encode("utf-8")).hexdigest()
    index = int(digest[:8], 16) % len(_PALETTE)
    return _PALETTE[index]


def monogram_data_uri(artist_name: str) -> str:
    """
    Returns a small inline SVG as a data: URI — no network round-trip
    needed, renders instantly in the Kotlin image-loading layer (Coil
    and Glide both support data: URIs directly).
    """
    import base64

    initial = (artist_name.strip()[:1] or "?").upper()
    color = _color_for(artist_name)
    svg = (
        f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 200 200">'
        f'<rect width="200" height="200" fill="{color}"/>'
        f'<text x="100" y="128" font-family="Geist, sans-serif" font-size="96" '
        f'font-weight="600" fill="#F3F3EF" text-anchor="middle">{initial}</text>'
        f'</svg>'
    )
    encoded = base64.b64encode(svg.encode("utf-8")).decode("ascii")
    return f"data:image/svg+xml;base64,{encoded}"


def best_artist_image(scraped_image_url: str | None, artist_name: str) -> str:
    """Single entry point used by the bridge: real image if we have one, else a monogram."""
    if scraped_image_url:
        return scraped_image_url
    return monogram_data_uri(artist_name)
