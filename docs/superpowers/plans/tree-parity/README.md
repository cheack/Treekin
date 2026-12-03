# Tree ("Tree") vs Android

Reference: the "Tree" artboard (390 x 844) of [treekin-app-screens-review.html](../treekin-app-screens-review.html), measured in the
[stage 8 plan](../2026-12-03-treekin-stage-8-tree-view.md).
Android: the production Tree on the Pixel 8 emulator forced to 390 dp (`wm size 780x1688`, density 320), fixture `TreeFixtureTool`
(`app/src/androidTest/.../geni/TreeFixtureTool.kt`, a throwaway local tree with the Petrov lineage built by `TreeFixture`;
`-e treeHold <s>`, `-e treeMulti 1`, `-e treeMode empty|one`, `-e treeLong 1`, `-e treeSelect I6`).
Before: horizontal 232 x 100 dp cards tinted by sex, an orange glow and add button, white icons over a radial gradient.
Screenshots are not kept in the repo. The Tree has no Roborazzi golden: it is a View hierarchy drawn by the graph engine.

## Design of the code

- `GeniDiagram` (colors, shapes, fonts of nodes, canvas, glow, badges, exports) and `geni_diagram_card.xml` (min 110 x 72 dp, grows with text;
  `RoundImageView` clips the portrait on the canvas, so it is round in PNG and PDF too). Every color is a `TreekinPalette.current` role.
- `TreeChrome` (zoom in, zoom out, center, the selected-person panel, the search button) and `TreeSearchDialog`, both added to the fragment's
  root outside `diagram_box`, so exports never include them. `MoveLayout` got `applyScale` (shared by pinch and buttons), `zoomBy`, `canZoomIn/Out`,
  `onScaleChanged`. All hooks are in `geni/UPSTREAM-HOOKS.md`.
- Adopted / Foster badges: `FamilyOverviewModel.lineageIn(child, familyId)` with the family the card hangs from (`PersonNode.origin.spouseFamily`),
  the same mapping as the Family card. A child adopted in one family and foster in another shows the badge of the family on screen.

## Matched

- Node: white surface, 18 dp corners, 1 dp outline, name 14 sp / 700, dates 12 sp secondary, 10 dp padding, min 110 x 72 dp; two-line names and
  badge nodes grow (the artboard's 80 and 88 px nodes).
- Selected node: primary container, 3 dp primary border, 22 dp corners, name 750; the halo is the palette primary.
- Canvas is `background`; connectors are `outlineStrong` 2 dp; icons `onBackground`.
- Controls: 48 dp, 16 dp corners, 8 dp gap, 16 dp from the trailing edge, above the panel (a column, so the center button is never under it).
- Panel: 28 dp corners, 44 dp tile with radius 16, name 15 sp / 700, copy 13 sp, Profile button 48 dp high, 16 dp from the shared bar.
- Dark, 200% font, Arabic (RTL), landscape with the rail, empty and one-person trees, PNG and PDF export (light palette, no controls).

## Intentional differences

- The drawer hamburger and the overflow menu (Tree view settings, Export PNG, Export PDF) stay at the top corners; search sits beside the overflow
  button. There is no large "Tree" title: the shared bar already names the page.
- Controls are in a column above the panel at the trailing edge instead of floating over it, and they overlap the diagram (it pans under them).
- Connectors stay the engine's: one style, no accent line to the selected person and no separate adopted / foster stroke (the text badge is the cue,
  edges cannot be told apart without guessing from coordinates).
- Sex tint is gone (the artboard has plain nodes); the deceased cue is the corner band, light on dark.
- Real portraits and initials-less silhouettes stay on nodes; the artboard has text only.
- The panel's copy is "dates · N children"; it wraps at large text instead of truncating.

## Not verified

Wallpaper colors, TalkBack by ear, hardware Tab order, tablet two-pane, a tree of hundreds of people (first draw and pan before/after).
