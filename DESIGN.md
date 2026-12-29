# Gallo design: "Evening"

Replaces the earlier "Night Watch" look (petrol, champagne, Young Serif, retro-TV logo, cartoon rooster) in
December 2026. Direction: the familiar layout of the large streaming apps (Netflix, Apple TV app), on a warm dark
ground instead of black, with the rooster kept as the brand's only ornament.

## Principles

- Getting to watch beats showing off: the first thing on Home is what you were last watching, one press away.
- Calm and trustworthy: one typeface, few colours, no decoration that is not content.
- Readable from the couch on a 960×540 dp screen, operated with a remote (D-pad).

## Colour (`ui/Theme.kt`, `Palette`)

| Role | Value | Use |
|---|---|---|
| Ground | `#121722` | Every screen; artwork fades into it |
| Rail | `#0C1018` | Expanded side menu |
| Surface / focused surface | `#212A3B` / `#2C3649` | Cards, fields, active chip |
| Text / soft / muted | `#F4F1EA` / `#D8D5CE` / `#A9B0BD` | All at least 8:1 on the ground |
| Focus | `#F4F1EA` | 3 dp ring on cards and fields; filled surface on buttons, chips and menu items |
| Gold | `#E8C48A` | Progress, watched episodes, stars, the beak in the logo |
| Live | `#C8392B` | Only the LIVE label, as a surface |
| Comb | `#E04A3A` | Only the comb and wattle in the logo |
| Favorite | `#F4F1EA` | The heart is warm white, so red keeps meaning LIVE |
| Online | `#8FD1A6` | Only the small status dot for a connected account |
| Error | `#F08C7A` | Short error messages, such as a wrong PIN |

## Type

Figtree (OFL), self-hosted in `res/font`: display and headline ExtraBold/Bold with slight negative tracking,
titles SemiBold, body Regular. No second face.

## Logo

The word "Gallo" in Figtree ExtraBold; the o is the rooster's head with a red comb (five rounded points, the
highest in the middle), a red wattle and a two-tone gold beak. The mark is that o alone (menu, app icon, loading
screen). The app icon is the mark in navy on a warm white circle, with the o in the middle and the beak reaching out. All are generated from the font by `tools/logo/make.py`; the TV
banner (`drawable-nodpi/banner.png`) is the wordmark on the ground.

## Components

- **Home**: full-bleed artwork top right (TMDB backdrop first), faded into the ground to the left and bottom;
  title, one line of facts, two lines of description, then the buttons. Below it rows: Continue watching,
  Channels, New series, New movies. Without anything watched yet, the newest movie with Play and More info.
- **Side rail**: icons only on the ground; on focus it widens over the content as a dark panel with labels.
- **Cards**: 12 dp corners, focus = warm white ring and 5% scale. Progress as an inset rounded bar over a shade.
- **Buttons**: pills; primary warm white, secondary light surface; focus = warm white and 8% larger.
- **Versions**: a film or series on offer in several languages is one card in search, with "4 languages" top
  left on the poster; its detail screen has a chip per language after the buttons ("NL", "EN", "FR"), the app's
  language first. Several copies in one language count as one choice (`data/Versions.kt`).
- **Live TV**: the channel that is on fills the tab; the channel list lies on the left over a shade, with
  what's on now and the time bar per channel, and the channel with its programme in the bottom right corner.
  Left opens the categories in two columns: Favourites, Recent, All and countries first, then the
  categories of that country ("NL | Sport" becomes Netherlands › Sport, see `data/LiveGroups.kt`).
- **Loading**: the mark above a thin gold bar; it nods once when everything is in.

## Checking

`./gradlew testDebugUnitTest --tests '*DesignShotsTest*' -Pshots=<dir>` saves screenshots of the main screens
in demo mode at 1920×1080, with locally drawn artwork (no network needed).
