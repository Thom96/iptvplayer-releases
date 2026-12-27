# Product

<!-- impeccable:product-schema 1 -->

## Platform

android

## Users

The owner's own household and a few friends, each with their own Xtream Codes IPTV subscription. They sit on
the couch, a few metres from a 1920×1080 TV, holding a Google TV remote (D-pad, OK, Back). Jobs: pick up where
they left off, find a film or series quickly, zap through live channels, and check what is on.

## Product Purpose

Gallo is a free, private Android TV player for an Xtream Codes subscription the user already has. It exists
because the stock IPTV players are cluttered and hard to search. Success: the household reaches what it wants to
watch in a few presses and trusts the app enough to use it every evening instead of the provider's app.

## Positioning

A calm, personal player with genuinely good search (partial words, accents, provider prefixes such as "NL -",
one typo per word) across films, series and channels at once, plus TMDB details, a TV guide and profiles. It
plays the user's own subscription and provides no content itself.

## Operating Context

- Devices: Chromecast with Google TV and Google TV Streamer, 1920×1080 at density 2 (960×540 dp).
- Input: remote control only; every screen is navigated with the D-pad. Long-press OK adds a favourite.
- Viewing distance of a living room, often in the evening with dim light.
- Installed by sideloading (Downloader code 3370517); updates through "Check for updates" in the app.

## Capabilities and Constraints

- Screens: language choice, sign-in (also from a phone via QR), profiles with parental PIN, Home, Films, Series,
  Live TV with guide, catch-up, search, settings, detail screens for films and series, player with skip intro,
  next-episode countdown, live pause and rewind.
- Five interface languages (English default, German, Dutch, Spanish, French); all text lives in `i18n/`.
- Content (posters, titles, channel logos, EPG) comes from the user's provider and TMDB; quality varies and
  logos or posters may be missing.
- Technical ID `nl.iptvplayer.app` and release file `IPTVPlayer.apk` must never change.
- Built with Kotlin and Jetpack Compose for TV (`androidx.tv:tv-material`).

## Brand Commitments

- The name **Gallo** stays.
- The **rooster** stays as the brand symbol. How it is drawn, the logo, colours, typefaces and the rest of the
  visual style are open for a full redesign (confirmed by the owner, December 2026: the current logo, rooster,
  colours, type, screen layout and finishing all feel "too made-up and cheap").

## Evidence on Hand

- Demo mode (server `demo`) gives a synthetic library for screenshots.
- No real users' testimonials, ratings or usage figures exist; do not invent any.

## Product Principles

1. Getting to something to watch beats showing off: every screen earns its presses.
2. Calm and trustworthy over playful; the app is used every evening, not admired once.
3. Readable from the couch: text, focus and hierarchy must work at living-room distance.
4. The provider's messy data should look tidy without lying about it.

## Accessibility & Inclusion

- Focus must always be clearly visible from a distance; never rely on colour alone for state.
- Text contrast at least WCAG AA against its background; children and older relatives use the app.
- Parental PIN protects children's profiles.
