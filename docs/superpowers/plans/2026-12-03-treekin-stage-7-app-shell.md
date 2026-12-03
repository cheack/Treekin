# Treekin Stage 7 App Shell Implementation Plan

**Goal** — Finish stage 7 with one adaptive navigation shell for Home, Tree, People, and Account, one focusable main page at a time, and Treekin-styled Settings and About screens.

**Architecture** — Keep the AndroidX FragmentManager and the existing Views/Compose app. Make `MainActivity` own main-page visibility and a single Compose navigation host. Keep app settings and About available as activities so local trees and signed-out users can open them.

**References** — [Stage 7 status](README.md), [roadmap](2026-11-26-modern-ui-roadmap.md), [stage 0 review](2026-11-29-treekin-stage-0-review.md), [app screens export](treekin-app-screens-review.html), [UI planning checklist](ui-foundation/UI-PLANNING.md), and [approved tokens](ui-foundation/tokens.md).

## Scope decisions

- The four destinations share the shell inside normal `MainActivity` sessions. Keep dedicated picker and detail activity flows and keep the drawer available for secondary tree actions and local settings access. People list-detail and editor adaptation are separate work.
- Signed-in users can open app Settings from Account. The drawer and the Trees list can open the same themed Settings screen directly, including while signed out. The Account tab continues to launch Sign in when signed out. Login, Account recovery, Sync backlog, and Conflict retain their current flows.
- The export provides the **About** link in **Account and settings**. It provides no standalone About or app Settings artboard. Use the Account geometry and approved tokens for those screens, with real app metadata and settings. The plan proposes these two layouts.

## Measured references

Measured the rendered frames in Chromium after fonts and images loaded. Dimensions below describe the artboard content and exclude Android system bars.

| Artboard | Viewport | Target |
|---|---:|---|
| **Tree** | 390 × 844 | Bottom bar at y=766, 78 px high. The selected-person panel and diagram controls sit above the bar. Compare the bar and its boundary with the real diagram. |
| **Home**, **People and search**, **Account and settings** | 390 × 940, 390 × 900, 390 × 1000 | Shared geometry with the selected pill moving between destinations. The Account preview slightly overflows its viewport. Keep the Android bar fixed and let Account content scroll. |
| **Home, dark** | 390 × 940 | Same bar geometry and label weights. Compare the approved dark navigation colors. |
| **Tablet: people and profile** | 1280 × 800 | Start rail 96 px wide. Brand mark 56 × 56 at x=20, y=24, radius 20. First destination at y=108, four 56 px rows at 68 px pitch, 56 × 32 selected pill. Compare the rail region. |

The phone reference has 8 px outer gutters, 12 px from bar top to icon-pill top, a 64 × 32 pill with 16 px radius, 22 px icons, and 12 px labels at weights 700 and 500. The rail uses the same icons and labels. The light reference uses navigation `#E8EEE4`, indicator `#B7F0C0`, selected text `#191D19`, and unselected text `#414941`. The dark reference uses navigation `#1D211D`, selected text `#E1E3DE`, and unselected text `#C1C9BE`. Its pill is `#12512A` with icon `#B7F0C0`. Use the approved dark `primaryContainer` (`#14522C`) and `onPrimaryContainer` for the icon. Compare the existing 80 dp Material bar with the 78 px reference and record the implemented height. At larger font scales the control may grow.

## 1. Isolate the active main page

Files — `MainActivity.kt` and `BaseFragment.kt` under `app/src/main/java/app/familygem/main/`, plus `MainTabs.kt`, `AccountActions.kt`, and `AccountFragment.kt` under `app/src/geni/java/app/familygem/geni/home/`.

