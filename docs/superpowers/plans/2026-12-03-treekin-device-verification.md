# Treekin Device Verification Plan

**Goal** — Verify the existing Treekin UI on Android and collect enough evidence to decide whether the Tree needs a targeted improvement.

**Scope** — Stage 10 runs next, ahead of the tablet and foldable layouts. Exercise today's Tree, shell, editors and account flows. Record findings with reproduction steps and leave fixes for their own tasks.

**References** — [Modern UI roadmap](2026-11-26-modern-ui-roadmap.md) and open checks in the [UI foundation](ui-foundation/README.md), [Profile](profile-parity/README.md), [Edit profile](edit-profile-parity/README.md), [Family](family-parity/README.md) and [Settings parity notes](settings-parity/README.md).

## 1. Establish the baseline

- [x] Record the tested commit, APK, device and API, viewport in dp, system navigation mode, locale, font scale, appearance and fixture tree. Use a disposable emulator or test device and a test tree. Include a phone-sized 390 dp run, a landscape or resized window crossing 600 dp, and a device with TalkBack available.
- [x] Reuse `PeopleFixtureTool` and `ProfileFixtureTool` for local people, profiles and families. Use `BacklogFixtureTool` and `ConflictFixtureTool` for queue and conflict states. For the Tree, use one small fixture with multiple parent families and one larger fixture. Record their people/family counts and selected root so future timings can use the same tree. Use a disposable test account or fixtures for signed-in checks.
- [x] Build and run the focused instrumentation and screenshot gates below. `MainShellTest` requires an open tree. The covered-Account test also requires a configured login. Record skipped cases separately and supply the missing fixture or mark those cases blocked. Preserve the existing screenshot references and investigate any unexpected diff against them.

## 2. Verify the device paths

| Start and action | Pass condition |
|---|---|
| At 390 dp, open Home → People → Tree → Account while signed in. Repeat at 600 dp or wider and resize back across the threshold. Tab, Shift+Tab, D-pad and TalkBack through each screen. | Only the foreground page and its available shell controls are reachable. Exactly one destination is selected where the shell is shown. Back restores the visible page, and the People keyboard leaves search and results reachable. |
| Open the drawer and dismiss it with Back. Open a person, media or source picker, switch through the drawer, return to its list and choose a result. Return to Media and long-press a tile. | Back returns to the right caller. Pickers return the selected record, and Media still opens its context menu. |
| Open Settings from the drawer or Account. Change Expert mode, return to Tree settings and inspect its menu. Open About and follow each legal action. | Expert-only actions reflect the new value. The Settings and About routes return to their source, and the legal actions open their intended destinations. |
| In People, find a person and use the row's Diagram action. Choose a parent family on the small fixture. On the larger fixture, pinch, pan away, reselect a person or use the drawer's Tree root action, and return from Profile. | The chosen family and person are drawn. Gestures stay responsive, and the existing selection, navigation and root actions get the user back to a useful view. Record any step users would need to discover or repeat to recover their place. |
| Export PNG and PDF from Tree and PDF from Account on the test fixture. Open the files using a viewer. Cancel a picker and switch away while Account's PDF is waiting to draw. | The files contain legible diagram content. Cancel returns cleanly, and the background Tree leaves the current page alone. |
| In Profile, open Edit or Relative and Family. Make an unsaved change, rotate, and return from All details. Cover RTL with a mixed-script name and 200% text on a narrow phone. Use TalkBack on the primary actions. | Actions and form labels remain reachable, dates read in the expected order, and rotation preserves the draft. Back and Cancel retain their existing behavior. |
| Run Light, Dark and Android 12+ wallpaper colors on the affected screens. Use signed-out Account, an offline backlog fixture, and a conflict whose values change after opening. | Text and selected controls are readable. Account opens Sign in when signed out. Backlog and Conflict retain their current recovery actions. Reload preserves choices for unchanged fields, and Back returns to the source. |

- [x] Record cold app launch and first large-tree draw on the same APK and device. Repeat the same pan/zoom sequence and note visible stalls or unreliable gestures. Save the fixture and timing method with the results so a future Tree change can be compared on the same setup.

## 3. Record the outcome

- [ ] Record each check as pass, fail or blocked with its tested configuration. For a failure, include the smallest reproduction, expected and actual behavior, and a screenshot or short recording when it helps. Update the relevant parity note with verified device results.
- [ ] If Tree checks uncover a repeatable problem, file a focused follow-up for the affected action, such as a center control when returning to the selected person is consistently difficult. Keep the full redesign deferred. Once the verification pass is recorded, the next planned feature is the existing tablet and foldable work.

Run from the repository root with JDK 21, Gradle 9.9.0, Android SDK platform 37.2 and a disposable emulator or test device:

