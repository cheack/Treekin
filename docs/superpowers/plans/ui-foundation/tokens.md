# Treekin design tokens (approved and frozen 2026-12-02)

Source of truth in code: `geni/.../ui/TreekinPalette.kt` (colors as ARGB ints, read by the View screens in `:geni` and by `TreekinColors` in `:app`)
and `app/src/geni/java/app/familygem/geni/ui/theme/` (`TreekinTokens.kt` spacing, shapes and motion, `TreekinTypography.kt`).
Measured on 2026-12-02 from the nested artboards of `treekin-app-screens-review.html` and `treekin-core-screens-review.html`
(hex counts across all boards) and compared with the shipped Home, People and Profile screens and the
[Stage 0 draft](../2026-11-29-treekin-stage-0-review.md).

**Frozen.** The owner approved the values as used (artboard and shipped values, not the Stage 0 draft) on 2026-12-02.
The tables below are checked against the code by `TreekinPaletteFrozenTest` (`:geni`) and `TreekinTokensFrozenTest` (`:app`): a value changed
in only one place fails the build. To change a token: get a new approval, change the table and the code together, re-record the
screenshot goldens and review them.

## Colors

| Role | Light | Dark |
| --- | --- | --- |
| `background` | `#F6F8F3` | `#101410` |
| `onBackground` | `#191D19` | `#E1E4DD` |
| `surface` | `#FFFFFF` | `#1A211C` |
| `onSurfaceVariant` | `#414941` | `#C1C9BE` |
| `container` | `#E8EEE4` | `#232B25` |
| `primary` | `#2E6A3F` | `#9CDDAA` |
| `onPrimary` | `#FFFFFF` | `#00391B` |
| `primaryContainer` | `#B7F0C0` | `#14522C` |
| `onPrimaryContainer` | `#002110` | `#B7F0C0` |
| `warningContainer` | `#FFDDB0` | `#5A3A00` |
| `onWarningContainer` | `#2A1800` | `#FFDDB0` |
| `error` | `#BA1A1A` | `#FFB4AB` |
| `onError` | `#FFFFFF` | `#690005` |
| `errorContainer` | `#FFDAD6` | `#5C2B2E` |
| `onErrorContainer` | `#410002` | `#FFDAD6` |
| `outline` | `#C9D2C6` | `#3B443C` |
| `outlineStrong` | `#727970` | `#8B998C` |
| `navigation` | `#E8EEE4` | `#1D211D` |
| `portrait1` | `#DCE5F5` | `#26364D` |
| `portrait2` | `#C9D8BE` | `#2F3B31` |
| `portrait3` | `#FFDDB0` | `#5A3A00` |
| `portrait4` | `#B7F0C0` | `#14522C` |
| `portraitText` | `#191D19` | `#E1E4DD` |

## Type

Bundled variable font (Roboto Flex); sizes and line heights in sp, letter spacing in sp.

| Style | Size | Line height | Weight | Letter spacing |
| --- | --- | --- | --- | --- |
| `display` | 34 | 40 | 750 | -0.5 |
| `title` | 22 | 28 | 700 | 0 |
| `section` | 18 | 24 | 700 | 0 |
| `body` | 16 | 24 | 400 | 0 |
| `bodyStrong` | 16 | 24 | 650 | 0 |
| `supporting` | 14 | 20 | 400 | 0 |
| `supportingStrong` | 14 | 20 | 600 | 0 |
| `caption` | 13 | 18 | 400 | 0 |
| `label` | 12 | 16 | 600 | 0 |

## Spacing (dp)

| Token | Value |
| --- | --- |
| `xxs` | 2 |
| `xs` | 4 |
| `s` | 8 |
| `m` | 12 |
| `m14` | 14 |
| `l` | 16 |
| `xl` | 24 |
| `xxl` | 32 |
| `screen` | 16 |
| `touchTarget` | 48 |

## Corner radii (dp)

`chip` and `portrait` are fully rounded (circle). `sheet` rounds the top corners only.

| Shape | Radius |
| --- | --- |
| `field` | 14 |
| `row` | 20 |
| `card` | 28 |
| `sheet` | 28 |
| `tile` | 12 |

## Motion (ms; 0 when the system turns animations off)

| Token | Duration |
| --- | --- |
| `state` | 150 |
| `navigation` | 250 |

## Decisions taken at approval

