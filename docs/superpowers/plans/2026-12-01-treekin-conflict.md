# Treekin Conflict screen

**Goal:** replace the field-conflict dialog with a full-screen **Conflict** screen that matches the **Conflict** artboard of [treekin-app-screens-review.html](treekin-app-screens-review.html): compare both values of each conflicting field, defer the decision, and apply the choices through `ConflictResolver`.

## 1. Entry points

- [x] `GeniConflictActivity` in `:geni` (non-exported). Opened from the account screen's conflict picker (the screen refreshes its queue status when it returns) and directly from a **Conflict** card of the Sync backlog. Failed-job cards still open the account screen.
- [x] It gets the tree ID and job ID and reads the job again: a job that is no longer in conflict shows "This conflict is no longer available" with Back.
- [x] `ConflictResolver.details(job)` gives the field groups. `FieldConflict` now carries `mineSplit` and `geniSplit` (first and middle names) instead of a "(first / middle)" suffix in the text; the screen shows them as a second line ("first Nikolai · middle Ivanovich"). Group labels (also per language), structured place text and the deleted/merged flow (**Keep as local person**, **Remove from device**, **Later**) are kept. The data holds no author, so the Geni option reads **On Geni** only.

## 2. Layout and choices

- [x] Artboard measured in Chromium (390 × 900 CSS px): 16 dp gutters, 14 dp gaps, 28 dp cards, 20 dp options with a 2 dp primary outline on `#B7F0C0` when selected and a 1 dp `#C9D2C6` outline otherwise, 22 dp radio mark, 52 dp pills (Later 1 : Keep my choices 2) at the bottom of the screen.
- [x] The whole option is the touch target and its text wraps. One choice per field group, default **On Geni**. Choices are kept in `GeniConflictModel` (rotation, no new fetch) and in a per-job draft (Later and reopen). If the two values of a field changed since the choice, it goes back to Geni's value and the card says "The values changed: please review".
- [x] **Keep my choices** calls `ConflictResolver.resolve(job, keepMine, shown)` once (buttons and Back are blocked while it runs), then resumes uploads and closes. An offline or stale error stays on screen under the cards with **Try again** or **Reload values**; the draft is kept.

## 3. Verification

- [x] Emulator, fixture `ConflictFixtureTool` (a fake Geni behind an OkHttp interceptor, a throwaway tree 9999): two fields with the artboard's mixed selection, stale conflict (Geni changed while open → error → reload kept the Death choice and dropped the Name card), offline after load, deleted profile, resolved job, rotation, dark, font scale 1.6, long values. See [conflict-parity/](conflict-parity/).
- [ ] Not checked on the emulator: right-to-left layout (`debug.force_rtl` did not take effect); the layout uses start/end margins only. Both entry points were wired and compiled; the backlog card and account picker were not tapped on a device (the fixture opens the screen directly).
- [x] `gradle --console=plain :app:assembleDebug :geni:testDebugUnitTest` passes (new `ConflictDraftTest`, `ConflictResolverTest` updated for the split fields).

### Differences from the artboard

- **Real data:** order follows the resolver (Name before Death); dates and places come as GEDCOM text (`BET 2000 AND 2001, Tula; deceased`, `12 MAR 2001, Moscow`) instead of the mockup's words (dates and labels written out in the app's language since 2026-12-10: `ConflictWords`); there is no "changed by" author.
- **Added states:** loading, load error with **Try again**, unavailable, deleted/merged profile, error box, review note.
- **Android:** the system bars sit above and below the artboard's area; the Back button is 48 dp (artboard 44 dp) with the icon in the same place; text uses the system font (Roboto), not Roboto Flex.