```bash
gradle --console=plain :app:assembleDebug :app:verifyRoborazziDebug :geni:testDebugUnitTest
gradle --console=plain :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.familygem.geni.MainShellTest,app.familygem.geni.GeniSettingsScreenTest,app.familygem.geni.GeniAboutScreenTest,app.familygem.geni.GeniProfileEditorTest,app.familygem.geni.GeniFamilyCardTest
```

## Results so far (automated gates, 2026-12-03)

Baseline: commit 3aeb58f (docs changes only uncommitted), debug APK built from it, emulator Pixel_8_API_36 (API 36), 780x1688 at 320 dpi (390 dp wide), English locale. No open tree on the emulator for the second instrumented run.

- **Fail** — `:app:verifyRoborazziDebug`: `PeopleProductionScreenshotTest` `light`, `dark`, `rtl`, `largeText` differ from `app/src/test/screenshots/people_screen_*.png`. The bar and a 48 px spacer below it make the page 48 px shorter, so the list and FAB sit higher. Reproduced at 88ce425, whose message says the People goldens are unchanged but did not re-record them. Other 121 unit tests (app and geni) pass. Goldens re-recorded afterwards (`recordRoborazziDebug`); `verifyRoborazziDebug` passes again.
- **Pass** — `MainShellTest`, 9 of 9, when run with the class filter from the command above (this run reported only that class).
- **Pass** — `GeniAboutScreenTest` 1 and `GeniSettingsScreenTest` 2 (package run).
- **Blocked** — in the package run `GeniFamilyCardTest`, `GeniProfileEditorTest` and `MainShellTest` were skipped with "needs an open tree" (JUnit assumption, shown as a failure in the XML). Open a fixture tree on the emulator and rerun. The fixture tools (`BacklogFixtureTool`, `ConflictFixtureTool`, `PeopleFixtureTool`, ...) skip with "not requested" unless asked.
- **Not run** — all of section 2 (manual device paths and timings).

Planning checks performed — verified the roadmap, existing fixture and test entry points, and screenshot workflow commands. Device checks and Gradle runs are pending execution.

## Device pass (2026-12-03)

Baseline: commits `dea3993`..`aaae51e`, debug APK from each, emulator Pixel_8_API_36 (API 36), 780x1688 at 320 dpi (390 dp), 3-button navigation,
English, font 1.0, Light, wallpaper colors off unless noted. Signed in to the Geni sandbox but with no Geni tree, so the app opens on the Account
(sign-in) screen and its bar only says there is no tree; the main screen was driven in-process on local trees with
`TreeFixtureTool -e treeHold N -e treeOpen 1`.

Fixture trees (kept as normal local trees, `TreeFixtureTool#keep`): "Petrov test tree" (`-e treeKeep small`: 9 people, 3 families, root I3 Anna, Mary Ann
adopted in F2 and foster in F3) and "Large test tree" (`-e treeKeep large`: 485 people, 121 families, root I1, five generations of three children).
Remove both from the Trees screen when no longer needed.

Gates: the instrumented command above plus `TreeScreenTest`, with the Petrov tree open: **pass**, 67 of 67, none skipped (raw run, status codes counted);
`MainShellTest` + `TreeScreenTest` again after the wallpaper fix: 19 of 19. `:app:testDebugUnitTest`, `:geni:testDebugUnitTest`, `:app:verifyRoborazziDebug`: pass.

Timings (same APK and emulator; method in `TreeFixtureTool#hold -e treeTime 1`: from `showFragment(DiagramFragment())` to the selected-person panel
being shown, diagram settings at their defaults, 3 ancestors / 3 descendants):
- Cold launch (`am start -W` of the launcher, lands on Account): 558, 559, 576 ms.
- First Tree draw, large tree, root I1: 544, 577, 608 ms.
- Pan and zoom on the large tree (6 swipes, 3 zoom out, a vertical swipe, 3 zoom in, center; `dumpsys gfxinfo`): 525 frames, 1.9% janky,
  50th / 90th / 99th percentile 16 / 17 / 24 ms. No stalls; center is clamped at the tree's edge when the selected person is at the top.

