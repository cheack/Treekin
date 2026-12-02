# Family and Add a child ("Family", "Add a child") vs Android

Reference: the artboards "Family" (390 x 1000) and "Add a child" (390 x 1120) of [treekin-core-screens-review.html](../treekin-core-screens-review.html),
each iframe copied into its own page with its fonts inlined and rendered by headless Chromium at 2x after the fonts loaded.
Android: the production Family card (`FamilyOverviewScreen`, built by `FamilyOverviewModel` from the tree) in `FamilyScreenshotTest` (Roborazzi, 390 x 1000 dp at xhdpi)
and on the Pixel 8 emulator forced to 390 dp, fixture `ProfileFixtureTool` with `-e profileTarget family` (Nikolai Petrov and Anna Orlova, an adopted and
a foster child, Anna's parents, the marriage "after 1958, Tula"). The form of a new relative is the Edit profile screen in its new-relative layout.
Before: upstream's `FamilyActivity` rows (person cards in a list, floating button with the nested menu) and the Edit profile form with the lineage radio list.
Screenshots are not kept in the repo, except the Roborazzi goldens `app/src/test/screenshots/family_*.png`.

## Design of the code

- `app/src/geni/.../geni/family/`: `FamilyOverviewModel` (reads partners, children with their lineage, events, the parents of each partner, what can still be added),
  `FamilyOverviewScreen` (Compose, shared palette and components), `FamilyOverviewHost` (puts the card over `FamilyActivity`).
- One GENI-HOOK at the end of `FamilyActivity.format` (listed in `geni/UPSTREAM-HOOKS.md`). The old rows stay underneath: an event tap, a member's context menu
  (unlink, move, lineage) and the parents choice run the code the old screen ran; "All details" uncovers the old screen (notes, sources, media, other events, the
  floating menu and the options menu with Delete); Back brings the card again. A refresh of the activity rebuilds the card.
- `PersonRow` has a `badge` slot (the lineage chip); `MainPhoto` leaves the initials visible when the media file is missing.
- Add a child / parent / partner / sibling: the same Compose form as Edit profile, `newRelative` layout: header "Add a child" with "of Nikolai and Anna" under it and an
  Add button, Relationship (Biological, Adopted, Foster), Name (first, middle, last, "More name fields" for the rest and the languages), Sex, Life events (Birth; the
  death and burial once Deceased is on), "Invite and privacy" (email and the Public profile switch). The About card (occupation, about me) is not on the new-relative form:
  it is on Edit profile right after.

## Matched

Values read from the artboards' computed styles:

- Header: back at x 12, title 22/700 at x 64; cards at x 16, 358 wide, 28 dp corners, 14 dp apart.
- Couple card: 64 dp portraits with 22 dp corners, names 15/650 and years 13 centered under them, the rings (28 dp) between, the event button in the container color with a 20 dp
  corner, label 12 and value 16/600, the pencil in the primary color; the Divorce action with a plus.
- Children card: title 15/700 in the primary color, rows with hairlines, Adopted (warning container) and Foster (first portrait color) chips of 28 dp, the primary "Add a child" pill
  with its plus; texts and portraits start where the couple card's content starts.
- "Parents of Anna": a container card with the title 15/700 and "Pyotr Orlov and Maria Orlova · married 1934".
- Add a child: card order and titles, the segmented Relationship and Sex controls, "More name fields" with the plus, Birth row and the Deceased switch, Email (optional) with its note,
  Public profile.

## Intentional differences

- Touch targets are 48 dp where the artboard draws 40 or 44 (Divorce, the Add pill, the back button) and rows are the shared 72 dp `PersonRow` (artboard 68 + 1): the cards are 7 dp
  and 25 dp taller.
- Extra actions the artboard does not draw but the old screen had: "Marriage" (when the family has none), "Add a partner" / "Add a parent" (while there is room), "Link an existing child",
  every other family event as a row of the couple card, and "All details" at the end. The link to an existing partner or parent stays in the old screen's floating menu.
- Marriage and Divorce are offered only while the family has none (the old floating menu always offered both); a second one comes through "All details". Partners and children both open the member's context menu on long press.
- The event row says "Marriage" (the app's word, which follows the type of the relationship), not "Married".
- Real data: the dates come from the app's date writer ("about 1938 – before 1990" for a range, like the Profile hero), a living child with a birth year only reads "born 1965".
- Tapping a partner or a child opens that person's profile (the old screen asked which family to show when the person had several); the parents card does that choice.
- Initials are 34 % of the portrait size (the artboard's 20 sp in a 64 dp tile is 31 %).
- Status and navigation bars are real; the title sits under the status bar.
- Add a child: the note under Relationship is Geni's own ("It can only be changed on geni.com afterwards"); the subtitle uses given names, so a middle name comes with it
  ("of Nikolai and Anna Petrovna").

## Checked

- Unit: `FamilyOverviewModelTest` (5); screenshots `FamilyScreenshotTest` goldens light, dark, 200 % text, right to left (the back arrow mirrors).
- Instrumented: `GeniFamilyCardTest` (4: what the card lists, Add a child opens the form with the couple and saves into the family, Divorce adds the event, All details and Back);
  `GeniLineageEditorTest`, `GeniProfileEditorTest`, `GeniLocaleNamesEditorTest`, `GeniProfileDetailsTest` still pass (the language tests tap "More name fields" first).
- Emulator: Family card in light, Add a child form scrolled to the end.
- Not verified: dark and RTL on a device, TalkBack by ear, the context menu of a member (long press), a tablet layout.