- [ ] Reproduce the focus leak before editing. Open Home → People → Tree and use Tab, Shift+Tab, D-pad and TalkBack. Record any targets from covered pages. Trace Back, drawer reselection, fresh diagram and PDF entry, and account logout against the existing stack.
- [x] Make `MainActivity.showFragment` and its Back path maintain one visible, interactive fragment in `R.id.main_fragment`. Use FragmentManager hide/show and lifecycle limits so covered pages keep their views where possible and pause their foreground work. Derive `frontFragment` and the selected destination from consistent navigation state after forward navigation, Back and framework restore. Replace the visibility-driven Back loop and manual `frontFragment.onResume()` with explicit stack handling and a real foreground lifecycle. Audit `BaseFragment.onStart` for its manual resume call.
- [x] Route fragment reuse through the activity's transaction path from drawer selection, `MainTabs` and `AccountActions`. Re-selecting a destination must avoid redundant history entries. Preserve the drawer's Tree root action and fresh `U.whichParentsToShow` and PDF paths. Preserve the existing Back treatment of `TreeSettingsFragment`, drawer dismissal, and picker exit.
- [x] Move Account foreground work and cleanup onto the same lifecycle and navigation path. Pause its watchers when covered. Refresh returned conflict results when active. Signed-out, revoked, or logged-out Account pages must be skipped on Back. A late Account response must leave the currently visible page in place.
- [ ] Add `app/src/androidTest/java/app/familygem/geni/MainShellTest.kt` using the local GEDCOM setup in `PeopleFixtureTool`. Drive a stack with native and Compose pages, assert the active page is the only visible focusable fragment, then pop and recreate the activity and reassert focus and visible destination. On an emulator, also cover rapid tab taps, Back after drawer → Tree settings, Account → People with a delayed auth result, and selection of a person from a `Choice.PERSON` launch.

## 2. Install the shared phone bar and wide rail

Files — `MainActivity.kt` and `DiagramFragment.kt` under `app/src/main/java/app/familygem/main/`, `MainNavigationBar.kt`, `HomeFragment.kt`, and `AccountFragment.kt` under `app/src/geni/java/app/familygem/geni/home/`, and `PeopleFragment.kt` and `PeopleScreen.kt` under `app/src/geni/java/app/familygem/geni/people/`. Layouts are `app/src/main/res/layout/main_activity.xml` and `app/src/geni/res/layout/geni_account_fragment.xml`.

- [x] Give `MainActivity` one `ScreenHost` navigation slot that reserves space outside the fragment content. Use the existing `MainTab` order, icons and strings. Render a bottom bar below 600 dp of available window width and a start rail at 600 dp and above. Re-evaluate the mode when the usable window resizes, including split screen. Mirror start placement in RTL. Expose one selectable group with persistent labels and a selected state.
- [x] Reuse the bar's width-aware label wrapping. Give the rail a scrollable destination region when height is constrained, including large text and a keyboard. At normal font size use the measured 96 dp rail reference, its brand mark and the measured icon and pill geometry. Keep sensible target sizes for keyboard, touch and accessibility. Use navigation and indicator tokens in both orientations, including wallpaper colors.
- [x] Remove the fragment-owned bar slots and route their actions through `MainTabs.show`. Preserve the Home search shortcut and People search focus. On phones the People keyboard hides the bar and closing it restores the bar. On wide screens reserve content space for the rail and keep it reachable. Assemble the People production screenshot around the actual shared bar so the existing light, dark, large-text and RTL cases still cover it.
- [x] Adjust inset dispatch in `MainActivity`, `ScreenHost` and the diagram as needed so system/cutout/IME padding is applied once. Check the Tree actions, diagram canvas, popups and FABs against the reserved nav space. Preserve Tree pinch/pan, root and parent selection, person-card navigation, and PDF export of the diagram. A picker or standalone detail keeps its original navigation surface.
- [ ] Test Home, Tree, People and signed-in Account at 390 dp, then resize across 599/600 dp and compare the rail at 1280 dp. Back and resizing preserve the active destination and relevant existing scroll, search, and diagram state. Open and dismiss the People IME, exercise gesture and three-button navigation, and check RTL, 200% font, light/dark and wallpaper colors. Tap Account signed out and go Back to the original page. From Account export a PDF, then check Back and that the diagram export ran once.

## 3. Replace the legacy Settings presentation and restyle About

Files — `SettingsActivity.kt` and `AboutActivity.java` under `app/src/main/java/app/familygem/` and their layouts, `AccountActions.kt` and `TreeMenu.kt` under `app/src/geni/java/app/familygem/geni/home/`, and `AppTreeHost.kt` and `GeniGlue.kt` under `app/src/geni/java/app/familygem/geni/`. Update `geni/src/main/java/app/familygem/geni/ui/GeniAccountPage.kt`, its settings rows, and its host contract for the Settings link.