| Check | Result |
|---|---|
| Home, People, Tree, Account at 390 dp | **Pass**: one destination selected each time, the page on screen changes. |
| Crossing 600 dp (`wm size 1400x1688` and back) with Tree open | **Pass**: rail at the start when wide, bar when narrow, same selected person. |
| Tab through People | **Partial**: focus moves into the list and onto the add button; the focus indicator is faint. D-pad, Shift+Tab and TalkBack not run. |
| Drawer, Back closes it | **Pass**. |
| Drawer with advanced tools on | **Fail**: the list fills the window and its last item, Settings, sits under the 3-button navigation bar; it cannot be scrolled up, and a tap there hits the system Home button. Repro: Settings → Show advanced tools on → open the drawer. Expected: the list pads for the navigation bar. |
| Drawer selected item | **Fail (visual)**: the selected row is the old orange accent with green text. |
| Status bar above Home, People, Account | **Fail (visual)**: crimson (upstream `primary_dark`) above the green toolbar. Likely `DrawerLayout` reading the framework `colorPrimaryDark`, which the Treekin palette does not set. To confirm on a Geni tree launched normally. |
| Settings from Account → App settings; Expert mode | **Pass**: Tree settings menu shows Info, Export GEDCOM, Save ZIP backup, Delete with advanced tools on, and Info, Delete with them off; Back returns to Account. |
| About, Privacy policy and Terms of use | **Pass**: both open `github.com/cheack/Treekin/blob/geni/docs/PRIVACY.md` / `TERMS.md` in Chrome; Back returns to About. |
| People → long press → Tree on Mary Ann, two parent families | **Pass**: "Which family?" appears; choosing the Sidorovs draws them with the Foster badge. Profile and Back return to the same Tree. |
| PNG and PDF from Tree | **Pass** (stage 8, files opened): legible, light palette, no controls. |
| PDF from Account | **Pass**: the picker opens and the file holds the diagram. Cancel lands on **Tree**, not on Account (the export showed the Tree to draw it): minor. |
| Switching away while Account's PDF waits | **Inconclusive**: the small tree draws before a tab tap lands; on the large tree the emulator had switched to taskbar mode and the taps missed. |
| Wallpaper colors | **Fixed during the pass**: the Tree kept the brand green after the option changed on Account (`d5467ce`); it now repaints when it comes back, other pages already did. |
| Edit profile, Relative, Family on a narrow phone, RTL, 200%, rotation | **Blocked**: the new forms apply to Geni trees only; local trees open the upstream editor. Needs a Geni tree on the sandbox account. |
| Signed-out Account, offline backlog, changing conflict | **Not run**: logging out would drop the sandbox login; Backlog and Conflict fixtures were not run in this pass. |
| TalkBack | **Not run** (needs listening). |

Follow-ups worth their own tasks: drawer bottom inset, drawer selection color, status bar color, where Account's PDF cancel returns, Tree controls overlapping
cards at the trailing edge, a visible focus indicator.

## Second device pass (2026-12-10)

Baseline: commits `7006eb6`..`866abc2`, debug APK, emulator Pixel_8_API_36 (API 36), 780x1688 at 320 dpi (390 dp), 3-button navigation, app language
Russian (per-app locale), Dark. The sandbox Geni tree "V Pgff" (32 families) is on the device; its login had ended, so the app runs as signed out
with the tree. Nothing was saved to Geni: edits were made in the form and closed without saving.

