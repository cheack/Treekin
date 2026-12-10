# Modern UI roadmap

**Goal:** Treekin looks and feels like its own modern Android app. The screens people use most are rebuilt as Geni-native code with a current design. The hard, generic parts of Family Gem stay underneath.

**Approach (decided 2026-11-26):** keep the fork and replace screens one at a time, rather than rewriting. Kept from upstream: the tree diagram engine (`gedcomgraph`, `DiagramFragment`), GEDCOM dates and their editor, media (picking, cropping, zoom), export (GEDCOM, ZIP, PDF, PNG), notifications and translations. Rebuilt: Home, profile card, editor, relatives and family, people and search, account screens.

## Where design is in 2026 (checked 2026-11-26)

- **Material 3 Expressive** is Google's current design language. It extends Material 3 with expressive color, shape morphing (`MaterialShapes`), physics-based motion (`MotionScheme`) and bolder type, and it matches Android 16's system UI. In Compose, `MaterialExpressiveTheme` replaces `MaterialTheme`. Compose Material 3 1.4.0 is stable and 1.5.0 is in beta (2026-10), and most expressive APIs only arrive in 1.5.
- Common themes in 2026 app design: content-first, uncluttered screens; large photos; dark mode; gestures and predictive back; edge-to-edge; accessibility (large text, contrast); modular "bento" layouts; restrained translucency.
- Sources: [Material 3 in Compose](https://developer.android.com/jetpack/compose/themes/material3), [Compose Material 3 releases](https://developer.android.com/jetpack/androidx/releases/compose-material3?hl=en), [Androidify sample](https://android-developers.googleblog.com/2025/05/androidify-building-delightful-ui-with-compose.html), [2026 trend roundup](https://muz.li/blog/whats-changing-in-mobile-app-design-ui-patterns-that-matter-in-2026/). Stage 0 checks m3.material.io directly before deciding.

## Principles

- **One tree, Geni only:** there are no local trees left to keep upstream's screens for, so a rebuilt screen replaces the upstream one everywhere. The upstream screen remains reachable only for what the new one doesn't cover yet (expert details, sources, notes).
- **Treekin owns its UI:** keep new UI code in `app/src/geni` and let the existing activity routes host it. Treat `MainActivity` as Treekin's shell and keep its entry point. Register changes to inherited files in `geni/UPSTREAM-HOOKS.md`. Prefer one route per screen and shared integration points for tree saves, sync and other reusable behavior.
- **Jetpack Compose** for new screens, mixed into the existing Views app (`ComposeView`) until the shell is replaced.
- **Same data and save path:** screens read the GEDCOM person and the Geni link snapshot through ViewModels, and save through `TreeUtil.save`, so the sync hook and upload queue stay unchanged.
- **Design before code:** every screen is mocked up and approved before it is built.
- **Original look goes:** the Appearance setting (Original / Geni Light / Geni Dark) becomes Light / Dark / System, with an optional "colors from wallpaper" (dynamic color) if the design keeps it.

## Stages

### 0. Design direction and design system

What comes out: an approved look for the app, as a design system plus mockups of the main screens, before any code.

**Review in progress, not approved:** [Stage 0 review draft](2026-11-29-treekin-stage-0-review.md), [app screens](treekin-app-screens-review.html), and [core screens](treekin-core-screens-review.html). The local exports correct event-description copy. The review records proposed tokens, navigation and screen states, plus outstanding validation and mapping work. Record the approved version and deferred decisions here after review.

1. **Research** (a short written brief):
   - read the Material 3 Expressive guidelines (m3.material.io): color, type, shape, motion, components;
   - look at how genealogy apps organize a person, a family and a tree: FamilySearch Tree, MyHeritage, Ancestry, the Geni site and app. This is for information architecture only; their look, names and assets are not copied;
   - decide the questions below.
2. **Decisions** (recorded in the stage plan):
   - Brand palette or dynamic color, or both (brand by default, wallpaper colors as an option).
   - Typography (a single variable font, or Roboto Flex as Expressive suggests) and the shape scale.
   - Navigation: a bottom bar (Home · Tree · People · Account) replacing the drawer, or a navigation rail on tablets.
   - Density and photo style (round portraits, cover photo on the profile).
   - Compose Material 3 1.5 (expressive APIs, beta now and probably stable by the time code starts) or 1.4 stable with Material 3 only.
3. **Design system in Claude Design:** a Design System artifact (claude.ai, type "Design System") with color tokens for light and dark, type scale, shapes, spacing, elevation, motion tokens, and the core components: person row, person card, fact row, section header, photo tile, the "synced / waiting / conflict" sync badges, empty states.
4. **Mockups in Claude Design:** a Design canvas artifact (type "Design") with artboards for Home, Profile, Edit profile, Family / relatives, Tree (restyled cards), People / search, Login and onboarding, Sync backlog, Settings, in light and dark, phone and tablet. You review them in the browser, comment on them, and the next pass changes them.
5. **Approval:** the mockups and tokens are frozen as v1. Later changes go through the design artifacts first.

### 1. Foundation

What comes out: Compose in the app, the theme built from the design tokens, and the test setup, with no visible change yet.

- Compose BOM and the Kotlin 2.3 Compose compiler plugin in `app/geni.gradle`; Material 3 version from stage 0.
- `TreekinTheme` (colors, type, shapes, motion) generated from the design system's tokens; light, dark, optional dynamic color; edge-to-edge and predictive back.
- Shared components from the design system as composables in `app.familygem.geni.ui.components`.
- Screenshot tests (Roborazzi or Paparazzi) for components and screens in light, dark, large font and RTL; Compose UI tests for flows.
- A `ScreenHost` that puts a composable screen into the existing `MainActivity` / fragment back stack, so the drawer and Back keep working until stage 7.
- `GeniAppearance` is reduced to the new setting, and the old palette overlays are removed after the last View screen that needs them is gone.

### 2. Home

Home is already fork code: port it to Compose and the new design first. It's the lowest-risk way to prove the stack.

- Sections from the mockup: upcoming birthdays and anniversaries, recent changes, sync status at a glance.
- Checked on the emulator: light/dark, large font, rotation, Russian.

### 3. Profile card

**Done 2026-12-02** (committed directly, no PR): a Compose card hosted by `ProfileActivity` instead of a new route, see [profile-parity/README.md](profile-parity/README.md). Open: RTL and landscape checks.

Replaces `ProfileActivity` for people of the tree.

- Header with portrait and cover, name, lifespan, sync badge; key facts; family (parents, partners, children) as person rows; photos; "On Geni" data (from the full-editing roadmap, stage 4).
- Actions: edit, add relative, photos, keep offline, delete (existing Geni flows reused).
- Notes, sources and other GEDCOM details open the upstream detail screens (kept).
- Hook: wherever upstream starts `ProfileActivity`, one line routes to the new screen.

### 4. Edit profile

**Done 2026-12-02** (committed directly, no PR): `EditProfileHost` puts the Compose form in `PersonEditorActivity` for a Geni tree, and
`EventEditorHost` the event editor over `EventActivity` for synced facts; the rules moved into `ProfileDraft`/`EventDraft`/`DateDraft`.
See [edit-profile-parity/README.md](edit-profile-parity/README.md).

Replaces `PersonEditorActivity` and the event screen for synced facts.

- Sections from the mockup (Names, Life events, About, Privacy), editing in place or in sheets; date entry reuses upstream's date parser and a new picker UI.
- Same rules as PR #34's `GeniProfileEditor` (only changed fields, validation, legacy records), which move from View binding to a ViewModel and keep their tests.
- The fields added by the full-editing roadmap (built first, in the old form) move here with their tests.

### 5. Family and adding relatives

Replaces the family card and the add-relative flow.

- Family view (couple, marriage and divorce, children), add parent / partner / child / sibling with the new editor, adoption and foster (full-editing stage 5).
- Linking an existing person and the multiple-marriages choice keep upstream's logic underneath.

### 6. People and search

Replaces the persons list.

- Search with filters (name, surname, place, years), sorted lists, alphabet index; optionally Geni's `profile/search` for people not yet on the device.

### 7. App shell and remaining screens

**Done 2026-12-03.** The app shell, login, account, sync backlog, conflicts, Settings and About are in place. Follow-up `3aeb58f` covers picker mode, Media menus, background diagram export and refreshed Expert mode actions. [Stage 7 plan](2026-12-03-treekin-stage-7-app-shell.md)

- New navigation shell (bottom bar or rail) replacing the drawer `MainActivity`; deep links from notifications.
- Login and onboarding, Geni account, Sync backlog and conflicts, Settings, About.
- After this the upstream drawer and the hidden trees list only remain as fallback code.

### 8. Tree view restyle (built 2026-12-03, device pass open)

- Keep the shipping Tree and its shared navigation. Use stage 10 to test finding a person, navigating a dense tree, recentering and exporting. Use observed friction to decide whether to schedule a targeted Tree fix.
- Keep the proposed cards, connectors and controls as [design reference](2026-12-03-treekin-stage-8-tree-view.md).

### 9. Tablet and foldable layouts

- Schedule after device verification.
- Add People list-detail using the existing People and Profile surfaces. Keep People selected while viewing a profile. Restore the list's search, selection and scroll on Back or when resizing into a single pane.
- Done 2026-12-10: People list-detail through activity embedding (`ProfileSplit`): from 840 dp wide and 480 dp tall the Profile opens beside the main screen, which keeps its rail, a 380 dp list and the selected row (primary container, selected for TalkBack); one pane below that, at large text when a pane would drop under 320 dp × font scale, or across a horizontal fold; a vertical fold sets where the panes meet. Search, filters and scroll stay since the list never leaves the screen; the selection survives the activity being made again. A Profile opened from the Tree or Home opens beside it too. Checked on the Pixel Tablet emulator (landscape split, portrait one pane, Back) and the phone (unchanged). Later the same day: Edit profile always takes the whole window (its event pane beside the form as on the TabletEdit artboard; drafts and the open event kept through portrait and back); Account, the sync list and Home keep a centered 720 dp column, sign-in 480 dp; the Profile's sections 720 dp under a full-width header and its photo grid adaptive (four columns in the pane); dialog buttons in the palette's green instead of the old orange. Pixel Fold emulator: the split when unfolded (476 + 365 dp), one pane folded, and back with the selection; a crash on unfolding over a profile fixed in upstream's profile page. Then: Home in two columns from 776 dp of feed (two 360 dp columns × font scale and a 24 dp gap, together at most 1200 dp), coming up at the start and recent changes at the end with level titles, under a full-width attention banner; one readable column when either side would be empty (checked on the Pixel Fold at a lower density; at its own 745 dp of feed it stays one column). The Family and media lists fit the 800 dp pane on the tablet as they are (media four columns). Half-opened Fold: book posture splits at the hinge, tabletop gives one pane, no crash. Fixed after: a profile without relatives or media says so under the Family and Photos headers, and the media list says "Not on this device yet".
- Use the reviewed 840 dp threshold and minimum 320 dp per usable pane. Check the existing Edit profile event pane against the tablet artboard and preserve unsaved drafts when the window changes. [Stage 0 adaptive layout and artboards](2026-11-29-treekin-stage-0-review.md)

### 10. Modern UI device verification (next)

- Close the pending TalkBack, RTL, landscape and 200% text checks recorded in the parity notes. Cover Tree, the shared shell, the new editors and the remaining fallback paths. Check light, dark and wallpaper contrast where those screens expose wallpaper colors.
- Check Back and keyboard traversal across the drawer, pickers and detail screens. Exercise offline, sync backlog and conflict recovery on disposable fixtures. Record startup and large-Tree responsiveness on the current shipping UI as a baseline for future changes. [Device verification plan](2026-12-03-treekin-device-verification.md)
- First pass recorded 2026-12-03 (results in the plan). Still open there: Edit profile / Relative / Family on a Geni tree, signed-out Account, backlog and conflict fixtures, TalkBack, switching tabs while Account's PDF waits.
- Third pass 2026-12-10 (results in the plan): 200% text, RTL and the keyboard on the shell, Profile, Edit profile and drawer; four fixes (Tree badge in RTL, Escape closes the menu, keyboard reach on the Profile card and the event editor). Timings match the baseline. Account's PDF on a 6,826-person tree: switching tabs while it draws passes, a crash on returning from the save dialog fixed. Left: TalkBack by ear.

#### Device pass follow-ups (2026-12-03)

Found in the first device pass; each row of the [results table](2026-12-03-treekin-device-verification.md#device-pass-2026-12-03) has the reproduction.

- [x] Drawer: with advanced tools on, the last item (Settings) sits under the 3-button navigation bar and cannot be reached; pad the list for the navigation bar. Gone with the Compose drawer (checked on the phone 2026-12-10).
- [x] Drawer: the selected row uses the old orange accent; take the selection colors from the Treekin palette. Gone with the Compose drawer (checked on the phone 2026-12-10).
- [x] Status bar: crimson (upstream `primary_dark`) above Home, People and Account; take it from the palette (likely the framework `colorPrimaryDark` read by `DrawerLayout`). Gone with the Compose drawer (checked on the phone 2026-12-10).
- [x] Account's "Export the tree as PDF": cancelling the picker leaves the user on Tree instead of Account (c7b40ca; checked on the signed-in tablet 2026-12-10: one Back from the picker shows Account).
- [x] Tree: the zoom and center buttons cover cards at the trailing edge; leave room for them or let the diagram pan clear of them.
- [x] Keyboard focus indicator is faint on People rows and the add button; make it clearly visible.
- [x] Tree did not follow wallpaper colors chosen on another page (fixed in `d5467ce`).

#### Owner requests (2026-12-03)

- [x] Main menu (drawer): remove Notes.
- [x] Main menu: redesign it in the Treekin style (palette, type, what it holds next to the bottom bar or rail).
  Done 2026-12-03 on the owner's implementation plan (Compose `MainDrawer` in `DrawerLayout`, `MainShellTest`, goldens `drawer_*`). It differs from the first design below: Save and Revert (overflow) stay while Auto save is off; Home/Tree/People/Account are listed only where no bar or rail shows (pickers, Families, Media, Tree settings); Go to tree root on the Tree; Sync backlog stays; the tablet rail does not expand into the menu; no About row (it is in Settings).
  First design (2026-12-03) on the canvas page ["Main menu"](https://claude.ai/artifact/8aAr3fXFUMUbN1oikZEuGv#page-menu): phone light and dark, tablet.
  - Phone: a modal drawer that holds only what the bottom bar lacks. A tree card on top (tree mark, name, people count, sync status); "In this tree": Families, Photos and documents (with counts), Tree settings; then Settings and About Treekin. No Home/Tree/People/Account rows, no tree photo header, no Switch tree, no Save (every tree is a Geni tree).
  - Selected row in the palette's secondary container (fixes the orange selection); the list keeps clear of the navigation bar.
  - Tablet: the 96 dp rail expands to 300 dp into the one menu (tree card, Home, Tree, People, Account, "In this tree", Settings and About at the bottom) and pushes the content aside; a button folds it back.
- [x] Remove the toolbar above Home, People and Account; each page already has its own title, and the drawer stays reachable another way (a menu button before each title, and the Tree's own).
- [x] Remove the "Create Geni tree" button: after login, import the user's Geni tree (or create it) automatically.
- [x] Remove the "Show advanced tools" switch and what only it shows (sources, repositories, submitters, extra exports), or decide which of them stay for everyone. All removed; records and pickers stay.
- [x] Birthday reminders: an on/off switch in Settings too (today the switch is on Account; Settings only has the time).
- [x] Tapping a person in the Tree always opens the new Edit profile form, also on a tree that is not a Geni tree (today the new form covers Geni trees only and others get upstream's editor).
- [x] Remove "Set as root" from the Profile menu. The root stays as data: the Geni import sets it to the user's own profile and uses it to tell a finished import.

## Cross-cutting

- **Accessibility:** TalkBack labels, 200% font scale, contrast, touch targets; part of each screen's checks.
- **Adaptive layouts:** list-detail on tablets and foldables (people list + profile side by side).
- **Translations:** new strings in English and Russian first. Upstream's translated strings are reused where the meaning is the same, and the other 37 languages get a translation pass before a public release.
- **Performance:** startup and scrolling of large trees measured with Macrobenchmark before and after each screen.
- **Upstream merges:** keep the weekly trial-merge CI. If merges repeatedly require substantial reconciliation in screens Treekin owns, bring over individual fixes for the shared code. [Trial-merge workflow](../../../.github/workflows/upstream-check.yml)

## Order with the full-editing roadmap

The full-editing roadmap came first in the existing screens, followed by modern UI stages 1–7. Stage 0 designs cover the full-editing fields and actions. Device verification (stage 10) is next, then adaptive layouts (stage 9). The Tree restyle (stage 8) is deferred.

Design so far, on the [Treekin UI directions](https://claude.ai/artifact/8aAr3fXFUMUbN1oikZEuGv) canvas: the page "Directions (A vs B)" compares A "Expressive" (Material 3 Expressive) with B "Quiet" (minimal). **A was chosen.** The page "Core screens (A)" has the first full set with every future field: profile, edit profile, event editor (date ranges, structured place, description), name in another language, family (adopted and foster children), add a child (relationship, email at creation, privacy), photo details and tags, photos / documents / videos, and the more-actions sheet (merge, follow, project). The page "App screens (A)" adds Home, people and search, tree, sign in with Geni (following Geni's branding rules: "Log in with Geni", own colors, a slot for the official Geni logo linked to geni.com and smaller than Treekin's, the not-endorsed disclaimer, privacy policy and terms links), sync backlog, a conflict, account and settings, dark Home and Profile, and two tablet layouts (people list with profile; editor with the event beside it). The page "Main menu" has the drawer on a phone (light, dark) and the expanded rail on a tablet. Still to do in stage 0: the design system artifact (tokens and components) and approval.

Each stage gets its own detailed plan (tasks, tests, emulator checks) before work starts.