- [x] Keep the existing Settings activity route and replace its legacy layout with a Treekin-style scrollable screen. Add an App settings row to Account that opens this activity through the existing app host pattern. Preserve the drawer and `TreesActivity` entry points. Use a standard Back action, 16 dp phone gutters, 14 dp card spacing and 28 dp card corners from Account. Use shared typography and accessible row and switch treatments. Let labels expand at 200% and use a centered reading column on wide screens.
- [x] Share the existing language picker logic between Settings and Account. Preserve application-locale storage, the system-language option, native language labels, completion percentages and the pre-Android-13 context refresh. Keep Auto save and Expert mode on their existing `Global.settings` fields and persist with `save()`. Refresh the drawer and export availability when Expert mode changes. Preserve existing behavior for manual Save/Revert with Auto save off.
- [x] Keep local backup, appearance, birthday time and exact alarm permission available via the existing routes and handlers. Use the shared reminder and appearance behavior where equivalent. Preserve the distinction between local backup and Account's per-tree GEDCOM, ZIP and PDF export options. Keep About accessible from both Settings and Account.
- [x] Restyle the existing About route with the Treekin surface and type, the actual app icon/name/version, and a legal card based on Account's 16 dp padding, 28 dp radius and 13 sp legal copy. Render the existing disclaimer and wire the actual privacy and terms actions through `GeniPrivacyPolicy.open` and `GeniTerms.open`. Preserve any existing eligible website action. Remove the Premium layout and the corresponding `GeniGlue.hidePremium` injection when its only caller is gone. Keep About usable offline and signed out.
- [ ] Verify that each source opens the same themed Settings or About destination and Back returns to that source. In a local tree, change language and reset to System, persist Auto save and Expert mode across activity recreation and app relaunch, and verify drawer/export gating. Tap the local backup, reminder and alarm-permission actions using disposable data. Verify the About version matches the installed build and both legal links open their current content. Check each preference and legal link at 200% and in RTL.

## Verification and handoff

- [ ] Capture the Android baseline before changing each surface. Reuse the existing [Home](home-parity/side_after_light.png) and [People](people-parity/README.md) parity work for context and capture the current checkout for the shell comparison. Use a deterministic local tree and a fixture account for signed-in checks. Match viewport, theme, locale, font scale, scroll and sample content where applicable.
- [ ] Hand back rendered HTML reference captures, Android before/after captures, and aligned overlays for the phone bar and tablet rail. Compare nav geometry and label baselines first, then color and icons. Align on the content region excluding Android system bars. Record intentional differences for approved tokens, accessibility, native behavior and the new About and Settings layouts. Resolve unexplained visible differences in comparable regions.
- [ ] From the repository root, use JDK 21, Gradle 9.9.0, Android SDK platform 37.2 and a disposable emulator for instrumentation. Run the application and Geni unit suites, focused navigation instrumentation, and screenshot comparison. Review old versus new affected People goldens and the emulator overlays before recording any intentional golden changes. Run screenshot verification after recording.

```bash
gradle --console=plain :app:assembleDebug :app:testDebugUnitTest :geni:testDebugUnitTest
gradle --console=plain :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.familygem.geni.MainShellTest
gradle --console=plain :app:compareRoborazziDebug
gradle --console=plain :app:recordRoborazziDebug
gradle --console=plain :app:verifyRoborazziDebug
```

`MainShellTest` is the proposed new instrumentation class for step 1. Record goldens only when comparison identifies an intentional change. The [screenshots workflow](../../../.github/workflows/screenshots.yml) verifies them in CI.

Planning checks performed — read the source, navigation call sites, fixtures and screenshot workflow, and rendered the referenced Chromium frames. Baseline Android captures and test runs are implementation steps.

## Status (2026-12-03)

Done and committed on `geni` (e4f11e2, 88ce425, 6fc3160 and a rail follow-up): the page stack and the focus fix, the shared bar and rail, Settings and About.

Checked: `MainShellTest` (8 tests: one active page, Back order, recreation, rapid taps, Tree settings skipped by Back, a fresh diagram, a picker, a covered Account, the bar following the front page) and `GeniSettingsScreenTest`, `GeniAboutScreenTest` on the emulator; People goldens unchanged with the bar assembled around the production screen; new Settings and About goldens in four looks; bar below 600 dp and rail from 600 dp (599 and 600 checked, 1280 × 800 compared by eye); the People keyboard hides the bar; 200% text on the phone bar and on the rail (the rail grows to its widest label); the drawer hides and shows the expert items; Settings and About opened from the drawer.

Not done, so these items stay unticked: the focus leak was not reproduced before the change (no TalkBack, no hardware Tab run); TalkBack, gesture versus three-button navigation, RTL and landscape on a device; Account PDF export run once end to end; a real delayed auth answer for Account (the emulator login answers at once, the test covers the covered-before-answer case); the HTML artboard overlays and aligned captures for the bar and rail; the reminder, backup and alarm actions of Settings were not tapped; both legal links were not opened; `compareRoborazziDebug` and CI screenshot verification were not run beyond the local unit run.
