# Stage 1: UI foundation (done 2026-12-02, committed on `geni` as 82b4d15, no PR)

Code: `app/src/geni/java/app/familygem/geni/ui/` (`ScreenHost.kt`, `theme/`, `components/`), tests in `app/src/test/java/app/familygem/geni/ui/`,
reference images in `app/src/test/screenshots/`, token table in [tokens.md](tokens.md), CI in `.github/workflows/screenshots.yml`.

Home, People, Profile and Account were built before this stage and each carries its own palette (`HomeColors`, `PeopleColors`, `ProfileColors`).
`TreekinTheme` takes their shipped values, so adopting it later changes nothing visible. Moving those screens onto it is the next step; this stage moved none.

## What exists

- `TreekinTheme(dark, wallpaperColors, reducedMotion)`, `TreekinTheme.colors/typography/spacing/shapes/motion`, Material 3 scheme from the same tokens.
  `TreekinPreferredTheme` reads the stored appearance: `geni_light` Light, `geni_dark` Dark, `original` System, missing or unknown Light.
  `GeniSettings.wallpaperColors` (default off, no UI yet) enables Android 12+ wallpaper colors; fixtures force brand colors.
- `ScreenHost.setContent` (lifecycle disposal, background behind the inset padding, optional theme) and `ScreenHost.insets` (system bars once, keyboard flag). People uses it with `themed = false`.
- Components: `PersonRow`, `PersonRowsCard`, `PersonCard`, `FactRow`, `FactDivider`, `SectionHeader`, `PhotoTile`, `SyncBadge`, `EmptyState`, `Portrait`.
- Tests: Roborazzi + Robolectric (SDK 35, 390 dp x 320 dpi): component gallery, a People fixture of the shared components and the production `PeopleScreen` inside `ScreenHost` with fixture people, each in light, dark, 200% text and RTL (12 images; the 200% gallery has a taller canvas so its empty and loading states are in the image);
  semantics tests (row tap, disabled row, read-only fact, 48 dp header action); theme-mode mapping; WCAG contrast of every pair the components use (all pass 4.5:1, outline 3:1).

## Review fixes (2026-12-02)

- System mode: `TreekinThemeMode` is now the one reading of the stored value for both layers: `GeniAppearance` takes the AppCompat night mode (`nightMode`) and the palette overlay from it, so `original` follows the device in Views and in Compose. Choosing Light or Dark replaces a stored `original`.
- Wallpaper colors: `TreekinColors.fromScheme` derives the shared roles from the dynamic scheme, so components and Material widgets share one palette.
- The production People screen is captured, not only a fixture; this showed two real defects, listed under "Found by the new captures".

## Found by the new captures (not fixed here)

- RTL: dates in a People row read "?1972 – 1905" (the range is not isolated from the surrounding direction).
- 200% text: the bottom bar labels "Account" and "People" touch or clip at 390 dp.

## Next

1. ~~Move Home, People, Profile and Account onto the theme~~ done (commits 1c20ecb People, 0849fb9 Home, 4998afc Profile, 4323d95 Account). They still size texts one by one (`LegacyTextDefaults`) and draw their own rows; replacing those with `PersonRow`, `SectionHeader` and the type scale belongs to the polish pass, because it changes pixels.
2. Polish pass: fix the issues below, re-record the goldens, review, commit.
3. Tokens: get the table in [tokens.md](tokens.md) approved, then freeze it.

## Known visual issues, left for the polish pass

The goldens record these as they are; fix them together, then re-record (`:app:recordRoborazziDebug`), review the images and commit.
- RTL: People date ranges are not isolated ("?1972 – 1905").
- 200% text: bottom bar labels touch or clip; person cards break long names in the middle of a word; a row name ends with an ellipsis after two lines.
- Mixed-script names: initials take the first and last letter across scripts ("Y" plus an Arabic alef).
- Sync badges: Conflict, Failed and Synced have an icon the artboard lacks (kept on purpose); text sits up to 2 dp off the artboard.
- Dark shared components are not compared with the dark artboards.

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
- Mixed-script name "Yosef יוסף Al-Qasim القاسم": initials show the first and last letter ("Y" and an Arabic alef that renders like "!"). Left as is.
- A row name wraps to two lines and then ends with an ellipsis (as shipped). Person cards wrap without a limit.
- Stage 0 draft values (radii 8/16, row 16/12 padding, 32/24 type) were not used; see [tokens.md](tokens.md).

## Not verified

- Font fallback and system insets on API 24-25 (only an API 36 emulator exists here) and Arabic/Hebrew glyphs on a device: Robolectric draws them with its own fonts, so CI renders could differ from a device.
- RTL and landscape on a device, wallpaper colors (no UI, no test), reduced motion on a device (the theme reads `ANIMATOR_DURATION_SCALE`; tests force it).
- Dark artboard comparison for the shared components; the dark goldens are checked only against the token values.
