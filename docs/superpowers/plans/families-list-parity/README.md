# Families list vs Android

Reference: artboard `project/app/Families.dc.html` (390 x 900) of the Treekin UI directions canvas.
Android: `FamilyListScreen` (Compose) in `app/src/geni/.../geni/families/`, hosted by `FamilyListFragment` on the `R.id.menu_families` drawer entry.
Before: upstream `FamiliesFragment` + `FamiliesAdapter` + `families_item.xml` (card rows, toolbar title and search/sort menu). They stay in the tree, unused (one GENI-HOOK in `MainActivity.fragments`, listed in `geni/UPSTREAM-HOOKS.md`).

## Mapping of the artboard controls

- Header: drawer button, "Families" (34/750), search button. The search button opens the pill search field (same rules as before: every word, names and facts, ID in expert mode); it closes and clears the query. Only with 2 or more families, as upstream.
- Chip **All N**: the total count of the tree (always on). Chip **Sort**: menu with Surname, Number of members, and ID in expert mode; the same choice twice turns the direction.
- Rows: paired 44 dp portraits (overlap 14 dp, dashed circle for a missing partner), title "A and B", subtitle "Married after 1958 · Tula · 3 children" (the divorce when the family has one), chevron, the sort value at the end. Tap opens `FamilyActivity`; long press: Edit ID (expert) and Delete with the old confirmations.
- No way to add a family from this list (decided by the owner): no New family button. A family is made from a person's profile.
- Sort stores the order (`TreeUtil.save(false)`, Save action with Auto save off) only when the result holds every family; otherwise it is a view.

## Intentional differences

- Not built (need new data or a new operation, to decide separately): the **New family** button, chips **With children** and **Needs attention**, the Conflict/Waiting badges on rows, the "1 empty family is left" banner with **Delete it**.
- Child names are not shown (the artboard shows only the count); they are in the row's accessibility description and are searchable.
- A family with children but no partner is titled with the children's names; the subtitle says "Parents not added".
- 200% text: rows grow, portraits stop overlapping. Touch targets 48 dp. RTL mirrors by start/end.
- Initials of the first portrait are partly under the second one, as in the artboard, with the app's font a little wider.
- System bars are real; the title sits under the status bar.

## Checked

- Unit: `FamilyListModelTest`; goldens `families_screen_{light,dark,large_text,rtl}.png` (`FamilyListScreenshotTest`).
- Instrumented (`am instrument`): `FamilyListTest` (10: list, multi-word search and clearing, zero results, both directions of each sort, stored order after a full and a partial sort, expert ID sort and search, row tap + Back history, no add button, Delete cancel and confirm on empty and populated families, Edit ID, no Edit ID in normal mode); `MainShellTest` and `GeniFamilyCardTest` still pass.
- Not checked: wallpaper palette on device, TalkBack by ear, tablet rail, drawer route from a picker on a real device beyond `MainShellTest`.
- `verifyRoborazziDebug` fails on the 6 `drawer_*` goldens: they predate this change (commit 01d2d31 removed Tree settings from the menu); not re-recorded here.
