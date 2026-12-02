# Edit profile ("Edit profile (all fields)", "Edit event", "Name in another language", tablet) vs Android

Reference: the artboards of [treekin-core-screens-review.html](../treekin-core-screens-review.html) (390 CSS px) and
[treekin-app-screens-review.html](../treekin-app-screens-review.html) (tablet, 1280 x 800), each iframe copied into its own page with its
fonts inlined and rendered by headless Chromium at 2x after the fonts loaded.
Android: the production screen (`EditProfileScreen` with `EditProfileViewModel`) in `EditProfileScreenshotTest` (Roborazzi, 390 x 1820 dp
at xhdpi, the same 780 x 3640 px as the reference) and on the Pixel 8 emulator forced to 390 dp, fixture `ProfileFixtureTool` (Anna Petrovna
Orlova, now with a Russian name stored as Geni's sync stores it, a birth surname and a structured birth place with a source).
Before: the View form (`PersonEditorActivity` with `GeniProfileEditor`, commit 03a9239) on the same fixture.
Screenshots are not kept in the repo, except the Roborazzi goldens `app/src/test/screenshots/edit_profile_*.png`.

## Matched

Values read from the artboards' computed styles and checked on the overlay (left edges and card tops in dp):

- Header 64 dp: close at x 12 (44 dp circle), title 22/700 at x 64, Save pill 44 dp high with 22 dp side padding at the right edge.
- Cards x 16, 358 wide, 28 dp corners, 16 dp padding, 14 dp apart; section labels 15/700 in the primary color.
- Fields: 12 sp label, 48 dp input with 14 dp corners in the container color, 16 sp text with 14 dp side padding; two columns of
  158 dp with a 10 dp gap; 76 dp from one field row to the next.
- Card tops (artboard / Android): Name 72 / 72, languages 522 / 517, Sex 703 / 710, Life events 825 / 832, About 1278 / 1276,
  Privacy 1560 / 1556. Card heights within 5 dp except the ones listed below.
- Language row: 40 x 28 code badge with 8 dp corners, name 16/600 and language 13; Add a language with its plus.
- Sex: 48 dp track with 4 dp padding and 40 dp segments, the chosen one in the primary color.
- Event rows: title 16/600 and summary 14, chevron, hairlines between rows; Deceased switch in the card title row.
- Event editor: Date, Place and Description cards in that order, chips with a 1 dp outline and the selected one in the primary
  container with a check; From and To blocks with Day, Month and Year in three columns and "About (approximate)" under each;
  "Shown as" box; Place name full width, then City/County and State/Country in two columns, then "Street address and map point".
- Language editor: the 64 dp language row card, the field card, the note under it and the red Remove action.
- Dark, 200 % text and RTL render from the same roles (goldens `edit_profile_dark`, `_large_text`, `_rtl`).

## Intentional differences

- No curator lock row under Privacy: Geni never returns the lock and drops writes to it (full-editing stage 2), so the form cannot show
  or change it. The Privacy card is shorter by that row.
- The language editor has all eight Geni name fields (the artboard shows five): suffix, also known as and name title follow.
- Description is a new local note of the event, labeled "Added as a note on this device; not synced to Geni". Geni's event update has
  no description, and an existing note is never read into the box. The profile route shows the counts of the event's notes, sources and
  media; the Facts route adds "All details", which uncovers the old detail screen (notes, sources, media, other fields, Delete).
- A fifth date chip, From – to, for `FROM … TO …`, which Geni stores as a range. A date the form cannot take apart (a phrase,
  `FROM 1870`, `EST 1900`) shows "Kept as written" until a chip replaces it.
- Touch targets are 48 dp where the artboard draws 40 or 44 dp (chips, Add a language, the approximate boxes), so the languages card
  is 12 dp taller and chip rows have 8 dp more between them.
- Real data: the date summaries come from the app's date writer ("Between 1937 and 1938", capitalized), and the birth place reads
  "Kazan, Tatarstan, Russia" because every part joins the summary, so the Birth row takes two lines.
- Status and navigation bars are real; the header sits under the status bar.
- Name title is labeled "Name title" (the artboard says "Title") so it is not confused with the GEDCOM title fact.
- Tablet: the form column starts at x 24 like the artboard, but the event pane uses the phone editor's cards (the artboard draws a
  condensed pane with From/To years side by side and a single card).
- At 150 % text and more, field pairs, the Sex segments and the Deceased switch stack.

## Checked

- Emulator: Profile → Edit, a main name, the Russian name and Birth edited through both child editors, rotation, then Close: the profile
  card and a reopened form show the original values, nothing saved. The same with Save: the three changes on the card and in the form,
  the birth's city, region, country and source kept.
- Emulator: Facts → Baptism opens the event editor; an invalid latitude keeps it open with the error, a corrected one saves and returns.
- Emulator: the keyboard leaves the header and Save visible (the window resizes).
- Instrumented: `GeniProfileEditorTest` (41), `GeniLocaleNamesEditorTest`, `GeniLineageEditorTest`, `GeniProfileDetailsTest` on the
  production Compose screens, 70 tests in all; unit: `ProfileDraftTest`, `DateDraftTest`, `EditProfileWideTest` (the two-pane layout).

## Review fixes (965fe46, 01e19c2)

- Save writes Deceased and the death only when the user changed them: a death that sync added or removed meanwhile stays.
- A person deleted or merged away while the form was open is not saved as a new person; Save stops with a message.
- The Geni version is read again at save time, also for whether it can be read (no name-only location over unknown parts).
- Each end of a date needs a year, and a day its month ("12" alone is not the year 12).
- Back from "All details" returns to the event editor with the event still current, and the editor keeps its pending edits.
- On a wide window, opening a language applies the event beside the form first; the cause of death in the form and in the pane is one value.
- The errors of a refused Save are not kept in the saved state (they broke the restore of the draft).
- Coordinates use a text keyboard, so a minus can be typed.
- A child added from a family card gets the father's surname again.

Known: an event editor opened from Facts closes after the process is killed, like every upstream detail screen (the open event lives
only in the in-memory `Memory` stack).

Not checked: TalkBack by ear (the semantics carry labels, selected and toggle states, errors), wallpaper colors on a device, a real
offline Save through the queue against the sandbox (the fixture tree has auto save off; the save path is the same `TreeUtil.save`).
