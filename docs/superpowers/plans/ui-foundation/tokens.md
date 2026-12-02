# Treekin design tokens (stage 1, working values)

Source of truth in code: `app/src/geni/java/app/familygem/geni/ui/theme/` (`TreekinTokens.kt`, `TreekinTheme.kt`).
Measured on 2026-12-02 from the nested artboards of `treekin-app-screens-review.html` and `treekin-core-screens-review.html`
(hex counts across all boards) and compared with the shipped Home, People and Profile screens and the
[Stage 0 draft](../2026-11-29-treekin-stage-0-review.md).

## Disagreements: artboards vs Stage 0 draft

The Stage 0 draft is marked "not approved". The shipped screens follow the artboards, so the theme takes the **artboard** value
and the draft value is listed here for review. Nothing is frozen until someone signs off.

| Role | Artboard / shipped (used) | Stage 0 draft | Note |
| --- | --- | --- | --- |
| Light background | `#F6F8F3` | `#F4F7F1` | Home, People, Profile, all artboards |
| Light primary | `#2E6A3F` | `#2E6B40` | 1 digit apart |
| Light on surface | `#191D19` | `#171D19` | |
| Light secondary text | `#414941` | `#414C43` | most used value on the boards (97 uses) |
| Light surface variant / container | `#E8EEE4` | `#E5ECE2` | |
| Light primary container | `#B7F0C0` (on `#002110`) | `#A9EDB5` (on `#102E19`) | |
| Light warning container | `#FFDDB0` (on `#2A1800`) | `#FFDBA9` (on `#362000`) | |
| Light outline | `#C9D2C6` (hairline), `#727970` (strong) | `#727D73` | draft outline 4.29:1 on surface is below 4.5:1 for strong outlines |
| Dark background | `#101410` Home/People, `#111411` Profile | `#0E1410` | screens differ among themselves; `#101410` used |
| Dark surface / card | `#1A211C` Home/People, `#1D211D` Profile | `#1A211C` | |
| Dark primary | `#9CDDAA` Home/People, `#A0D6A6` Profile | `#9CDDAA` | `#9CDDAA` used |
| Dark primary container | `#14522C` (Home/People), `#12512A` (Profile) | `#14522C` | `#14522C` used |
| Dark warning container | `#5A3A00` Home/People, `#5C4100` Profile | `#604100` | `#5A3A00` used |
| Radii | 14 field, 20 row/tile, 24, 28 card/sheet, full chips | 8 field, 16 row, 24 card, 28 sheet | artboards use 14/20/28 (43, 31, 31 uses in core); draft 8 appears in 5 places |
| Type | 34 title, 20, 18, 16 body, 15, 14, 13, 12 label; weights 400/600/650/700 | 32/24/18/16/14/12; 400/500/700 | boards use 15 and 13 and weights 600/650; draft has fewer steps |
| Line height | 1.4 text, 1.2 headings | 40/32/24/24/20/16 sp | |
| Spacing | gaps 2/4/8/12/14, padding 10/14/16 | 4 dp steps, 16 margin, 12 row gap, 24 section gap | 14 appears 45 times: kept as `m14` |
| Motion | not drawn | 150 ms state, 250 ms navigation | draft value used |

The values live in `geni/.../ui/TreekinPalette.kt` (plain ARGB ints; the View-based Account screen reads them, `TreekinColors` in `:app` is built from them). The Profile card moved to the shared dark values (at most 7/255 per channel from its old ones); its hero, edit button, sheet and photo-tile colors stay Profile's own. The Account's dark onPrimary `003919` became the shared `00391B`.

## Dark roles not on the draft

Dark navigation bar `#1D211D`, outline `#3B443C`, error `#FFB4AB`, error container text `#2A1215`/`#5C2B2E` (conflict and failure chips).

## Contrast

Computed with the WCAG formula in `TreekinContrastTest` for every text/background pair the theme exposes (4.5:1 body, 3:1 large and icons).
Pairs below the limit are listed in that test as known and explained; none is silently accepted.
