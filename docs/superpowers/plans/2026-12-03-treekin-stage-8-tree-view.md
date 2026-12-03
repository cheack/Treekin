# Treekin Stage 8 Tree View Implementation Plan

> Built 2026-12-03 on request (see Status at the end); it was first deferred. The [device verification plan](2026-12-03-treekin-device-verification.md) is next and exercises the current Tree.

**Goal** — Match the Tree artboard in the production Tree tab and make search, zoom, center, and the selected person's profile reachable from it.

**Architecture** — Keep `DiagramFragment`, `MoveLayout`, and `gedcomgraph` as the route, viewport, and layout engine. Put Treekin-specific card styling in `GeniDiagram` and the existing `geni_diagram_card.xml`. Keep the header, controls, and selected-person panel outside `diagram_box`, which is the subtree used for PNG and PDF.

**References** — [Stage 8 roadmap](2026-11-26-modern-ui-roadmap.md#8-tree-view-restyle), [stage 0 design review](2026-11-29-treekin-stage-0-review.md), [Tree artboard in App screens](treekin-app-screens-review.html), [approved tokens](ui-foundation/tokens.md), and [UI planning checklist](ui-foundation/UI-PLANNING.md).

## Rendered reference

Measured the **Tree** iframe in Chromium after fonts and images loaded. Its viewport is **390 × 844 CSS px**. System bars are outside the comparison. Sizes below describe the artboard at its default zoom.

| Region | Measurements and role mapping |
|---|---|
| Header and canvas | 76 px header, 16 px gutters, title at x=16/y=24 with 34 px type, weight 750 and 40 px line box. Search and settings are 48 × 48 with 22 px glyphs, 24 px corner radius and 8 px gap. Canvas reference `#F6F8F3`. Use the shared `background`, `onBackground`, and `container` roles. |
| Normal nodes | 110 × 72 px minimum reference, 18 px corners, 10 px horizontal text padding, white surface. Name 14 px/700, dates 12 px with 14 px line box and secondary color. The two-line name is on an 80 px node. The Adopted and Foster examples are 88 px tall with 20 px-high badges using 11 px/650 text. |
| Selected node and lines | Selected example 120 × 96 px, 22 px corners, 3 px primary border, `primaryContainer` fill, and `onPrimaryContainer` text. Name 15 px/750, date 12 px, selected label 11 px/650. Connectors are 2 px, neutral reference `#9AA597` and selected accent `#2E6A3F`. Use a palette-derived neutral with sufficient contrast on the actual canvas. |
| Viewport controls | Zoom in, zoom out and center are 48 × 48, 16 px corners and 8 px vertical gap at the trailing edge, with 16 px outer gutter. The artboard overlaps center with the person panel. Reserve space above the panel in production so the whole center button is reachable. |
| Selected-person panel | x=16, y=682, 358 × 68 px, 28 px corners and 16 px from the shared bar. Initials tile 44 × 44 with radius 16. Name 15 px/700, copy 13 px. Profile button 44 px high in the reference, with a minimum 48 dp target on Android. |
| Navigation | The bar starts at y=766 and is 78 px high in the artboard. Use the existing stage 7 bottom bar and start rail. There is no separate dark or tablet Tree artboard. Derive dark colors from the tokens and use the stage 0 tablet rule to anchor the controls inside the diagram pane. |

Use the artboard's names and lineage in the comparison fixture. Preserve the engine's graph spacing, ordering, and marriage bonds. At comparable zoom, match visual weights and dimensions of equivalent elements. Allow Android text growth, real portraits and extra GEDCOM detail to change node sizes.

## 1. Capture the production baseline and restyle the diagram

Files — `app/src/main/java/app/familygem/main/DiagramFragment.kt`, `app/src/geni/java/app/familygem/geni/GeniDiagram.kt`, `app/src/geni/res/layout/geni_diagram_card.xml`, and diagram-scoped resources under `app/src/geni/res/`.

- [ ] Before editing, capture the production Tree from Home → Tree at 390 dp using a disposable Petrov fixture. Include Anna's parents and partner, biological Ivan, adopted Mary Ann, foster Sergei and the approximate dates shown in the reference. Add separate cases for an empty tree, a one-person tree, multiple parent families, a real portrait and a mixed-script name. Use the local tree fixture patterns in `PeopleFixtureTool` and the per-link lineage fixtures in `GeniLineageEditorTest`.
- [x] Apply the measured card and selection styling through `GeniDiagram` and the existing card layout IDs. Keep explicit min sizes and let measured height grow with wrapped text. Use scalable type and the existing `TreekinTypeface` for View text. Keep real photos, a missing-photo fallback, names, life dates, optional titles and deceased indicators. Feed the final dimensions into the existing node measurement pass before the engine computes geometry. Preserve minicards, marriage year/bonds, duplicate-link behavior and visible keyboard focus.
- [x] Use per-family GEDCOM lineage for the Adopted/Foster badges. Reuse the lineage interpretation from `FamilyOverviewModel` by giving the Tree renderer access to the same mapping. Resolve lineage against the node's displayed origin family so one person's lineage in a different family never affects this branch. Retain the graph's connector topology and existing exceptional line styles. Use distinct adopted and foster connector styles where the corresponding child edge can be identified without guessing from coordinates. Keep the text badges as the accessibility cue in all cases.
- [x] Resolve View colors through `TreekinPalette.current(context, dark)`. Keep print backgrounds and strokes legible and scoped to printing. Use diagram-specific resources so shared `person_border_*` drawables used by lists and merge screens keep their current behavior. Verify light/dark, wallpaper colors, 200% font, RTL text and the selected-node state. Use the existing wallpaper preference to update the visible Tree without losing selection or viewport.

## 2. Add Tree controls around the viewport

Files — `app/src/main/res/layout/diagram_fragment.xml`, `DiagramFragment.kt`, `app/src/main/java/app/familygem/main/MoveLayout.java`, and Tree presentation code under `app/src/geni/java/app/familygem/geni/`. Reuse People matching from `app/src/geni/java/app/familygem/geni/people/PeopleModel.kt`.

- [x] Build the Tree header and an accessible viewport control group. Keep the drawer hamburger reachable for secondary actions. Use the existing diagram overflow actions for Diagram settings, Export PNG and Export PDF. Match the artboard's 48 dp controls and spacing while reserving a distinct region above the person panel and shell. Mirror start/end placement in RTL. Keep the engine's existing graph orientation.
- [x] Implement **Find a person in the tree** as an in-Tree search over people in the open GEDCOM, including people beyond the current graph generation limit. Use `PeopleSearch.words` and the existing People name normalization where applicable. Select by person ID and re-read the record on selection. Route through `selectParentFamily` so choosing a person with multiple parent families retains the existing prompt, and center on the selected person. Dismissing search or the parent-family prompt keeps the current diagram and viewport. Show a no-results state and handle a result deleted while the search is open.
- [x] Wire **Zoom in**, **Zoom out**, and **Center on the selected person** to `MoveLayout`. Share scale bounds and pan clamping with pinch gestures, zoom around the viewport center and stop any active fling when using a button. Center keeps the current scale and reuses the geometry of the displayed fulcrum. Controls must remain clear of the shared bar or rail, IME, cutouts and the panel. Disable zoom at its limits and guard controls until the required geometry is ready.
- [x] Show the latest drawn fulcrum in the selected-person panel. Use real full name, portrait or initials, and available family summary derived from the GEDCOM. Leave missing counts or dates out of the copy. Open the existing `ProfileActivity` by the same `Memory.setLeader` route as the selected card. Keep normal card taps, long press, edits, relative actions, merge/delete restrictions, and marriage-to-Family navigation. Use a growing or stacked panel at large text.
- [ ] Make loading retain shared navigation and prevent actions against a stale graph. For an empty tree keep the existing add-first-person flow and hide the person panel and graph-only controls. A one-person tree still exposes Profile and the existing export actions. Switching tabs and returning preserves the selected person and usable viewport state. On rotation or width changes, resolve selection against current data and clamp the viewport to the new bounds.

## 3. Verify actions, parity, and export behavior

- [x] Add focused instrumentation coverage in proposed `app/src/androidTest/java/app/familygem/geni/TreeScreenTest.kt` using the local fixture. Verify search by name, a missing result, a multiple-parent choice, zoom bounds, center, selection and Profile. Verify an adopted/foster person linked to two families is labeled from the displayed family, and that Back from Profile returns to Tree. Keep `MainShellTest` in the focused run for picker and shared-navigation coverage.
- [ ] On a disposable emulator, enter Tree from the bar, from a person/profile action and on a wide window with the rail. Pinch, pan, use the three buttons, switch tabs, change font/appearance and rotate. Check that long and mixed-script names remain readable and controls are focusable and unobscured. Exercise the empty, one-person, multiple-family and larger fixture cases. Compare first draw and pan responsiveness on the same larger tree before and after the change, at the same viewport and zoom.
- [ ] Export a PNG and PDF from Tree and a PDF from Account. Open each file and check that it contains the full diagram with legible nodes and connectors and no on-screen controls. Verify the one-person and multi-person cases, cancel the picker, and switch tabs while an Account export is waiting for the diagram. A background Tree must never raise the picker. `ExportTest` covers GEDCOM and ZIP, so verify diagram PNG/PDF through the actual activity routes.
- [ ] Hand back the Chromium reference, Android baseline/final captures and an aligned overlay. Compare header, controls and panel independently of the graph layout, then compare node sizes, text baselines and connector weights on equivalent fixture nodes. Capture phone and wide rail, dark, 200% and RTL. Record intentional differences in proposed `tree-parity/README.md`, including the preserved drawer entry and repositioned controls. Resolve unexplained visible differences in comparable regions before recording any affected golden.

Run from the repository root with JDK 21, Gradle 9.9.0, Android SDK platform 37.2, and a disposable emulator with a fixture tree.

```bash
gradle --console=plain :app:assembleDebug :app:testDebugUnitTest :geni:testDebugUnitTest
gradle --console=plain :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=app.familygem.geni.TreeScreenTest,app.familygem.geni.MainShellTest
gradle --console=plain :app:verifyRoborazziDebug
```

If existing screenshot coverage changes intentionally, run `:app:compareRoborazziDebug`, review the diff, then run `:app:recordRoborazziDebug` and verify again. [Screenshot workflow](../../../.github/workflows/screenshots.yml)

Planning checks performed — rendered and measured the Tree iframe in Chromium, inspected the current diagram, shell and test entry points. Android baseline/final captures and Gradle runs are implementation checks.

## Status (2026-12-03)

Committed on `geni`: `1cee3fa` nodes, selection, canvas; `200a759` zoom, center, panel; `fd523ce` search; `cfe3c62` badges, round exports; then the tests and
`tree-parity/README.md` (differences recorded there). `TreeScreenTest` (10) and `MainShellTest` pass with the fixture tool's tree; unit tests and
`verifyRoborazziDebug` pass. Checked on the emulator: light, dark, 200% font, Arabic RTL, landscape with the rail, empty / one-person / two-parent-family trees,
PNG and PDF from Tree (file inspected), picker cancel.

Left unticked on purpose: no "before" capture of the old Tree (the first capture was already the restyled one), no real portrait case, no Chromium-vs-Android
aligned overlay; switching tabs and returning (selection and viewport) and an Account PDF export waiting while tabs change were not exercised; the
device pass (item 2 of section 3: pinch by hand, a larger tree's first-draw and pan timing, tablet window), wallpaper colors, TalkBack and Tab order. Not built:
distinct adopted / foster connector strokes (edges cannot be told apart without guessing; the badge is the cue).
