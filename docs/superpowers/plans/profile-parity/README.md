# Profile card ("Profile (all data)" and "Profile, dark") vs Android

Reference: artboards at 390 CSS px, rendered by headless Chromium at 2x after the fonts loaded (light 390 x 1560, dark 390 x 1100).
Android: Pixel 8 emulator forced to 780 px wide at 320 dpi (390 dp), fixture `ProfileFixtureTool` (Anna Petrovna Orlova; `-e profileHold 40 -e profileMode dark|local|long|bare`).
Checked on the emulator: light, dark, the More actions sheet, "See all" and Back to the card, Edit, the Relative menu, font scale 1.6, a very long name, a person that is not on Geni.
Screenshots are not kept in the repo.

Matched (values read from the artboards' computed styles): 248 dp green hero (grows with its content and under the status bar), 40 dp lower corners,
96 dp portrait tile (radius 32), 26 sp name (line 1.15), 16 dp gutters, 18 dp between sections, 28 dp cards, 24 dp family cards with 52 dp avatars,
18 dp 4-column media tiles, 48 dp Edit/Relative pills, 32 dp chips, 92 dp label column with 12 dp row padding and 1 dp dividers, 44 dp hero buttons,
the More sheet (32 dp top corners, 36 x 4 handle, 64 dp rows with a hint, 56 dp rows without, red Delete).

Data and behaviour:
- Hero: title (`_GENI_NAME_TITLE`), name, the second name when there is one, birth and death years ("about" for an inexact date, "before"/"after" for open ends).
  The portrait is the main media (initials while there is none or its file is missing).
- Chips: Synced / Waiting / Failed / Conflict from the stored upload jobs (only for a person linked to Geni), Private/Public only when Geni told, "Managed by you" for the account's own profile or a snapshot that lists the account among its managers.
- Life: birth, baptism (or christening), death with cause, burial, residence, every occupation; qualifiers and ranges keep their words, places use the structured Geni place. No "See all" and no way to the old Events page: person-level notes, sources and events beyond these are not reachable from the card. Without facts the card says so and points to Edit.
- About comes from the Geni about text; Family previews partners, then children, parents and siblings, three at most; Photos and documents shows three tiles and a real "+N" counter; On Geni shows only what the stored snapshot holds.
- More actions is built from the activity's own menu (diagram, families, make root, delete with its local or Geni choice) and `GeniGlue.profileActions` (photos, documents, videos, merge, keep offline), plus Open on Geni; Follow and Projects are not offered.
- A launch with `Extra.PAGE` (a tap on a relative in the Relatives page) shows the old pages without the card.

Intentional differences:
- Font: Roboto Flex, bundled as a variable font (opsz stays at its default 14, the browser would set it to the text size). Before Android 8 the system font is used.
- Status bar and navigation bar are real; the hero extends under the status bar.
- Real data: the fixture's birth is a range, so the hero says "about 1938 – before 1990" where the artboard says "about 1938 – 1990"; Managers shows a count, not names (the snapshot holds profile references).
- Role under a relative: "Daughter – Adopted" (the app's localized role and lineage) instead of "Adopted daughter".
- Private has the lock in both themes (the dark artboard has none).
- Photo tiles show the media (a missing file leaves the tile color); documents show the app's generated icon, not the design's glyph.
- Not verified on a device: RTL (the emulator's force-RTL has no effect here), landscape insets.

## Relatives screen ("See all" of Family)

No artboard: it is built from the Family card's parts (header, 28 dp cards, `PersonRow` with the lineage chip, primary pill) and the Profile card's palette.
- `RelativesOverviewModel` groups relatives as the old `RelativesFragment` did: each family the person comes from (parents, then siblings; title Origin, Adoptive or
  Foster family), the other families of each parent (half-siblings; Paternal or Maternal family), then the own families (partner, then children). Empty and repeated
  families are left out. Rows read "Role · years".
- `RelativesOverviewScreen` is a second Compose view over the card (`ProfileOverviewHost.RelativesActor`); Back closes it and the card is where it was.
- No change in upstream code: the old Relatives page stays selected underneath, and a long press on a row or a family title shows the context menu of the matching old
  view, so unlink, move, lineage, delete (with the Geni checks) are still upstream's code. A tap on a relative opens its Profile card; a tap on a family title opens `FamilyActivity`.
- Goldens `app/src/test/screenshots/relatives_*.png` (light, dark, large text, RTL). Not checked on a device: the context menus, Back, RTL.
- Without Expert mode the old page has no family titles, so a long press on a title does nothing there.


## Photos and documents screen ("See all" of Photos and documents)

No artboard: the Relatives screen's header and pill with a two-column grid of 18 dp tiles.
- `MediaOverviewModel` lists the media as the old `MediaFragment` did (the person's own and those of its events, names and citations); a shared media shows how many records use it, counted in one walk of the tree.
- `MediaOverviewScreen` is a lazy grid in a third Compose view over the card (`ProfileOverviewHost.MediaActor`). A tap opens the media; a long press shows the old tile's context menu (primary, move, make shared, unlink, delete, Geni photo details); "Add a photo or document" opens the file chooser at once and adds a simple media of the person, as the old "New media"; new shared media and linking a shared one are not offered.
- On Geni: for a person of a Geni tree, opening the screen lists the person's photos, documents and videos on Geni (three calls) and shows what is not on the device as greyed tiles under the person's own; a tap downloads one and it becomes a regular tile. This replaces the "Geni photos", "Geni documents" and "Geni videos" lists of the More sheet; their "Download all" and the upload of a document or a video to Geni are no longer reachable.
- Checked on a device only without media (empty state, add menu, Back) and with Geni signed out (the On Geni failure line); the tiles, their menus, a Geni download and RTL are not. Golden `media-geni_*.png` (light, dark).

## Media card (a photo or document opened from the gallery or the card)

No artboard: the Family card's header and cards. `MediaCardHost` covers `MediaActivity` (one GENI-HOOK at the end of `format`).
- A large preview (tap: the old image's tap, full screen or the file chooser), Primary and file type chips, the file name, notes, "Belongs to" (a simple media's record) or "Used by" (a shared media's records).
- Actions: the old options menu (choose file, media folders, delete) and the Geni actions of the Media page (edit details, set as main, tag); a Geni media's delete asks `GeniGlue.handleDeleteMedia` first.
- No "All details": the old fields (title, type, notes, sources) are not reachable from the card. "Make media" and "Make shared media" are not offered.
