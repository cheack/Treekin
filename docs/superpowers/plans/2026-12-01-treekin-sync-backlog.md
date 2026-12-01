# Treekin Sync backlog

**Goal:** restyle the existing Sync backlog screen (**Sync with Geni**) to the **Sync backlog** artboard of [treekin-app-screens-review.html](treekin-app-screens-review.html), keeping the live queue, offline behavior and recovery actions.

## 1. Design reference

- [x] Artboard rendered in Chromium at 390 × 900 CSS px and measured (colors, type sizes, 16 dp gutters, 14 dp section gaps, 28 dp and 24 dp radii, 8 dp progress track). Android captured from the same fixture before and after: [sync-backlog-parity/](sync-backlog-parity/).

## 2. Layout in `GeniSyncBacklogActivity`

- [x] Still native Views in `:geni`; the Home and drawer entry points are unchanged and the header's Back button finishes the screen. Header, green summary card, amber attention cards, one grouped card **Changes to send** (sending and waiting rows) and one card per download, in the design's light colors and Home's dark colors (dark follows the app's Geni Light or Geni Dark appearance).
- [x] The summary is built from the live rows (`BacklogSummary`): waiting uploads, sending, running downloads, queued downloads and attention items are counted apart. **Offline** appears only when no network is connected (`offlineState`, registered before its first snapshot), **sign in** only when a change waits for the login; the two are shown apart, and "they go to Geni when you're back online" only when no login is missing. Nothing says a download is paused: the runner reports no pause. **Done today** is left out: finished work leaves the backlog.

## 3. Live queue behavior

- [x] Unchanged: lifecycle-aware `SyncBacklog.build` observation, cached target names, filtering of deleted or cleaning trees, no sync started and no network or login needed. Row views stay keyed (a row that changes kind, such as a waiting change that failed, gets a new view and the keyboard focus follows it), so progress updates keep the scroll position.
- [x] Operation labels, tree and target names and the reasons (crop hold, photos off, retry, interrupted add) are kept; sending, downloading and queued downloads stay distinct; progress is indeterminate where no total is known; loading, empty and unreadable states are separate.
- [x] Attention cards of failed changes open the Geni account screen (retry, dismiss and the retry warning for adds live there); a conflict card opens the Conflict screen ([2026-12-01-treekin-conflict.md](2026-12-01-treekin-conflict.md)).

## 4. Verification

- [x] On the emulator: light, dark, 320 dp wide with font scale 1.6, Arabic RTL, airplane mode signed out, empty; with the screen open a download advanced and a change moved from waiting to attention without resetting the list; a tap on an attention card opened Geni account and Back returned.
- [x] `gradle --console=plain :app:assembleDebug :geni:testDebugUnitTest --tests 'app.familygem.geni.backlog.SyncBacklogTest'` passes (two new tests for `BacklogSummary`).

### Differences from the artboard

- **Copy:** the section is **Needs attention** (failures and conflicts, not only choices) with the old hint under it, saying where a tap leads. Rows show the operation and the tree name; waiting rows show a short word at the end (**Waiting**, **Sending**, **On hold**, **Retry at 14:05**, **Sign in**) and the long reason below. The download title is the operation, without the artboard's "3 generations".
- **Live data:** the artboard's summary has two subtitle lines because it is offline; the capture is online, so it shows the counts instead. The conflict card says what the queue knows (changed on Geni meanwhile), not which field changed. Names come from the jobs, not the mockup.
- **Accessibility:** the Back button is 48 dp (artboard 44 dp) and its icon stays where the artboard puts it; rows grow with larger text instead of keeping a fixed height.
- **Android insets:** the status bar and the system navigation bar sit above and below the artboard's area.
- **Typeface:** the artboard uses Roboto Flex; Android draws the system Roboto at weights 600 to 750.
- **Deferred:** **Done today** (needs a completion history, a separate enhancement).
