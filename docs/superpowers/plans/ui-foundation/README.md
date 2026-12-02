# Stage 1: UI foundation (done 2026-12-02, committed on `geni` as 82b4d15, no PR)

Code: `app/src/geni/java/app/familygem/geni/ui/` (`ScreenHost.kt`, `theme/`, `components/`), tests in `app/src/test/java/app/familygem/geni/ui/`,
reference images in `app/src/test/screenshots/`, token table in [tokens.md](tokens.md), CI in `.github/workflows/screenshots.yml`.

Home, People, Profile and Account were built before this stage and each carries its own palette (`HomeColors`, `PeopleColors`, `ProfileColors`).
`TreekinTheme` takes their shipped values, so adopting it later changes nothing visible. Moving those screens onto it is the next step; this stage moved none.

## What exists

- `TreekinTheme(dark, wallpaperColors, reducedMotion)`, `TreekinTheme.colors/typography/spacing/shapes/motion`, Material 3 scheme from the same tokens.
  `TreekinPreferredTheme` reads the stored appearance: `geni_light` Light, `geni_dark` Dark, `original` System, missing or unknown Light.
  `GeniSettings.wallpaperColors` (default off) enables Android 12+ wallpaper colors; the switch is in Account under Appearance (Android 12+ only); fixtures force brand colors.
  All new screens follow it (Home, People, Profile with its hero, Sign in, Account, Sync list, Conflict) from one palette, `TreekinPalette.current` (see [tokens.md](tokens.md#wallpaper-colors)); Compose screens recompose in place, View screens are rebuilt when they come back, Account repaints itself on the toggle and keeps its scroll. The upstream toolbar, status bar and Tree keep the brand colors.
  Checked on the emulator (API 36), light and dark: every screen above with the option on and off.
- `ScreenHost.setContent` (lifecycle disposal, background behind the inset padding, optional theme) and `ScreenHost.insets` (system bars once, keyboard flag). People uses it with `themed = false`.
- Components: `PersonRow`, `PersonRowsCard`, `PersonCard`, `FactRow`, `FactDivider`, `SectionHeader`, `PhotoTile`, `SyncBadge`, `EmptyState`, `Portrait`.
- Tests: Roborazzi + Robolectric (SDK 35, 390 dp x 320 dpi): component gallery, a People fixture of the shared components and the production `PeopleScreen` inside `ScreenHost` with fixture people, each in light, dark, 200% text and RTL (12 images; the 200% gallery has a taller canvas so its empty and loading states are in the image);
  semantics tests (row tap, disabled row, read-only fact, 48 dp header action); theme-mode mapping; WCAG contrast of every pair the components use (all pass 4.5:1, outline 3:1).

## Review fixes (2026-12-02)

- System mode: `TreekinThemeMode` is now the one reading of the stored value for both layers: `GeniAppearance` takes the AppCompat night mode (`nightMode`) and the palette overlay from it, so `original` follows the device in Views and in Compose. Choosing Light or Dark replaces a stored `original`.
- Wallpaper colors: one palette for components, Material widgets and Views (`TreekinPalette.wallpaper`; Material's scheme is built from the Treekin roles).
- The production People screen is captured, not only a fixture; this showed two real defects, listed under "Found by the new captures".

## Found by the new captures

- RTL: dates in a People row read "?1972 – 1905" (the range is not isolated from the surrounding direction). Fixed in the polish pass.
- 200% text: the bottom bar labels "Account" and "People" touch or clip at 390 dp. Fixed in the polish pass.

## Next

1. ~~Move Home, People, Profile and Account onto the theme~~ done (commits 1c20ecb People, 0849fb9 Home, 4998afc Profile, 4323d95 Account). Their own rows, headers and text sizes were replaced in 1d (below).
2. ~~Polish pass~~ done (see "Polish pass (stage 1b)").
3. ~~Tokens: get the table in [tokens.md](tokens.md) approved, then freeze it~~ done 2026-12-02: approved as used, frozen, checked against the code by `TreekinPaletteFrozenTest` and `TreekinTokensFrozenTest`.

## Polish pass (stage 1b, 2026-12-02)

Commits 8b1af85 initials, a03db6f RTL dates, a2ea90c 200% text, then the 12 goldens re-recorded.
- RTL dates: `PeopleEntries.details` writes a row's second line with bidi isolates: the range and a lone year are left-to-right isolates, the "born"/"died" label and the place first-strong isolates. "1905 – 1972?" reads in that order in an Arabic row, "?" on 1972; an Arabic place keeps its own direction. The shared People fixture writes its rows through the same function; both People fixtures have an Arabic place (حيفا). Left-to-right rows draw the same pixels as before.
- 200% text: the bottom bar switches, only when a label does not fit a quarter of the width, to tabs that share the width in proportion to their labels (whole tab is the target, pill and bold kept, the bar grows, a label with no room wraps). At normal size the Material bar is unchanged. Rows (shared and production) let the name and details take every line at large text. `PersonCardRow` stacks the cards full width when a word of a name (split at spaces and after hyphens) is wider than a card's text column.
- Initials: Home, People, Profile and (since the review) Account call `initialsOf`. A mixed-script name takes both letters from the script of its first usable word ("Yosef יוסף Al-Qasim القاسم" gives "YA"); scripts by Unicode block (Latin blocks count as one) because `Character.UnicodeScript` needs API 24. No usable initial: silhouette everywhere (Home, People and Profile showed "?"). `InitialsTest` covers mixed-script, single-script RTL, one word, blank and non-BMP letters.
- Review follow-ups: the Profile family section uses `PersonCardRow` too (three slots; stacks at 200% when a word of a name or role would break, unchanged at normal size on the emulator); `initialsOf` lives in `:geni` (`app.familygem.geni.ui`), so the Account portrait follows the same rule; the 200% production golden scrolls to the mixed-script row, so the long name, the Arabic place and the silhouette are in it.
- Why each golden changed: listed in the goldens commit message. Only the mixed-script portrait changed in the normal-size gallery; the normal-size People rows 1 to 4 are pixel-identical to the previous goldens, so the fidelity overlay below still holds.
- Emulator (API 36, 390 dp): Home and Profile at font scale 1.0 and 2.0. Home's bar fits "Account" whole at 2.0 and is unchanged at 1.0; Profile portraits unchanged.

Residual differences:
- The Arabic place line in a production row is about 3.5 dp taller than a Latin one (the Arabic fallback font has taller line metrics), so that row is taller than its neighbours. Fixture rows use the token line height and do not grow.
- At 200% the large-text bar is 92 dp tall (Material's is 80 dp).
- A hyphenated compound wider than any card ("Hohenzollern-Sigmaringen-Wolkonskaya" at 200%) still breaks inside, even stacked. Robolectric also does not break after a hyphen (it breaks at "Sigmaring|en"); a device may break at the hyphen. Not checked on a device.
- Sync badges: Conflict, Failed and Synced keep their icon (on purpose); text sits up to 2 dp off the artboard.
- Dark shared components against the dark Profile artboard (the only dark artboard render at hand, Chromium 2x): background, card surface, portrait tiles, primary and warning containers match the token table (within 7/255, as documented in [tokens.md](tokens.md)). Two roles differ: the fact container is `#232B25` (artboard `#1D211D`, the card color) and the fact divider `#3B443C` (artboard `#2E332D`). Kept at the token approval (2026-12-02): the container stays distinct from the card behind it. The dark Home artboard was not compared (no render at hand).

## Screens on the shared components (stage 1d, 2026-12-02)

Commits 766eec0 `SectionHeader` icon action and note, `MainPhoto`; f43c53b People; a232831 Home; 8741af3 Profile; 2d1adb4 `LegacyTextDefaults` removed.
- People: the shared `PersonRow` (sort value as trailing note, `SyncBadge` for Waiting, Conflict, Failed, `MainPhoto`) on the per-row card slices, long-press menu kept; title, search, chips and messages from `TreekinTypography`.
- Home: "Coming up" and "Recent changes" are `SectionHeader`s (the sync link is the action with its icon); recent changes are `PersonRow`s on a `PersonRowsCard`; header, banner and upcoming cards from the type scale; portrait tiles in the shared portrait colors (the amber tile of the first card stays).
- Profile: every section starts with a `SectionHeader` ("See all", or the "Edit on Geni" note); Life and On Geni are `FactRow`s (new `strong` option for Life) with `FactDivider`s; hero, buttons, chips, family cards and the More sheet from the type scale; the host gives the text color as the content color.
- Visible differences, all intended: rows 72 dp; the Conflict badge has its icon; search text 16 sp (was 17); sections 24 dp apart; Profile hero name 34 sp (was 26); the age on an upcoming card 22 sp (was 28) so a two-line date still fits; fact values 16 sp and dividers in the outline color; the Arabic place line no longer makes its row taller; "See all" now centred on its title (gallery goldens).
- Checked on the emulator (API 36, 390 dp): Home at font scale 1.0 and 2.0, Home, People and Profile in light and dark, the Profile More sheet. People goldens re-recorded and reviewed (light, dark, RTL, 200%).
- Review follow-ups: Home's recent changes show whole names and events (`PersonRow` takes a `lines` limit, 2 by default); `SectionHeader` puts its action under the title when both do not fit (Home's sync status at large text); wallpaper colors follow live (`rememberWallpaperColors`), so changing them restarts no screen.
- Left as before: at 2.0 the fixed-size upcoming cards on Home cut off the age; Profile keeps its own hero, buttons, chip colors and family tiles (`ProfileColors`).

## Checked

- Unchanged tree: `:app:verifyRoborazziDebug` passes. A light `primaryContainer` changed to `#A9EDB5`: 6 screenshot tests fail and write `app/build/outputs/roborazzi/*_compare.png`. Reverted: passes again.
- People before/after the host change, light and dark, emulator at 390 dp: pixel-identical except the status bar clock.
  (First attempt differed: the FAB corner changed because the Treekin shapes leaked into People's nested theme; fixed with `themed = false` and Material-like `large = 16 dp`.)
- Back on a hosted screen (People): the predictive gesture shows People sliding with Home behind, a cancelled gesture stays on People, the Back key goes to Home. `MainActivity` still owns Back.
- Gradle: `:app:assembleDebug :app:testDebugUnitTest :geni:testDebugUnitTest :app:verifyRoborazziDebug` pass.

## Design fidelity (People rows, [overlay](fidelity/people_rows_overlay.png), [side by side](fidelity/people_rows_reference_vs_android.png))

Reference: People artboard rendered by headless Chromium at 2x. Android: the golden at 780 px. The evidence PNGs are not tracked in Git (rule: first version of a screen).
Matched: 72 dp row pitch, 48 dp portrait at x = 36 px, text column at x = 96 dp, card geometry, name 16/650, details 14, "Waiting" quiet style, title 34/750 with -0.5 letter spacing.
Differences left (all visible in the overlay):
- Conflict, Failed and Synced badges carry an icon; the artboard's Conflict has text only. Kept: the review requires icon plus text, not color alone.
- Initials: first and last word ("MP"); the artboard shows the first two ("MA"). The shipped People screen uses first and last.
- Text sits up to 4 px (2 dp) off the artboard vertically: Chromium and Compose place a line box differently at the same line height.
- Mixed-script name "Yosef יוסף Al-Qasim القاسم": initials were "Y" plus an Arabic alef; "YA" since the polish pass.
- A row name wraps to two lines and then ends with an ellipsis at normal size (as shipped); at large text it takes every line since the polish pass. Person cards wrap without a limit.
- Stage 0 draft values (radii 8/16, row 16/12 padding, 32/24 type) were not used; see [tokens.md](tokens.md).

## Not verified

- Font fallback and system insets on API 24-25 (only an API 36 emulator exists here) and Arabic/Hebrew glyphs on a device: Robolectric draws them with its own fonts, so CI renders could differ from a device.
- RTL and landscape on a device, wallpaper colors on a phone (emulator only), reduced motion on a device (the theme reads `ANIMATOR_DURATION_SCALE`; tests force it).
- Dark Home artboard comparison for the shared components (the dark Profile artboard is compared above).
- RTL and Arabic place on a device; the large-text bar and stacked cards on a device (hyphen breaks).