The Stage 0 draft was never approved; where it differed from the artboards the artboard value was kept and the draft value rejected:

| Role | Frozen (artboard / shipped) | Rejected (Stage 0 draft) | Note |
| --- | --- | --- | --- |
| Light background | `#F6F8F3` | `#F4F7F1` | Home, People, Profile, all artboards |
| Light primary | `#2E6A3F` | `#2E6B40` | 1 digit apart |
| Light on surface | `#191D19` | `#171D19` | |
| Light secondary text | `#414941` | `#414C43` | most used value on the boards (97 uses) |
| Light surface variant / container | `#E8EEE4` | `#E5ECE2` | |
| Light primary container | `#B7F0C0` (on `#002110`) | `#A9EDB5` (on `#102E19`) | |
| Light warning container | `#FFDDB0` (on `#2A1800`) | `#FFDBA9` (on `#362000`) | |
| Light outline | `#C9D2C6` (hairline), `#727970` (strong) | `#727D73` | draft outline 4.29:1 on surface is below 4.5:1 for strong outlines |
| Dark background | `#101410` | `#0E1410` | Home/People value; Profile's artboard has `#111411` |
| Dark surface / card | `#1A211C` | `#1A211C` | Profile's artboard has `#1D211D` |
| Dark primary | `#9CDDAA` | `#9CDDAA` | Profile's artboard has `#A0D6A6` |
| Dark primary container | `#14522C` | `#14522C` | Profile's artboard has `#12512A` |
| Dark warning container | `#5A3A00` | `#604100` | Profile's artboard has `#5C4100` |
| Dark fact container and divider | `#232B25` / `#3B443C` | none | the dark Profile artboard draws `#1D211D` (the card color) and `#2E332D`; kept distinct from the card behind it, and the outline meets 3:1 |
| Radii | 14 field, 20 row, 28 card/sheet, 12 tile, full chips | 8 field, 16 row, 24 card, 28 sheet | artboards use 14/20/28 (43, 31, 31 uses in core); draft 8 appears in 5 places |
| Type | the table above (34 to 12, weights 400 to 750) | 32/24/18/16/14/12; 400/500/700 | boards use 15 and 13 and weights 600/650; draft has fewer steps |
| Line height | 1.2 to 1.5 of the size (table above) | 40/32/24/24/20/16 sp | |
| Spacing | the table above | 4 dp steps, 16 margin, 12 row gap, 24 section gap | 14 appears 45 times: kept as `m14` |
| Motion | the table above | 150 ms state, 250 ms navigation | not drawn on the boards: draft value used |

The Profile card moved to the shared dark values (at most 7/255 per channel from its old ones); its hero, edit button, sheet and photo-tile colors stay Profile's own.
The Account's dark onPrimary `003919` became the shared `00391B`.

## Wallpaper colors

On Android 12 and above the user can switch on "Wallpaper colors" (Account, under Appearance). Every new screen then paints with
`TreekinPalette.wallpaper`: the roles above built from the system's tonal palettes at the brand palette's tones (primary from the first
accent, warning from the third, surfaces from the neutrals, blended between system steps; error colors stay the brand's).
`WallpaperPaletteTest` checks that every text pair stays at least 4.5:1 and the surfaces keep the brand's order. The frozen palette stays
the default and the fallback (below Android 12, or with the option off).

The rule for new screens: take every color from `TreekinPalette.current(context, dark)` (View screens) or `TreekinTheme.colors` (Compose,
through `ScreenHost`). A screen with colors of its own beyond these roles keeps them only while the palette `isBrand`, and derives them from
the roles otherwise (see `ProfileColors`, the Sync list and Conflict). A View screen implements `WallpaperPainted` so it is rebuilt when it
comes back after the option changed; Compose screens follow it live.

## Contrast

Computed with the WCAG formula in `TreekinContrastTest` for every text/background pair the theme exposes (4.5:1 body, 3:1 large and icons).
Pairs below the limit are listed in that test as known and explained; none is silently accepted.

## Keyboard focus

`TreekinTheme` gives every Compose clickable a `FocusRing` indication (Material chips and buttons included): the ripple for touch, and
while the element has keyboard focus a 3 dp `primary` ring inside its bounds with a 1 dp `background` line inside it, so the ring also
shows on a `primary` fill. Corners round up to 20 dp, half the height for pills and round buttons. `FocusRingTest` pins it.
