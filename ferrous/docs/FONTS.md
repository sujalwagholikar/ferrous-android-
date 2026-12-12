# Fonts — Geist, Fraunces, Instrument Serif

Font binaries (`.ttf`) are not included in this repository — they're
large binary files better fetched fresh from their source than
committed and potentially going stale. This file is the single
source of truth for exactly which files to download and where they go.

## Required files

Place these exact filenames in `app/src/main/res/font/`:

| File                              | Weight    | Source                                                      |
|------------------------------------|-----------|--------------------------------------------------------------|
| `geist_regular.ttf`                | Regular   | https://vercel.com/font (Geist, open source, OFL)            |
| `geist_medium.ttf`                 | Medium    | same                                                           |
| `geist_semibold.ttf`               | SemiBold  | same                                                           |
| `geist_bold.ttf`                   | Bold      | same                                                           |
| `fraunces_regular.ttf`             | Regular   | https://fonts.google.com/specimen/Fraunces                    |
| `fraunces_medium.ttf`              | Medium    | same                                                            |
| `fraunces_semibold.ttf`            | SemiBold  | same                                                            |
| `instrument_serif_regular.ttf`     | Regular   | https://fonts.google.com/specimen/Instrument+Serif             |

## Fastest path: Google Fonts for all three

Geist is also mirrored on Google Fonts, so you can get every file from
one place:

1. https://fonts.google.com/specimen/Geist → download family
2. https://fonts.google.com/specimen/Fraunces → download family
   (Fraunces ships as a variable font; use a font-tool like
   `fonttools varLib.instancer` to produce static Regular/Medium/SemiBold
   instances, since Android's `Font()` API in `Type.kt` references
   static weights — or swap `Type.kt` to use a single variable font
   with `FontVariation.Settings(FontVariation.weight(500))` per style
   if you'd rather keep the variable font as-is)
3. https://fonts.google.com/specimen/Instrument+Serif → download family

Rename the downloaded files to match the table above exactly — Android's
font resource system matches by filename referenced in code
(`R.font.geist_regular` etc., see `ui/theme/Type.kt`).

## Why Android resource fonts, not downloadable fonts

Android supports "downloadable fonts" (fetched from Google Play
Services at runtime) as an alternative to bundling `.ttf` files. This
project bundles them instead, because:
- this app is sideloaded (not installed via Play Store), and
  downloadable fonts depend on Google Play Services being present
  and configured — not guaranteed on every device this might run on
- bundled fonts render identically offline, which matters for a
  resolver pipeline (`resolver.py`) that's already fragile; fonts
  failing to load shouldn't be one more point of failure