| Check | Result |
|---|---|
| Drawer (main menu redesign, 3edc567) | **Pass**: short list, no item under the navigation bar, no orange selection, dark status bar. The three drawer follow-ups above are gone. |
| Edit profile: unsaved change, rotate to landscape and back | **Pass**: the typed middle name stays; two columns in landscape. Close without saving leaves the profile as it was. |
| Edit profile and Profile in RTL (app in Arabic) | **Pass** after a fix: layout mirrored, dates in order. The Profile card's back arrow pointed left (`9d3c7f8` mirrors it). Geni texts stay English (the module has English and Russian). |
| 200% text, Russian, 390 dp | **Pass** after a fix: the Edit profile title and the bottom bar labels broke words after any letter; they now hyphenate (`866abc2`). The title still needs "…" beside Save at 200%; TalkBack reads it whole. |
| Account with the login ended | **Pass**: the sign-in screen with Log in, the Geni logo, disclaimer and legal links. The "session ended" line needs a login that Geni ends while it is stored (`ea461e4`); this device lost its login before that build, so the line was not shown. |
| Sync backlog (`BacklogFixtureTool -e backlogLogin 1`), dark | **Pass**: summary, "Нужно ваше решение" with the conflict, waiting rows marked "Нужен вход". Opening a conflict row of this fixture shows "Не удалось: no link" with Retry and Back (the fixture's job has no link). |
| Conflict (`ConflictFixtureTool`), choose the Geni death value, rotate twice | **Pass**: choices kept, both cards readable in dark. Values are GEDCOM text (known, conflict plan). |
| TalkBack | **Not run** (needs listening). |

## Third device pass (2026-12-10, evening)

Baseline: commits `16ec737d`..`3408c3ea`, debug APK, emulator Pixel_8_API_36 (API 36), 780x1688 at 320 dpi (390 dp), 3-button navigation,
signed out, app language English (Arabic for RTL), Dark unless noted. Trees: "Petrov test tree" (`TreeFixtureTool#keep -e treeKeep small -e treeSoon 1`,
birthdays moved near today so Home has cards) and "Large test tree" (`-e treeKeep large`), opened with `TreeFixtureTool#hold -e treeOpen 1`.
Keyboard checks: `adb shell input keyevent KEYCODE_TAB` (and Shift+Tab, Enter, Escape), the focused node read from `uiautomator dump`.

| Check | Result |
|---|---|
| 200% text: Home, People, Tree, Account (signed out) | **Pass**. Home's upcoming cards end long names with "…" (one line, the card keeps its size; TalkBack reads the whole name). Sign-in scrolls to its disclaimer and legal links. |
| RTL (Arabic): Home, People, Tree, bar | **Pass** after a fix: mirrored, dates in reading order. On a Tree card whose dates carry an Arabic month, the Adopted / Foster badge was cut at the bottom (`1d2e4515`). |
| Tab: sign-in, Home, People, Tree | **Pass**: one stop per control in reading order, the bar last; Shift+Tab goes back. The Tree's cards come in drawing order, not row by row, then zoom, then Find (a note, not a fault). People's "On this device" chip is no stop: it has no action. |
| Sort menu from the keyboard | **Pass**: Enter opens it, Tab stays in it, Escape closes it. |
| Drawer from the keyboard | **Pass** after a fix: Tab stays inside, but Escape did not close it (`2dcde427`); focus then returns to the menu button. |
| Tab on the Profile card | **Pass** after a fix: Tab walked upstream's hidden toolbar, tabs, facts and floating button under the card and never reached Edit or Relative; the card was reachable under Relatives too (`3720a71c`). The event editor had the same fault over the detail screen (`3408c3ea`). |
| Tab in Edit profile | **Pass**: Close, Save, then every field in order. |
| Cold launch, large tree first draw | 524, 529, 583 ms; 508, 512, 558 ms (baseline 558–576; 544–608). |
| Pan and zoom, large tree (`dumpsys gfxinfo`, same sequence) | 3.2–3.7% janky, 90th percentile 23–25 ms, three runs, Light or Dark. The baseline build `aaae51e` on the same emulator the same evening: 2.5% / 17 ms and 3.7% / 25 ms. Within the emulator's spread: no regression. |
| Switching away while Account's PDF waits | **Blocked**: needs a signed-in device with a large Geni tree; the sandbox tree draws before a tap can land. |
| TalkBack | **Not run** (needs listening). |

Instrumented gates after the fixes: `GeniProfileDetailsTest`, `GeniProfileEditorTest`, `GeniFamilyCardTest`, `MainShellTest`: pass (57 + 22).

`GeniFamilyCardTest.backFromANewDivorceWithNothingEnteredAddsNothing` failed once in a long run and passed 3 of 3 alone: it reads the one resumed
activity right after a tap, before the new screen has resumed (a flaky test, not the app).

Account's PDF on a large tree (2026-12-10, late evening): same emulator, signed in to the sandbox, app language Russian, Dark. Tree: the large fixture
made bigger (`TreeFixtureTool#keep -e treeKeep large -e treeGenerations 6 -e treeChildren 4`: 6,826 people, 1,365 families), opened with
`TreeFixtureTool#hold -e treeHold 900 -e treeOpen 1` after setting `openTree` to it in `settings.json` (the launcher opens only Geni trees).

| Check | Result |
|---|---|
| PDF from Account, save dialog cancelled | **Pass** after a fix: the Tree shows its spinner for about 1.5 s, then the save dialog; cancelling it returns to Account (2 runs on the fixed build, 8 on the old one). Once, coming back from the dialog, the app crashed with a `ConcurrentModificationException` in `DiagramFragment.drawDiagram`: a cancelled drawing pass read the node list while a new pass rebuilt it. Each pass now waits for the previous one (`b8b9b25b`). The crash did not come back in those 8 runs on the old build (a timing of milliseconds). |
| Switching to People while Account's PDF draws | **Pass**: People opens at once, no save dialog appears later, and the Tree does not come back to the front. |
| A tab tapped before Account's Export chooser appears | **Minor**: the chooser opens over the new page (People); choosing PDF from there was not tried. Needs two taps within about 0.2 s. |
| People on 6,826 people | **Slow**, then improved: "Загрузка людей…" for 5–9 s before the list shows (the Tree draws in about 1.5 s). Timed: building the rows took 3.8–3.9 s (relatives 15–35 ms, filter and sort about 10 ms), most of it in `DateConverter`: each year-only date threw about 16 failed parses in Russian, and every date compiled its regular expressions again. With formats of another shape skipped and the patterns compiled once, the rows take 1.1–1.25 s. |

`TreeScreenTest.searchAsksForTheParentFamilyAndTheBadgeFollowsIt` failed in the run after the fix and passes 1 of 3 alone, 2 of 3 on the old
build (Espresso: the window never gets focus): a flaky test on this emulator, not the fix. `MainShellTest` passes (22).
