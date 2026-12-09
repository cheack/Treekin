# Treekin People screen

**Goal:** replace the regular People list with the native Compose design from Claude Design. People works offline with the current tree, opens the existing profile screen, and keeps the separate flow for choosing an existing relative.

**Design reference:** the **People and search** artboard of [treekin-app-screens-review.html](treekin-app-screens-review.html) (390 × 900 CSS px). Phone first, with a usable single pane on larger screens. The tablet profile pane depends on the profile redesign, and Geni-wide search is future work (see the [Stage 0 review](2026-11-29-treekin-stage-0-review.md)).

## 1. Wire the new screen into the existing app

- [x] Compose People UI in `app/src/geni/java/app/familygem/geni/people/` (`PeopleFragment`, `PeopleScreen`). Home's search button opens it with the search field focused and the keyboard open (`PeopleFragment.withSearchFocus()`); Home's People tab and `MainActivity`'s People drawer entry open it with the keyboard closed. The bottom bar is now one shared composable, `MainNavigationBar`, used by Home and People.
- [x] `Choice.PERSON` opens this People screen as a picker (changed 2026-12-09; it was upstream's `PersonsFragment`): header with a back arrow and "Choose a person", no add button or row menu, a tap returns the person with the same extras and family-selection logic, after a confirmation when a relative is being linked. `PickerRules` greys out the person itself, close relatives, ancestors and descendants (a family picker: its members). A row tap in normal browsing still calls `Memory.setLeader(person)` and opens `ProfileActivity`; Back restores query, filters, sort and scroll position (the fragment instance stays in the back stack; rotation keeps query, filters and sort through `rememberSaveable`).
- [x] The bottom bar shows People selected, with Home, Tree and Account reachable. The toolbar keeps only the drawer button (its title is empty), so the screen's own header appears once. Add person is a floating button; a long press on a row opens the old row actions (Tree, the family labels, Edit, expert-only Edit ID, Delete with the Geni-aware delete path).

## 2. Implement local search, filters, and sort

- [x] The search rules are upstream's: every word of the query must occur in the lowercase names and personal facts (the ID too in expert mode). `PeopleEntries` builds the index off the main thread (a newer build cancels an older one), the filter and sort of each query run in a `LaunchedEffect` that a newer query cancels, so an older result cannot replace a newer one. The list is rebuilt at every return to the screen, so edits and deletions show.
- [x] Chips **On this device** (always on: this list is local), **Born**, **Place**, **Sort**. Born takes an inclusive year range (open at either end) and uses the birth record: a single date counts as its year, approximate, calculated, estimated and interpreted dates as the year, a range (`BET`, `FROM … TO`) overlaps the filter, `BEF`/`AFT` have an open end, and a person with no birth date, no year or a phrase is left out. Place matches every word against the places of all the person's events. Both filters combine with the query, show their value on the chip, and clear one by one with the cross. `DateConverter` parses the dates (`BirthYears`).
- [x] Sort choices are upstream's (ID in expert mode only, surname, date, age, birthday, number of relatives; the same choice twice turns the direction over; people without the value always come last). Searches and filtered sorts only change the view. A sort of the whole, unfiltered tree still writes the order into `Global.gc.people` and calls `TreeUtil.save(false)`, as upstream did.

## 3. Match the artboard with real data

- [x] Large title, pill search field, wrapping chips, rounded results surface and scrolling rows with the reference measurements (16 dp gutters, 56 dp search field, 28 dp card radius, 48 dp avatars). Overlay of the rows: [people-parity/overlay_light.png](people-parity/overlay_light.png).
- [x] Each row is bound to its person: main photo or initials, the localized name, birth and death year with the GEDCOM qualifier (`1972?`, `←1890`, `1900~1910`, a phrase date as written) and the place (birth, else death, else the first event place). **Waiting**, **Conflict** and **Not uploaded** come from the stored upload jobs of the open tree (`PeopleSync`, using `SyncBacklog` for the statuses): photo, document, video, add and profile-update jobs name their person; relationship jobs say nothing. A failure keeps its own label. Loading, an empty tree and no match are three different states.
- [x] Strings are localized (English, Russian) and the screen follows Geni Light and Geni Dark. With larger text the marks move under the name; The layout mirrors with the Arabic app locale (`android_rtl.png`; only the upstream strings exist in Arabic, so the Treekin strings stay English there). The artboard's sample people appear only in the instrumentation fixture `PeopleFixtureTool`.

## 4. Verify and provide evidence

- [x] On the emulator: People from Home through both entry points; multi-word search; Born and Place together with the query and cleared one by one; sort; open a profile and come back to the same list; the same offline (airplane mode); choosing a relative from a picker returns the person to its caller. Unit tests: `PeopleModelTest`, `PeopleSyncTest`.
- [x] Evidence in [people-parity/](people-parity/): `ref_light.png` (artboard rendered at 2.6256×, 390 CSS px = 1024 px), `android_light.png` (emulator at 1024 × 2276, 420 dpi, same people from the fixture), `overlay_light.png` (rows, aligned on the results card), `side_light.png`, `android_dark.png`, `android_dark_narrow_large.png` (840 px = 320 dp wide, font scale 1.6), `android_row_menu.png`, `android_rtl.png`.
- [x] `gradle --console=plain :app:assembleDebug :app:testDebugUnitTest :geni:testDebugUnitTest` passes.

### Differences from the artboard

- **Data:** the artboard's **Born 1900–1950** chip is inactive in the capture (nobody applied it), and **Sort: surname** is not applied; with the filter on, Ivan (1960) and Mary Ann (1965) would drop out, as the plan says. Avatar tile colors come from the person's ID, not from the mockup. The captured fixture has a fifth person (Anna Orlova) and the query matches four.
- **Date words:** the artboard writes "about 1972"; the app writes the upstream notation `1972?` so that every qualifier stays the one GEDCOM and the other screens use.
- **Android insets:** the app toolbar (drawer button, empty title) and the status bar sit above the screen, so the reference's top is the toolbar's bottom in the overlay; the bottom bar sits above the system navigation bar.
- **Deferred:** the "On Geni, not yet on this device" section and Geni-wide search (future work); the artboard's second chip row only appears when the chips wrap, as in the reference.
- **Not done:** a dark artboard of People does not exist, so the dark capture has no reference; the dark colors follow Home's.
