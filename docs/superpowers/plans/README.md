# Geni sync roadmap

Design: [2026-11-16-geni-sync-design.md](../specs/2026-11-16-geni-sync-design.md).
Each stage gets its own detailed plan with a step checklist; steps are ticked (`- [x]`) as they are done and committed.
The items under each stage are the deliverables; the stage's plan breaks them into tested steps.
See the [progress log](#progress-log) at the end for what landed when.

## 1. API client and login

Plan: [2026-11-16-geni-1-api-login.md](2026-11-16-geni-1-api-login.md)

- [x] Config from `geni.properties` (`geniAppId`, `geniHost`, `geniRedirectUri`); no client secret in the app
- [x] Rate limiter driven by `X-API-Rate-Limit` / `X-API-Rate-Remaining` / `X-API-Rate-Window`
- [x] OAuth mobile flow: authorize URL and redirect parsing (token, denial)
- [x] Encrypted token store; API client with bearer token, 401 and 429 handling
- [x] Login screen and "Geni account" item in the trees menu (hook in `TreesActivity`)
- [x] Manual check on the sandbox: login, cancel, redirect scheme, real token lifetime

### Deferred from the stage 1 review

- [x] Make OAuth `state` mandatory once it is confirmed that Geni echoes it (`OAuth.parseRedirect` refuses a redirect without the pending state, for a denial too)
- [x] "Session expired, log in again" message after 401 or expiry; clear an expired token from the store (`geni_session_ended` on the login screen, also when the Account page hands off; a login with a refresh token is renewed instead, 2026-12-10)
- [x] Show `geni_login_failed` and the code instead of the raw Geni error body (`geni_login_refused`, also for an OAuth `error`, 2026-12-10)
- [x] Handle no browser (`ActivityNotFoundException`) on login: the login runs in the app's own page (`GeniWebLoginActivity`), no browser needed; links out of it show a message when no browser is installed
- [x] Fall back to the profile ID when the name is empty (`accountName`, 2026-12-10)
- [x] Keep the status message on rotation; avoid a second profile request on rotation (state retained in `GeniLoginViewModel`, checked on the emulator 2026-11-23)
- [x] Log out also calls `/platform/oauth/invalidate_token`: not possible. Geni's docs (read 2026-12-10) require the app's client secret and a POST for `validate_token`, `invalidate_token` and `revoke`; Treekin is a public client and never ships the secret. Logout removes the login from the device; the user can revoke the app in Geni's account settings
- [x] Token store off the main thread; thread-safe `Geni.client` cache; cancellable HTTP calls (2026-12-10: the store file opens once per process, warmed on a background thread at launch; reads cancel their call, writes are seen through)
- [x] Lower-case the redirect scheme; escape `geni.properties` values in `buildConfigField` (2026-12-10)
- [x] Tests: 429 waits a window, 429 then 429 fails, `X-API-Rate-Remaining: 0` delays the next call (`GeniClientTest`, 2026-12-10)
- [ ] Check on the sandbox: token alphabet (`+`), HTTP code for a revoked token. 2026-12-10 (`GeniSandboxTool -e geniTokenShape 1 -e geniBadToken 1`): access and refresh tokens are 40 letters and digits, no `+` or other punctuation, the access token lasts 24 h; an altered token gets HTTP 401 `{"error":{"type":"OAuthException","message":"Invalid access token"}}`. After the owner revoked Treekin's access on Geni (2026-12-10, 14:50), the stored token still answered 200 to `user` and `profile` a minute later (`-e geniBadToken same`): revoking did not end the login at once, and Geni's own list of authorized applications shows none ("You have not authorized any applications on Geni"), so a user cannot end this login on Geni; the revoked-token code and the session-ended line are still unseen: check again once the token expires (24 h after sign-in), when the client renews or clears it 2026-12-24: two weeks after sign-in the client renewed the login by itself on the emulator; the revoked-token code and the session-ended line are still unseen

## 2. Read path

Plan: [2026-11-16-geni-2-read-path.md](2026-11-16-geni-2-read-path.md)

- [x] Sandbox exploration: real responses of `profile`, `immediate-family`, `union`; dates and locations format
- [x] Show Geni profile photos (`mugshot_urls`) in FamilyGem media; upload new photos (`profile-X/add-photo`) (done in stage 6, Photos)
- [x] Room database in `:geni`: Geni tree marker, ID mapping (GEDCOM ID ↔ Geni ID), snapshots
- [x] Mapping Geni → GEDCOM: profile → `INDI`, union → `FAM`, `_GENI_ID`, standard fields, `_GENI_*` for the rest
- [x] Create a Geni tree from the logged-in user's profile (entry in the trees list, root = own profile)
- [x] Lazy load: opening a person fetches `immediate-family` and merges it into the cache (hook in person card or diagram)
- [x] Edge people marked as not fully loaded; opening them triggers a fetch
- [x] Background prefetch within N steps of the root (N = 3, setting), WorkManager
- [x] "Keep offline" action: download a person's branch to a chosen depth
- [x] Measure size and time of a radius-3 prefetch and of saving a large cache JSON

### Deferred from the stage 2 review

- [x] Read and save links inside the tree lock, or merge flags, so overlapping loads do not reset `fullyLoaded`/`loadedAtMillis` (a per-tree lock in GeniLoader around read, merge and save)
- [x] "Keep offline" only for Geni trees and when logged in (no Geni actions outside a Geni tree; signed out, it opens Sign in)
- [x] Partners with a known gender first, so an unknown-gender partner cannot cause two `HUSB`
- [x] Catch Room errors in the person-open path and in `GeniLoader.load` (the loader already turns them into a failed load; the card's link read now logs and keeps the cached card)
- [x] `NonCancellable` around save and links after the merge block (the locked block runs to its end)
- [x] Thread-safe `Geni.client`; `treeExists` on the main thread (the client was already created once under a lock; treeExists and rootOf now read a copied array)
- [x] Shared file lock with upstream saves of `N.json` (already in place: every write of N.json goes through TreeUtil.saveJson and its per-tree lock, the Geni host included)
- [x] Create the Geni tree outside the login screen's scope, so leaving the screen cannot leave a half-made tree (already in place: GeniLoginViewModel.create runs the setup under NonCancellable once it holds its lock, and the next sign-in finishes an interrupted one)
- [x] `refreshData` (generation count) off the main thread for large trees; measure a tree of about 5000 people (measured 2026-12-10 on the emulator with 6,826 people: generations 18-39 ms, media 14-46 ms, settings write 1-4 ms, so 35-90 ms per load; kept on the main thread, where Global.gc is safe to walk)

## 3. Write path

Plan: [2026-11-17-geni-3-write-path.md](2026-11-17-geni-3-write-path.md)

- [x] Hook in `TreeUtil.saveJson`: signal that a Geni tree was written
- [x] Diff of the whole tree against snapshots, with a hash per record
- [x] Upload queue in Room; job types: update profile, add child/parent/partner (a sibling is a child of the parents' union), update union
- [x] Mapping GEDCOM → Geni for uploads; local-only data (sources, notes, extra events) never uploaded
- [x] People created offline: later jobs refer to them by GEDCOM ID, resolved to the Geni ID when they run
- [x] Queue runner: order, rate limit, retries with back-off (in-process, not WorkManager: upstream cancels all work on save)
- [x] Permanent failures kept and shown to the user (list of failed changes)

### Deferred from the review of PR 1 (Tasks 1–4)

- [x] Real round-trip test: upload params → simulated Geni profile → `ofSnapshot` equals the local projection (RoundTripTest: 17 kinds of edit settle after one upload against a simulated Geni)
- [x] `FamilyMerger`: clear `verifiedHash` when the snapshot changes (CodeRabbit, PR 1)
- [x] `parseDate`: reject days that do not exist in the month (31 FEB); Julian leap years up to 1582
- [x] Name text after the closing slash ("Ivan /Petrov/ Jr") is invisible to sync (read as the suffix when the name has none)

### Deferred from the review of PR 2 (Tasks 5–7)

- [x] A new person in two families is added through one; the other relation stays local without notice (Geni has no call to link existing profiles): show it to the user (Home shows "Added to Geni; another family stays on this device only" on the person)
- [x] `Uploader.refreshSnapshot` read-modify-write can overwrite a loader's link write made at the same time (`fullyLoaded`, `loadedAtMillis`)
- [x] A load of a profile added without a snapshot applies every Geni field (`FamilyMerger` with `previous = null`) and can overwrite a local edit not uploaded yet (CodeRabbit, PR 2)
- [x] A person deleted during the add request whose GEDCOM ID is reused at once gets the new link and tag (CodeRabbit, PR 2) (covered by the add identity: linkedAddDoesNotTagAReplacementWithTheSameGedcomId)
- [x] When the tag write after an add fails and the person is renamed, the record is ambiguous and its edits are not uploaded: show it to the user (CodeRabbit, PR 2) (covered by the add identity: a resumed add tags the renamed person (aResumedAddRefreshesTheMissingUnionAndKeepsTheRenamedPerson); a mismatch fails the job, shown under Needs attention)

### Found in the sandbox check (Task 10)

- [x] No check with a 4xx from Geni on the phone (the sandbox tree has no profile the user cannot edit); covered by unit tests only 2026-12-24: `profile-1/update` through the app's client on the emulator is refused by the sandbox with 403 "Access Denied"; a real 4xx through the upload queue is still covered by unit tests only; checked the same day: a queued edit sent to a profile the user cannot edit was refused with 403, shown as "Not uploaded, Access Denied" in the sync list, refused again on Retry without a loop, and sent by Retry all once it could be
- [x] The network watch resumes uploads as soon as Android reports a network; DNS may not be ready yet, so the first try can still back off (the watch now asks for a validated network, so it fires after Android checked the connection)

### Deferred from the review of stage 4 PR 1

- [x] A death or divorce cleared on Geni removes the local fact with its notes, sources and media (an emptied DEAT or DIV would still mean dead or divorced); other events and occupation are emptied instead (the fact still goes, its notes, sources and media move to the person or family)
- [x] Links without a snapshot made by builds before stage 4 (only a hash of what was sent) keep the fill-empty-fields rule on loads: a field cleared locally after such an add comes back from Geni. New builds store what was sent as the snapshot instead (not applicable: no build before this one was published, so no such data exists)

Moved out of stage 3: photo upload goes with "Show Geni profile photos" (stage 2); delete profile goes with the delete rules (stage 5).

## 4. Refresh and conflicts

Plan: [2026-11-17-geni-4-refresh-conflicts.md](2026-11-17-geni-4-refresh-conflicts.md)

- [x] Refresh on open: fetch current Geni version, update cache and snapshot when nothing is pending
- [x] Daily refresh of radius N on an unmetered network
- [x] Refresh updates only Geni-mapped fields; local-only data is kept
- [x] Conflict check before upload using `updated_at`; paused job when someone else changed the profile
- [x] Conflict screen: both versions, choice per field (based on `share/CompareActivity`)
- [x] Merged profiles (`merged_into`): remap to the surviving ID
- [x] Deleted or hidden profiles: removed from the cache unless they have pending changes; otherwise the user decides

### Deferred from the review of PR 6 (Tasks 8–10)

- [x] A merged profile answered only under the survivor's ID (the sandbox answers under the requested ID with `merged_into`) (the loader moves the requested profile to the focus; GeniLoaderTest.mergedPersonAnsweredOnlyUnderTheSurvivorMovesToIt)
- [x] Survivor cached by another load between the check and the move: two people with one Geni ID (the check and the move run under the tree link lock with every load, f5432101)
- [x] A person kept as local after "deleted on Geni" can be relinked by a later load that returns the old profile (relatives deleted on Geni are skipped by a load; GeniLoaderTest.personKeptAsLocalIsNotRelinkedByARelativesLoad)
- [x] Resume a "deleted on Geni" resolution or a profile move interrupted between the tree save and the link writes (the next load finishes a move whose person already carries the survivor ID (GeniLoaderTest.moveStoppedAfterTheTreeSaveIsFinishedByTheNextLoad); a removal leaves a link to a missing person, which the next load deletes; a kept resolution shows its conflict again)
- [x] A deleted profile whose person has only local data (no upload job): offer the keep-or-remove choice too (kept as a local person with a Home notice "Gone from Geni; kept on this device with your data"; the user may delete it)
- [x] With Auto Save off, a removal or move changes links before the tree is saved; reconcile if the user discards it (removals and moves wait while the open tree does not save edits (TreeHost.savesEdits); GeniLoaderTest.removalWaitsWhileTheOpenTreeIsNotSaved)
- [x] Daily refresh while the app stays open for days on the same Wi-Fi: add a time-based trigger (GeniPrefetch.startTimer checks every hour while the process lives)
- [x] A Wi-Fi trigger that arrives while the tree's daily pass is still finishing is dropped until the next trigger (such a trigger marks the tree, which is checked again when its pass ends)
- [x] Daily refresh time kept per tree ID: clear it when a tree is deleted, and do not save it if the root or depth changed during the pass (cleared on tree delete; saved with the root and depth it covered, and only if they still hold; LoadPolicyTest.dailyPassCountsOnlyForTheRootAndDepthItCovered)
- [x] A family emptied by a removal keeps marriage or divorce edits not uploaded yet (compare with its union snapshot) (GoneProfiles.remove compares them with the union snapshot; a family never on Geni keeps its events; GoneProfilesTest)

## 5. Upstream UI rules

Plan: [2026-11-18-geni-5-upstream-ui.md](2026-11-18-geni-5-upstream-ui.md)

- [x] Hide merge, shared-tree import and sharing for Geni trees
- [x] Delete person in a Geni tree: only managed profiles, with explicit confirmation, then `profile-X/delete`; otherwise blocked
- [x] "Remove from this device" action (cache only; in the delete dialog)
- [x] Block unlinking a spouse or child in Geni trees (no API for it)
- [x] Backup restore of a Geni tree: a restored backup is a new local tree (new tree ID), so nothing to reset
- [x] GEDCOM export stays allowed

### Deferred from stage 5

- [x] A person removed from this device returns as an edge person when a relative is loaded (a removed-marker would need a Room migration) (a dropped_profile table (Room 11) records it; loads skip it; GeniLoaderTest.profileRemovedFromTheDeviceIsNotBroughtBackByARelativesLoad)
- [x] "Remove from this device" and the not-managed / offline dialogs are covered by unit tests only, not checked on the phone Checked 2026-12-24 on the tablet emulator: online, offline ("could not be asked"), not managed, Remove from this device and Delete on Geni
- [x] An edit of a profile made after "Delete on Geni" was queued is not dropped from the queue (only an update already waiting is) (the plan skips profile edits while a delete of the profile waits; SyncQueueTest.editAfterADeleteWasQueuedIsNotQueued)
- [x] `GeniGlue` reads the Geni tree IDs with a blocking Room read on the first hook (main thread), and a failed read leaves hooks treating Geni trees as local until the next hook; use an explicit unknown state (GeniTrees.known and mayBeGeni: hooks treat trees as Geni until the read succeeds; the first read runs on IO at startup (StartupTree))
- [x] A delete queued under one Geni account can be sent under another after a login change: record the confirming account on the job
- [x] A family refresh started before a delete can restore the profile after the local cleanup: keep a record of confirmed deletions for the loader (the removal after a confirmed delete records the dropped profile first, and the loader reads it under the link lock)
- [x] Local removal after Geni confirmed a delete is best effort: a failure leaves the person on the device with the link dropped; persist a cleanup-only phase (the dropped-profile record keeps why; a dropped profile that still has a link is removed at app start or when the loader meets it; DeleteRulesTest.removalThatStoppedIsFinishedLater)
- [x] With Auto Save off, "Remove from this device" drops links and jobs before the tree is saved; revert brings the person back unlinked (the links stay until the saved tree lacks the person (save hook, PersonRemoval.finishDropped); a discarded removal is done again once edits are saved; DeleteRulesTest)
- [x] `onTreeDeleted` clears Room rows asynchronously: a tree created with a reused ID before it runs loses its rows (createTree skips IDs whose rows are still being deleted (Geni.isCleaning), and a new tree first deletes rows left under its ID)
- [x] A concurrent reload after a GEDCOM ID edit can have its new link deleted by the removal (delete the link only if it is still the one read) (a removal runs under the loads link lock (LinkLock); GeniLoaderTest.removalWaitsForALoadThatIsMergingTheTree)
- [x] A removal with Auto Save on does not check that the file write succeeded before dropping links (AppTreeHost.edit throws when the save fails, before any link is dropped)
- [x] The save hook of a removal can start the worker before a queued delete on Geni is cancelled (the removal cancels it before the tree edit; DeleteRulesTest.removeFromTreeCancelsAQueuedDeleteOnGeni)
- [x] `enqueueDelete` and the removal of the waiting edit are not one transaction (the next plan drops an edit left next to a waiting delete; SyncQueueTest.editLeftNextToAQueuedDeleteIsDroppedByTheNextPlan)
- [ ] Backup restore and GEDCOM export of a Geni tree not re-checked on the phone (by design they touch no Geni data) 2026-12-24: Account offers only Tree as PDF, and GEDCOM export is left only in the hidden trees list; the ZIP backup in Settings holds the whole tree and all its media. Open, for the owner to decide: nothing users can reach restores that ZIP (`BackupActivity` opens only from the hidden trees list)

## 6. Photos

Plan: [2026-11-18-geni-6-photos.md](2026-11-18-geni-6-photos.md). Design: [2026-11-18-geni-photos-design.md](../specs/2026-11-18-geni-photos-design.md). Replaces the stage 2 photo item.

- [x] PR 1: photo API client (list, get, upload, delete, download) and sandbox check
- [x] PR 2: main photo read: shown on card and diagram, kept current on refresh (phone-checked on sandbox)
- [x] PR 3: album read: browse, on-demand download, "Keep offline" option (phone-checked on sandbox)
- [x] PR 4: upload: add photo (first one becomes main), offline queue and failure list (scaling, upload and first-becomes-main checked against the sandbox from the phone; the add-photo screens were not driven by hand)
- [x] PR 5: delete: "Delete" in the media tab offers removal from the device or, on managed profiles, deletion on Geni; photos deleted on Geni leave the device when the album is read (phone-checked on sandbox)

### Deferred from the review of photos PR 1

- [x] `PhotoDownloader`: the derived client inherits the supplied client's cache and cookie jar; set `cache(null)` and `CookieJar.NO_COOKIES` (with a test that no `Cookie` header is sent)
- [x] `PhotoDownloader` accepts any https host; consider allowing only Geni photo hosts (photos only from geni.com and its subdomains; documents and videos stay open until their hosts are seen on Geni; PhotoDownloaderTest.refusesHostsOtherThanGenis)
- [x] Check downloaded bytes are an image (magic bytes or decode) before creating the media entry (done in PR 2)

### Deferred from the review of photos PR 2

- [x] Decode a downloaded photo fully (not only its first bytes) before it replaces the current one; a truncated JPEG now passes (needs Android `BitmapFactory`; maybe compare with `Content-Length` in `PhotoDownloader` instead) (a body shorter than its Content-Length fails in OkHttp before the rename, so the current file stays; PhotoDownloaderTest.truncatedPhotoFailsAndKeepsTheCurrentFile; a file cut short on the server with a matching length is not detected)
- [x] With auto-save off, a photo change is only in memory: the old file is deleted and the link saved before the tree is saved, so closing without saving leaves a media entry with no file; tie the link and file retirement to the deferred save, and check the real media attachment, not only the link, before skipping a sync (files are not deleted while the open tree does not save edits; a sync skips only when the open tree has the media; PhotoSyncTest)
- [x] Photos of a whole family download one after another on load; consider a background pass with a second refresh per photo (the opened person's photo comes first and shows at once, the relatives' then download three at a time; GeniLoaderTest.relativesPhotosDownloadTogetherAfterTheOpenedPersons)

### Deferred from photos PR 3

- [x] "Keep offline" with photos costs one extra API call per person; watch the rate limit on large branches (2026-12-24: every client of the app shares one limiter, which follows the limit Geni reports; on the sandbox (3 requests per window) a branch of 10 people was fetched with no refused request)
- [x] Album repair racing a main-photo change has no per-profile lock; main status is read just before saving, which narrows the window (attaching and album clean-up both read main status under the tree's shared lock; PhotoSyncTest.reconcileKeepsAPhotoMadeMainWhileItRuns)
- [x] Album thumbnails load through Glide over plain https without auth; check they still work if Geni signs thumbnail URLs per request Checked 2026-12-24: the signed thumbnail addresses of the sandbox load

### Deferred from photos PR 4

- [x] Crop right after adding a photo uploaded the uncropped file; new photo jobs now wait for the crop decision (PR #23)
- [x] `PhotoScaler`: huge images can decode to about 50 MB (an out-of-memory is now caught as a failed upload); PNG transparency turns black after re-encoding to JPEG; only EXIF orientation 6 is tested (transparency is drawn on white and all eight orientations are tested on the emulator, PhotoScalerTest; the memory peak stays, a failure is reported)
- [x] Switching the photo upload on re-plans only trees saved in this process; after a cold start the photos wait for the next save of each tree (a tree not saved since the start is read from the device; SyncQueueTest.replanAfterARestartReadsTheSavedTree)
- [x] Local photos of Geni people from earlier builds upload on the first save after the update (the switch defaults to on), with no notice (not applicable: no build before this one was published, so no such data exists)
- [x] A photo whose tag edit failed after upload can get a second local media on the next photo sync (found by tag only) (a photo sync finds the media by its linked file too and tags it; PhotoSyncTest.uploadedPhotoWhoseTagWasNotWrittenGetsNoSecondMedia)
- [x] A pending photo job of an ambiguous person (tag lost and snapshot differs) is kept and could be sent to the stored profile; drop PENDING photo jobs of ambiguous people (keep FAILED and DISMISSED) so they are planned again after the person is resolved
- [x] Old photo jobs keep their old label; the pending count may include photo jobs while the switch is off (a plan refreshes the label of an unchanged job; switching photos off drops the waiting ones, also after a restart; SyncQueueTest.photoJobFollowsTheNameOfItsPerson)

### Deferred from photos PR 5

- [x] An empty (successful) album read removes every unedited downloaded non-main photo of the profile; consider a guard if Geni can return an empty list for hidden photos (an empty album is believed only after one of the photos is asked for and Geni says it is gone; AlbumLoaderTest.anEmptyAlbumRemovesNothingWhileGeniStillHasThePhoto)
- [x] `AlbumLoader` can download again a photo whose `delphoto:` job is still pending (short window, heals on the next album read); skip photo IDs with a pending delete job (PR #25)
- [x] `reconcileAlbum` racing a just finished upload could drop the new photo's local media (re-downloadable from the album) (only photos linked before the album was requested can be removed; documents too; AlbumLoaderTest.anAlbumServedBeforeAnUploadFinishedNeverRemovesThatPhoto)
- [x] The main photo "Delete on Geni" only queues the job; the photo leaves the device at the next refresh, so it stays visible after the confirmation; refresh the profile when the job is done
- [x] Photo media with local data (title or note) that was deleted on Geni stays with a stale link and is not reported to the user (it becomes the user's own photo, without a link, and Home shows a notice; it is marked so it is never uploaded again; PhotoSyncTest.aPhotoOfTheUserDeletedOnGeniIsNeverUploadedAgain)
- [x] The photo dialog is built before the removal runs: if `PhotoSync.sync` promotes the photo to main in between, local removal can still take the current main photo off the device (check main status inside `removeLocal`) (checked inside removeLocal under the shared tree lock, which the app's own removals and edits now use; PhotoSyncTest.removeLocalKeepsAPhotoThatBecameTheMainOne)
- [x] `PhotoSync.deleteFileIfUnused`: a coroutine cancelled after the link is deleted but before the file delete leaves an orphan file; run the delete in `NonCancellable` (`MediaFiles.unlink`, also for documents and videos)
- [x] A profile load that fetched before a "Delete on Geni" finished can still name the deleted photo as main, and `PhotoSync.sync` would download and attach it again; a process-lifetime `PhotoDeletionGuard` records confirmed deletions and serializes attachment per tree (also covers the album download)
- [x] The deletion record is in memory only: a stale Geni response after a process restart can still bring a deleted photo back (needs a persisted record and a retention policy) (stored per tree (Room 12) and kept as long as the tree, for documents and videos too; PhotoSyncTest.aPhotoDeletedOnGeniStaysAwayAfterARestart)

## 7. Geni-first onboarding

Plan: `docs/superpowers/plans/2026-11-20-geni-onboarding.md`. Decision (2026-11-20): the app is for Geni only.

- [x] Empty trees list opens "Log in with Geni" instead of the "add a tree" prompt (one hook in `TreesActivity`, once per process; Back shows the normal list)
- [x] A fresh login opens the account's tree, creating it first if there is none (no button press); on failure the account screen keeps the "Create tree" button and the message
- [x] `GeniLoader.createTree(rootGeniId)` and the developer tool `GeniImportTool` (androidTest) that copies a local tree into the sandbox account for checks
- [x] Second login with the tree already there opens it, no second tree (checked 2026-11-20 and again 2026-11-23)
- [x] Rotation during the browser return, profile lookup and creation keeps one tree and one diagram: login state retained in `GeniLoginViewModel` (checked 2026-11-23 on the sandbox emulator)
- [x] Build without `geni.properties` assembles and keeps the empty-tree prompt (checked 2026-11-23)

### Deferred from Geni-first onboarding

- [x] Several Geni trees: no, by design. One tree per installation, owned by the account that made it (`ownerGeniId`, separate from the root that can move on a merge); another account is refused until **Delete tree**. Managed profiles stay out of scope
- [x] Hide the upstream new-tree entries: Add tree screen, GEDCOM and share-link intents, shared-tree banner and install referrer, backup Recover tab are gone; the empty trees list offers the Geni account button
- [x] The "Tap to add a family tree" bubble does not show after Back from the login on a fresh install (the first-start branch waits for the Play install referrer, which Treekin does not use) (no longer applies: since e4f46d23 the app opens Geni login directly and the Trees list with its bubble never shows)

## 8. Sync backlog

One live screen, **Sync backlog** in the trees menu, for every Geni tree: what is being sent, downloaded, held back and what needs the user. Retry, dismiss and conflict choices stay in **Geni account**.

- [x] Menu item and `GeniSyncBacklogActivity` (non-exported, toolbar and Up like the account screen); opening it reads local state only, no sync and no network
- [x] `SyncStore.observeJobs()` (Room `Flow` on the `job` table); `SyncQueue.status` exposes the exact job and version in flight, so a newer version planned meanwhile shows as waiting, and a stored SENDING row with no live attempt shows as interrupted until the recovery marks it failed
- [x] Waiting reasons from the code that decides them: back-off time and login stop from `GeniSync` (`Geni.uploadWaits`), photos setting off, crop hold and deferred person check from `SyncQueue.waitReason`; otherwise "Queued"
- [x] Process-local `DownloadFeed` (`Geni.downloads`): initial prefetch, Keep offline and daily refresh queued until they get the tree's mutex; person refresh and root load in `GeniLoader`; album listing and Download all in `AlbumLoader`; actual file transfers in `PhotoSync`. Nested work is a stage of its parent, and a task leaves when its coroutine ends, fails or is cancelled
- [x] Sections In progress / Waiting / Needs attention, operation, tree, target and status; indeterminate progress when the total is unknown; empty, loading and unreadable states; no params, tokens or photo URLs shown
- [x] Checked on the emulator (sandbox): empty state; Keep offline active with its stage and a second pass queued; rotation during the pass shows the same single task (one pass ran); rows clear when work ends; offline profile edit waits with the retry time and leaves the list after reconnecting

### Not checked by hand for the sync backlog

- [ ] Crop hold and photo upload rows (the emulator's file picker crashes; needs the phone) 2026-12-24: choosing an app in the photo chooser no longer restarts Android 16, and the upload row shows; the crop hold row was not seen, the crop prompt covers Home
- [x] Interrupted photo add after stopping the process, then retry with the duplicate warning from Geni account Checked 2026-12-24 on the emulator with the upload marked as interrupted in the database, not by stopping the process at that moment
- [x] Failed and conflicting jobs under Needs attention, dismiss or resolve them in Geni account and watch the backlog update Checked 2026-12-24: an interrupted photo retried and a real conflict resolved in Account; both left Home
- [x] Deleting the tree removes its rows; reopening signed out Checked 2026-12-24 with `SingleTreeTest`: all eight tables, the tree file and its photos are gone; signed out, the tree still opens and Account leads to the login. Users have no Delete tree any more (Tree settings left the menu in `01d2d31a`): they clear the app data
- [x] Direct person refresh, daily refresh, album listing, a single photo and Download all one by one on a device (unit tests cover the loader side) 2026-12-24: person refresh, daily refresh, album listing and Keep offline with all photos work on the emulator; a single photo by a tap and Download all were not run on their own; checked the same day: a tap downloads one photo; there is no Download all button any more, its code runs in Keep offline, which downloaded the rest
- [x] Photos from Geni are saved in the "medium" size, 200 px wide (seen 2026-12-24: a 600 x 400 photo came as 200 x 133), so they are blurred on the full screen; done 2026-12-25 (owner's choice): the tree keeps the small files, and opening a photo fetches its large version into the app's cache (`LargePhotos`, at most 50 MB); checked on the tablet emulator online, full screen and offline
- [x] A download still queued or running when its tree is deleted can show under a new tree that reuses the ID; bind rows to a tree incarnation, not the numeric ID (CodeRabbit security summary, PR #30) (deleting a tree takes its downloads off the list, with the work inside them; DownloadFeedTest.downloadsOfADeletedTreeNeverShowUnderANewTreeWithItsId)

## 9. Home screen: recent events

A **Home** screen opens with the tree: upcoming birthdays (next 14 days) and recent birthdays and profile changes (today and the 90 days before), built from the people on this device. The diagram stays in the drawer. Geni's API has no feed, birthdays or per-profile history endpoint (checked 2026-11-25), so the feed is local.

- [x] `HomeFragment` (fork code in `app.familygem.geni.home`) in the drawer above Diagram; `furnishMenu()` finds the counted items by ID; rotation and Back (Home → Diagram → Back) keep Home
- [x] Ordinary opens go to Home: startup auto-load, a tap on the tree, and `AppTreeHost.openTree` after the account flow (`HomeFragment.OPEN` extra). Birthday notification taps, `Choice.*` pickers and every other MainActivity start keep the diagram or their screen
- [x] `RecentEvents` feed builder (date and zone as inputs): Notifier's birthday rule (alive, single D M Y date), the tree's lifespan per occurrence, February 29 on February 28, year rollover; the day of birth itself is not a birthday
- [x] Wedding anniversaries (exact MARR date, two living partners, no divorce or annulment; the row opens the family) and memorial days (exact DEAT date), both up to the tree's lifespan in years; upcoming and recent like birthdays, with heart and flower icons
- [x] Profile added and removed from the sync's `feed_event` table (Room v7, rows older than 100 days pruned): **Profile added** from Geni's `created_at` (now requested with every profile) on each load, or the moment this app creates the profile, shown only while the person is in the tree under that profile; **Deleted or merged on Geni** (refresh, or the conflict choice not to keep), **Deleted on Geni** (by the user, after Geni confirms) and **Removed from this device**, with the name kept since the person is gone; removal rows open nothing
- [x] Profile changes from each person's `CHAN` (its stored zone, else the device one), one per person, merged into the day groups; malformed and future timestamps skipped. No Geni request, no tree write
- [x] Rows show the person's main photo, or a silhouette by sex, a cake or pencil icon by event kind, and open the profile; refreshed on every return; empty state; English and Russian strings with age plurals (a **Birthday photos** link to the Media tab was tried and dropped)
- [x] Checked on the emulator: **Profile added** rows from the sandbox's `created_at` after a signed-in load; tree tap and offline auto-load open Home; edit → back shows the change once under Today; rotation; Home → Diagram → Back; Russian dates and plurals; simulated notification tap opens Diagram on the person; Link existing person opens the Persons picker; `SingleTreeTest` passes

### Home on every launch, Diagram renamed Tree

- [x] Every launch opens Home, whatever the old **Load tree at startup** setting said (the switch is gone from Settings): the last opened tree if it is still saved, else the sole saved tree (`StartupTree.pick`); the tree already in memory is reused, so unsaved edits survive; a launcher intent reaching the open trees list (`singleTask`) opens Home too, while Back from Home leaves the list open
- [x] No trees list at launch: `LauncherActivity` loads the tree itself (`StartupTree.launch`) and starts Home alone; `TreesActivity`'s startup block and `onNewIntent` are upstream's again
- [x] The trees list is hidden: Back from the last screen of a tree closes the app (`TreeMenu.leaveTree`, pickers still return to their caller); the drawer gets **Geni account**, **Sync backlog** and **Settings**; the Tree settings toolbar gets **Info**, **Export GEDCOM** and **Save ZIP backup** (expert) and **Delete tree** (then the empty list opens the Geni login). Pending edits are saved before an export and the open tree is reloaded after it. The list still opens when there is no tree to show (fresh install, after a crash, unreadable file), and Find errors stays there (bound to `TreesActivity`) Since `01d2d31a` Tree settings is not in the menu, so its actions, Delete tree among them, are not reachable.
- [x] After a crash the next launch stays on the trees list once (`StartupTree.skipNextLoad` from `Global.exceptionHandler`, replacing upstream's switch-off of `loadTree`)
- [x] Home is MainActivity's default; callers that show a person in Tree pass `HomeFragment.OPEN_TREE` (`treeIntent`): birthday notification taps and `U.finishParentSelection` from a profile or family. `Choice.*` pickers unchanged
- [x] Visible "Diagram" is **Tree** (each locale's own upstream word for tree) and its display settings are **Tree view settings**, generated by `scripts/gen_geni_strings.py`; resource IDs and the stored `diagram` settings key unchanged
- [x] The drawer's **Trees** shortcut is gone
- [x] Checked on the emulator, offline: legacy `loadTree` false and true, a sole tree with an invalid last-opened ID, empty install (onboarding), unreadable tree file (list usable), crash recovery (`am crash`), drawer in normal and expert mode, English and Russian names, saved display settings kept, PNG export, Tree from a profile and from a simulated notification tap, Link existing person picker, rotation in Tree then Back to Home, Back from Home to the list

- [x] Export GEDCOM writes an empty file and shows a NullPointerException (`String.length()` in `GedcomWriter`) for the emulator's Geni tree, from the old trees list as well as from Tree settings: find the null value the Geni mapper leaves (found 2026-11-25). Fixed 2026-12-10: birth names (maiden name, birth surname) had a type without its `TYPE` tag; both now set it, and the export repairs trees saved before (`NameTags`)

### Not checked by hand for Home

- [ ] Fresh install → Geni onboarding → setup opens one Home screen (needs a sandbox login; `GeniLoginViewModelTest` passes) 2026-12-24: with no tree and a saved login, setup made the tree and one Home, and Back closed the app; the login step of a fresh install is still to check
- [x] A missing or unreadable tree file leaves the user at the tree list (checked 2026-11-25 with the startup change)
- [x] **Deleted or merged on Geni** and **Deleted on Geni** rows on the device (unit tests only); **Removed from this device** was checked Checked 2026-12-24 on the emulator, both rows
- [x] Geni `updated_at` of cached profiles as a second source of "Profile updated" (it would show edits made on Geni by others) (one row per person with the later of the two times; not on the day the profile was created; RecentEventsTest)

## 10. Profile editor fields

The person editor of a Geni tree offers the fields Geni's profile API can write and read back, and only those event choices; local trees keep upstream's editor. Plan: [2026-11-26-geni-profile-edit-fields.md](2026-11-26-geni-profile-edit-fields.md).

- [x] Facts → Event offers Birth, Baptism (BAPM), Occupation, Death and Burial; an existing synced fact opens instead of a second one; the event screen offers only synced fields; sex choices male/female, Unknown shown only
- [x] Modify: Birth surname, Suffix, Also known as, Baptism, Cause of death, Burial, Occupation, About me; only changed fields are written, in place; a new date Geni cannot store keeps the form open; Death on a living person opens Modify with Dead switched on in the form only
- [x] First, middle and display names round-trip apart (`_GENI_FIRST_NAME`, `_GENI_MIDDLE_NAME`, `_GENI_DISPLAY_NAME`); records from before inherit them from the snapshot; the main name row and the header open Modify
- [x] Name title (`title`, top-level on v1, checked on the sandbox) apart from the GEDCOM `TITL` fact
- [x] Checked on the emulator against the sandbox: existing profile edit, unchanged save without a job, offline new relative sent once, legacy Christening and Residence kept

### Deferred from the profile editor fields

- [x] `ProfileFields` gained fields, so its hash changed: a link without a snapshot but with a verified hash looks edited once after the upgrade (Geni then only fills empty fields; a gone profile is kept rather than removed) (not applicable: no build before this one was published, so no such data exists)
- [x] The birth name keeps the old given part when the first or middle name changes locally (until Geni's next name change) (a birth name that repeats the old given name follows it, one with its own given name stays; ProfileDraftTest.theBirthNameFollowsTheGivenNameUnlessItHasItsOwn)

## 11. Full editing (everything the API can write)

Roadmap: [2026-11-26-geni-full-editing-roadmap.md](2026-11-26-geni-full-editing-roadmap.md). Each stage gets its own plan before work starts.

- [x] Exact dates and places: date ranges (before, after, between), structured locations (PRs #35, #36); event descriptions are not synced, Geni drops them
- [x] Privacy and unknown sex (`public`, `gender`; PR #37). Curator flags (`locked`, `merge_note`) stay hidden and read-only until a curator account can be checked on the sandbox
- [x] Names in other languages (`names` per locale; [#38](https://github.com/cheack/Treekin/pull/38)); languages of a person not saved yet are sent with the next save
- [x] Read-only Geni data on the card, email of a new relative ([#39](https://github.com/cheack/Treekin/pull/39))
- [x] Adopted and foster children ([#41](https://github.com/cheack/Treekin/pull/41)); an existing child cannot be converted (no API call)
- [x] Photo details, tags and main photo ([#42](https://github.com/cheack/Treekin/pull/42), [#43](https://github.com/cheack/Treekin/pull/43)); albums have no API route
- [x] Documents ([#44](https://github.com/cheack/Treekin/pull/44), [plan](2026-11-28-geni-documents.md))
- [x] Videos ([#45](https://github.com/cheack/Treekin/pull/45), [plan](2026-11-28-geni-videos.md))
- [x] Merge duplicates on Geni ([#46](https://github.com/cheack/Treekin/pull/46), [plan](2026-11-28-geni-merge.md))
- [ ] Follow / unfollow and projects (only if wanted)

## 12. Modern UI (own screens, one at a time)

Roadmap: [2026-11-26-modern-ui-roadmap.md](2026-11-26-modern-ui-roadmap.md). Keep the fork; rebuild the most-used screens in Compose with Material 3 Expressive; designs made and approved in Claude Design first. The code starts after section 11 (full editing); the design (stage 0) runs now and already includes the future fields.

- [ ] 0. Design direction: research brief, decisions, design system and screen mockups (Claude Design artifacts), approved — direction A chosen; core and app screens drawn with all future fields, dark and tablet (2026-11-26); design system still open
- [x] 1. Foundation: Compose, `TreekinTheme` from the tokens, shared components, screenshot tests (2026-12-02, committed directly, no PR; notes and known visual issues in [ui-foundation/README.md](ui-foundation/README.md); the existing screens still use their own palettes)
- [x] 1a. Home, People, Profile and Account on one palette (2026-12-02, one commit each, no PR): People, Home and Profile read `TreekinTheme` (People and Home pixel-identical on the emulator, Profile dark within 7/255 per channel); Account is a View screen in `:geni`, so it takes its colors from `TreekinPalette`, which also feeds `TreekinColors`. They still size their texts one by one (`LegacyTextDefaults`) and use their own list rows, so the shared components were not used by them yet (done in 1d)
- [x] 1b. Polish pass over the new screens: the known visual issues in [ui-foundation/README.md](ui-foundation/README.md) (RTL dates, 200% text, mixed-script initials), then re-record the 12 screenshot goldens (2026-12-02, separate commits, no PR; residual differences listed in that README). Review follow-ups: Profile family cards stack at 200% (`PersonCardRow`), Account initials from the shared `initialsOf` (now in `:geni`), the 200% production golden shows the long-name rows
- [x] 1c. Approve and freeze the token table ([ui-foundation/tokens.md](ui-foundation/tokens.md)); wallpaper colors setting (2026-12-02, no PR): approved as used (draft values rejected, dark fact container and divider kept), frozen by `TreekinPaletteFrozenTest` and `TreekinTokensFrozenTest` against the table; "Wallpaper colors" switch in Account under Appearance (Android 12+): Home, People and the Profile card follow it, the toolbar, Account and the Profile hero keep the brand colors
- [x] 1d. Home, People and Profile on the shared components and type scale: their own list rows, headers and `LegacyTextDefaults` sizes replaced by `PersonRow`, `SectionHeader` and `TreekinTypography` (2026-12-02, one commit per screen, no PR; People goldens re-recorded; Profile facts are `FactRow`s; `LegacyTextDefaults` removed; notes in [ui-foundation/README.md](ui-foundation/README.md))
- [x] 2. Home in Compose (PR [#48](https://github.com/cheack/Treekin/pull/48))
- [x] 3. Profile card (2026-12-02, committed directly, no PR; Compose card over `ProfileActivity`, notes in [profile-parity/README.md](profile-parity/README.md); RTL and landscape not checked on a device)
- [x] 4. Edit profile (takes over the full-editing fields) (2026-12-02, committed directly, no PR; Compose form in `PersonEditorActivity` for Geni trees, event editor over `EventActivity` for synced facts; notes and intentional differences in [edit-profile-parity/README.md](edit-profile-parity/README.md); review fixes in 965fe46 and 01e19c2; TalkBack and wallpaper colors not checked on a device)
- [x] 5. Family and adding relatives (2026-12-02, committed directly, no PR; Compose Family card over `FamilyActivity`, the new-relative layout of the Edit profile form for Add a child, parent, partner and sibling; notes and intentional differences in [family-parity/README.md](family-parity/README.md); long press menu, dark and RTL on a device, TalkBack not checked)
- [x] 6. People and search (PR [#49](https://github.com/cheack/Treekin/pull/49); no Geni-wide search section or tablet layout yet)
- [x] 7. App shell (bottom bar), login, account, sync backlog, settings (2026-12-03, committed directly, no PR): one bottom bar for Home, Tree, People and Account outside the pages, a start rail from 600 dp, only the page on screen reachable by Tab, D-pad and TalkBack (`MainActivity` keeps its own page stack), Sign in with Geni (#51), Sync backlog, Conflict (#52), Account as a page, and Settings and About in the Treekin style; notes in [settings-parity/README.md](settings-parity/README.md) and the status of [the stage plan](2026-12-03-treekin-stage-7-app-shell.md) (TalkBack, RTL and landscape on a device not checked)
- [ ] 8. Tree view restyle (deferred) — keep the current Tree and use device verification to identify any targeted improvements. [Design reference](2026-12-03-treekin-stage-8-tree-view.md)
- [x] 9. Tablet and foldable layouts (2026-12-10, committed directly, no PR) — People with a Profile pane (`ProfileSplit`, from 840 dp), single-pane fallback, Edit profile event pane with drafts kept, Home in two columns, readable 720 dp columns, Pixel Fold unfolded and half-opened. [Scope](2026-11-26-modern-ui-roadmap.md#9-tablet-and-foldable-layouts)
- [ ] 10. Modern UI device verification (next) — TalkBack, RTL, landscape, large text, navigation, offline and conflict flows, and current Tree usability and performance. [Plan](2026-12-03-treekin-device-verification.md). Second pass 2026-12-10: editor, RTL, 200%, backlog and conflict pass after two fixes; Tree controls over trailing cards and the focus ring fixed the same day; left: TalkBack by ear (the Account PDF return passed on the signed-in tablet the same day). Third pass 2026-12-10: 200% text, RTL and the keyboard on the shell, Profile, Edit profile and drawer, with four fixes; timings match the baseline. Account's PDF on a 6,826-person tree the same evening: switching tabs while it draws passes; a crash on returning from the save dialog fixed. Left: TalkBack by ear

## 13. App log and problem reports

Design: [2026-12-10-app-log-and-reports-design.md](../specs/2026-12-10-app-log-and-reports-design.md). Plan: [2026-12-10-app-log-and-reports.md](2026-12-10-app-log-and-reports.md). A capped, redacted log on the device; a report leaves only when the user sends it, by email or as a GitHub issue. Committed directly to `geni`, no PRs.

- [x] 1. Log core: Timber, the redacted log file, screens, Geni API calls, sync and account lines, crash recording and Android's exit reasons (2026-12-10; API, sync and save lines not seen on a device yet: the emulator is signed out)
- [x] 2. Reports: the report zip, email and GitHub routes, the offer after a crash or freeze, Send report on sync and sign-in errors, About rows, privacy policy (2026-12-10; a real crash checked on the emulator: offer on the first screen, See what is sent, zip in Downloads without names or tokens, browser on the issue form)

### Open after the app log and reports

- [x] Turn on GitHub issues for `cheack/Treekin` (a fork: issues were off, so the issue form link answered 404) and push `geni`, so `.github/ISSUE_TEMPLATE/bug_report.yml` and the privacy policy text go live (2026-12-10)
- [ ] Put the developer's address in `geni.properties` (`reportEmail`) for builds that should offer the email route
- [x] Keep each release's `mapping.txt` (R8): stack traces in reports are obfuscated, the `gitCommit` line of `info.txt` names the build (2026-12-24: every release build copies it to the git-ignored `release-mappings/`, named after the version and the commit in info.txt)
- [x] Device checks not done: Geni API, upload and save lines with a signed-in account; a freeze (ANR) offer with its trace; the Changes not uploaded dialog's Send report; Android 10 and lower (no exit reasons, report left in the app folder) 2026-12-24 on the emulator: signed-in API, upload and save lines, the freeze offer and Send report from Changes not uploaded work; still open: the trace inside a freeze report, and Android 10 and lower; checked the same day: the freeze report holds the trace from the main thread to its end without email addresses, and on Android 9 (new AVD) the app starts, a crash is offered on the next start, the report stays in the app folder, and the device tests pass but for test-only faults (`MainShellTest` asks Android 9 for the status bar in a way only Android 11 answers; one name row is under the edge of the small screen)
- [x] Release builds: Geni lines reach only the app log, no longer logcat (only debug builds plant a logcat tree); add a WARN+ logcat tree if logcat is wanted in release (2026-12-24: warnings and errors now go to logcat too, redacted like the app log)
- [x] 3. Automatic error reports (2026-12-24): crashes, freezes, unexpected errors and refused uploads go to the developer's Sentry project if the user agrees (a question at the first start, a switch in Settings), without names of people. Checked with real errors on Android 9 and 16, debug and release: names cut, location and IP not stored, offline reports sent later, release traces readable. Setup and the settings of the Sentry project: [docs/ERROR-REPORTS.md](../../ERROR-REPORTS.md)
- [x] Release builds could not read Geni's answers: the minified build renamed the fields Gson needs, so sign-in and sync failed in every release build (2026-12-24, keep rules in `geni/consumer-rules.pro`; the signed-in Account page checked)
- [x] Sign-in, editing and uploads in a release build (2026-12-24, Android 16 tablet, sandbox): log out and in again, edit and upload a name, add, crop, upload and delete a photo
- [x] Error reports come with a recording of the screens before the error, without texts and photos (2026-12-24, Sentry Session Replay, errors only; checked in a release build on Android 16)
- [x] Recordings on Android 9 and with a freeze (2026-12-24): a freeze on Android 16 came with its own recording; Android 9 cannot record (the system fails to copy the screen), so it is off there and only the report is sent. Android 10 to 15 are not checked
- [x] An error cannot use up the free Sentry plan (2026-12-24): one device sends the same error once a day, at most 20 different ones and 3 recordings a day, also when the app crashes at every start; checked on the emulator
- [x] A conflict and the map point of a place in a release build (2026-12-24, Android 16 tablet, sandbox; the app has no map screen): a name changed on both sides was held back, the choice was kept through Later and reached Geni; an impossible latitude was refused, valid coordinates survived a rotation and reached Geni
- [x] The sync list shows the same initials as every other screen, from the first and last word of a name (2026-12-24)
- [x] An unsaved Edit profile form is lost when Android ends the app in the background: coming back opens Home (2026-12-24: the two-pane setup made Android drop every screen with the process, on phones too; its state is now saved, or on Android without that the setup is left out on phones. Checked on Android 16 at phone and tablet size, from the icon and recents, saving a restored form, and in a release build)
- [ ] Tablets and foldables whose Android cannot save the two-pane state (window extensions below 8) still lose the form when Android ends the app
- [ ] The editor of a family event (marriage, divorce) closes instead of coming back when Android ends the app: its record is known only in memory

## Other tasks

- [x] Register a Geni sandbox app and fill `geni.properties` (`geniAppId`, `geniHost=sandbox.geni.com`)
- [x] Own app ID `net.cheack.treekin` and name "Treekin" (in `app/geni.gradle` and `app/src/geni/res`)
- [x] Redirect scheme `net.cheack.treekin://authorize` instead of `app.familygem.geni://` (also change the Callback URL in the Geni app)
- [x] Rename the GitHub repository to `cheack/Treekin`
- [x] Replace "Family Gem" in other strings (example tree, Premium): generated overlay `app/src/geni/res/values*/strings.xml` via `scripts/gen_geni_strings.py` (the about screen shows `app_name`; its `www.familygem.app` link and the Premium purchase itself are still upstream's)
- [x] `NumberPicker` divider fix from Sternbach-Software/GeniForAndroid: not needed, upstream hides the divider through the theme (`AppTheme.Wheel.TransparentLines`) and no code uses reflection on it
- [x] CI: weekly trial merge of `upstream/master`, build and tests (`.github/workflows/upstream-check.yml`, Mondays 06:00 UTC and manual dispatch; a failed run is the alert)
- [x] PR merge policy: merge commits, not squash (`gh pr merge N --repo cheack/Treekin --merge`), so a merged branch shows as merged in git; the repo deletes the branch after merge (`delete_branch_on_merge`). PRs #35-#39 were squashed before this rule
- [x] Settings → Appearance: Geni Light (the default) and Geni Dark (own palette, horizontal photo cards and straight connectors); the Original look it once offered was retired on 2026-12-02; applies at once and survives a restart. Checked on the emulator in device light and dark mode; PNG/PDF export of each mode not opened by hand (the emulator's file picker crashes).
- [x] Releases from commits: release-please as a GitHub Action (`.github/workflows/release-please.yml`, `release-please-config.json`, `initial-version` 0.1.0 (without it the first release would be 1.0.0, seen in a dry run); commits before 2026-12-02 are skipped by `bootstrap-sha`). On each push to `geni` it keeps a release PR with the next version, `CHANGELOG.md` and the version in `app/geni.gradle`; merging it tags `treekin-vX.Y.Z` (prefix decided 2026-12-10: upstream's `v0.7`-`v1.3` tags would clash) and publishes the GitHub release. `versionCode` follows `versionName` (0.1.0 = 30). Needs the repo setting "Allow GitHub Actions to create and approve pull requests"

### Geni branding audit (2026-11-20, against https://www.geni.com/platform/developer/help/branding and `/terms`)

- [x] App name has no "Geni"; the cards use their own look, no Geni logo, name or colours
- [x] Login button reads "Log in with Geni" (ru "Войти через Geni")
- [x] Disclaimer on the About screen: "not endorsed, operated, or sponsored by Geni.com": `geni_about_disclaimer` ("not made, endorsed or sponsored by Geni.com or MyHeritage") on About and under the login form
- [x] Geni logo next to the login form, linked to geni.com, at least 100x40 px, unaltered, less prominent than the app's own logo: 112x47 dp under the 120 dp app tile, light and dark files (82dd8b2)
- [ ] Owner: confirm with Geni that the logo PNGs may sit in a GPL-3.0 repo (they are Geni's trademarked assets, licensed only for branding compliance); if not, keep them out of git and add them at build time
- [x] Own privacy policy and user agreement, linked where users open the app (Terms XI.B) and before obtaining user data; link from login and About (`docs/PRIVACY.md` and `docs/TERMS.md`, both linked from the login form, About and the Geni account screen)
- [x] Check that the launcher icon is "sufficiently different" from Geni's logo (new own tree icon)

### Deferred from the review of the cards branch

- [x] RTL: the stripe corner radii in `person_border_*` (overlay) do not flip with `gravity="start"`; add `drawable-ldrtl` variants or drop the radii (no longer applies: the overlay stripes went with cc3de4b3, the drawables left have even corners)
- [x] The overlay `person_border_*` drawables also restyle minicards, small person rows, the person list and the merge screens (all keep at least 5dp padding); check them on the phone and decide whether they should keep the stripe (no longer applies: the overlay drawables are gone, see above)
- [x] Not checked on the phone: light theme, a right-to-left locale, a 60-character name, PNG/PDF export of the diagram 2026-12-24 on the emulator: light theme, right to left (names moved next to the portrait) and a 67-character name are fine; the exported PNG and PDF are still to check; both checked the same day on the tablet emulator: complete, in light and dark theme, Cyrillic names correct, the text of the PDF is real text

## Progress log

One line per merged PR or finished stage, newest first: what now works for the user, and the PR.
- 2026-12-24: Treekin tells the developer about crashes, freezes and failed uploads by itself, if the user agrees; names of people are left out, and the switch is in Settings. Release builds read Geni's answers again (minifying had broken it). Committed directly, no PR.
- 2026-12-24: Checks on the tablet emulator signed in to the Geni sandbox, with the defects they found fixed: Home shows what a refresh brings at once, changes loaded from Geni are not sent back, Keep offline covers all photos of a branch, the photo chooser does not restart Android 16, and names sit next to the portrait in right-to-left trees. Committed directly, no PR.
- 2026-12-10: Problem reports: after a crash or freeze Treekin offers to send a report on the next start; Send report also sits in the failed-changes dialog, on a failed sign-in and in Settings › About (with Clear app log). The report (log, versions, device, no names or tokens) goes by email or is saved to Downloads beside a pre-filled GitHub issue, and can be seen before sending. Committed directly, no PR.
- 2026-12-10: Treekin keeps a log on the device (about 2 MB, 14 days, no names or tokens): screens, Geni calls, uploads, logins, and crashes with their trace. Sending it comes next. Committed directly, no PR.
- 2026-12-09: Media in the main menu is a Treekin grid: each photo or document with whom it belongs to (a person, a couple, a source, or shared and how often used); a tap opens the Media card, a long press deletes; the media picker shows the shared media the same way. The Tree has a Full screen button, and the person panel under the tree is gone: a second tap on the selected card opens the profile. Committed directly, no PR.
- 2026-12-09: A photo or document opens a Media card in the Treekin design: a large preview, its type, notes, who it belongs to, and its actions (choose file, Geni details and tag, delete). "Make shared media" and "Untag on Geni" are no longer offered in the media menus. Committed directly, no PR.
- 2026-12-09: "See all" in Photos and documents opens a new screen in the Treekin design: a grid of photos and documents with their titles and how many records share them, "Add a photo or document", and the same long-press menu as before. Committed directly, no PR.
- 2026-12-09: Life on the Profile card has no "See all" any more and says when there are no facts; "All details" in More actions opens every event, note and source of the person. Committed directly, no PR.
- 2026-12-09: "Link an existing person" opens the Treekin People screen to pick from ("Choose a person", with a back arrow). A tap asks "Add Anna as sibling of Ivan?" first; the person itself, close relatives, ancestors and descendants are greyed out with the reason, so nobody is added twice or as a child and a parent at once. Committed directly, no PR.
- 2026-12-09: "See all" in the Family section of a person opens a new Relatives screen in the Treekin design: one card per family (parents and siblings, half-siblings, partners and children) with Adopted and Foster marks, "Add a relative" and "Link an existing person". A tap opens the relative, a long press on a person or a family title opens the same menu as before (unlink, move, lineage, delete). Not committed to a PR yet.
- 2026-12-05: Treekin sends nothing to Family Gem or GeoNames: no credential fetch at launch, and place fields are plain manual entry. Geni sync is unchanged. Committed directly, no PR.
- 2026-12-04: Treekin opens Geni Login directly when there is no usable saved tree, and Back from it leaves the app; the Trees list never shows, and a birthday notification opens the person in the Tree. Committed directly in `e4f46d2`, no PR.
- 2026-12-03: The main menu is redesigned in Treekin colors and type: the tree name with Rename, Save and Undo changes while edits wait, Families and Media with counts, Tree settings, Go to tree root on the Tree, Sync backlog and Settings, and Home, Tree, People and Account on pages without the bottom bar. Committed directly, no PR.
- 2026-12-03: The Tree looks like the rest of the app (white cards, green selection, Treekin colors in Light and Dark), has zoom in, zoom out and center buttons, a panel with the selected person and a Profile button, a search over every person of the tree, and Adopted / Foster badges by the family on screen; PNG and PDF exports stay legible in Dark mode. Committed directly, no PR (`1cee3fa`..`cfe3c62`); parity notes in `tree-parity/README.md`.
- 2026-12-03: Stage 7 review follow-up preserves person, media and source picker mode, restores Media long-press actions after returning to the page, keeps a hidden Tree from opening the PDF picker, and refreshes the Tree settings menu after switching advanced tools. Committed directly in `3aeb58f`.
- 2026-12-03: The Tree, Home, People and Account share one navigation bar, and on tablets and wide windows a rail at the start; with Tab, a D-pad or TalkBack only the page on screen can be reached. Settings and About look like the rest of the app, the Account page opens Settings, About shows the version and working privacy and terms links, and switching advanced tools updates the drawer. Committed directly, no PR.
- 2026-12-02: Family is a new screen: the couple with its marriage, the children with Adopted and Foster marks, and the parents of each partner on one card; add a child, a partner or a parent, link an existing child, or add a divorce from it. Adding a relative uses a shorter form: Relationship (Biological, Adopted, Foster), name, sex, birth, and email with Public profile; the other name fields and languages open with "More name fields". "All details" opens the old family screen for notes, sources and media. Committed directly, no PR.
- 2026-12-02: Edit profile is the new form: names, names in other languages, sex, life events with dates and full places, about and privacy are edited in one draft and saved once, or dropped with Close. A birth or a Russian name is edited in its own screen and applied with Done. Events opened from Facts get the same editor. After review: Save no longer undoes a death that sync added or removed meanwhile, never saves a person deleted meanwhile as someone new, and refuses a day typed without month and year; Back from "All details" keeps the event editor working, and the tablet side pane keeps its pending event. Committed directly, no PR.
- 2026-12-02: Account is a page of the main screen: switching between Home, People and Account no longer moves the bottom bar. Signed out, the Account tab still opens Sign in. Committed directly, no PR.
- 2026-12-02: Wallpaper colors reach every new screen: Sign in, Account, the Sync list and Conflict follow them too, and the Profile header and tiles take the wallpaper's colors instead of the brand green; the switch just says "Use the colors of your wallpaper". Committed directly, no PR.
- 2026-12-02: Home, People and the Profile card now draw with the shared rows, section headers and type scale: rows are the same 72 dp everywhere, every sync badge has its icon, and text sizes come from one scale. After review: Home shows whole names and events, and a long sync status moves under "Recent changes" at large text. Committed directly, no PR.
- 2026-12-02: The design tokens are approved and frozen: tests fail if the code and the token table disagree. On Android 12+ a "Wallpaper colors" switch in Account lets Home, People and profiles take their colors from the wallpaper. Fixed a crash when the main screen was rebuilt right after its menu was built, and a doubled line in the Account settings. After review: switching wallpaper colors reloads no screen (the new screens change colors in place, Account and Tree stay as they are), and pull-request CI now also checks the frozen color table. Committed directly, no PR.
- 2026-12-02: People dates read in the right order in Arabic and Hebrew, the bottom bar, person rows and cards fit at 200% text, and every portrait uses one initials rule (a name in several scripts gives "YA", not a mix of scripts; no name gives a silhouette). 12 screenshot goldens re-recorded. After review: the Profile family cards stack at 200% text and the Account portrait uses the same initials. Committed directly, no PR.
- 2026-12-02: Home, People, Profile and Account now draw from one color palette (`TreekinPalette`), so a color change happens in one place and reaches all four. They look the same as before (Profile in dark mode is up to 7/255 off per channel; the Account's dark "on primary" moved two steps). Committed directly, no PR.
- 2026-12-02: UI foundation for the new screens: one `TreekinTheme` (light, dark, system; wallpaper colors optional), a host for Compose screens, shared person, fact, photo, sync and empty-state components, and screenshot tests that fail when a look changes (12 reference images). Nothing visible changes yet: People is pixel-identical, the other screens move onto the theme later. Committed directly, no PR.
- 2026-12-02: Every new screen (Home, People, Profile, Account, Sync backlog, Conflict, Sign in) now draws in **Roboto Flex**, the design's font, from one bundled variable font (`assets/fonts/roboto_flex.ttf`, about 1.7 MB, SIL OFL text in `docs/licenses/`), used by Compose through `TreekinFont` and by the View screens through `TreekinTypeface`. Before Android 8 the weight axis is not available and the system font is used. Committed directly, no PR.
- 2026-12-02: The person profile opens on the **Profile card** from the design: green hero with portrait or initials, title, name, second name and life years, **Edit** and **Relative** buttons, status chips (Synced, waiting, failed or conflict, Private, Managed by you), then Life, About, Family, Photos and documents and On Geni with only what Geni returned, and a **More actions** sheet (diagram, families, make root, Geni photos, documents, videos, merge, keep offline, Open on Geni, delete with the local or Geni choice). "See all" opens the Events, Relatives or Media page and Back returns to the card; opening a page directly (a relative in the Relatives page) still shows the old pages. Light and dark match the artboards, Follow and Projects are not offered. Committed directly, no PR; plan notes in [profile-parity/README.md](profile-parity/README.md).
- 2026-12-02: The signed-in Geni screen is the **Account** screen from the design: account card with the profile count, **Sync with Geni** (live waiting count and a badge for items needing a choice, opens the backlog), switches for sending new photos, **Daily refresh** and **Birthday reminders** (tap the row to set the time), a **Sync network** choice (Wi-Fi only or also mobile data, for the daily refresh), **Light / Dark** appearance, Export and backup (GEDCOM and ZIP in expert mode, tree as PDF), Language, the legal links, Log out, and a bottom bar to Home, Tree and People. Appearance is Light or Dark only: the old Original look is retired and a stored `original` now reads as Light. Wallpaper colors are not built. Committed directly, no PR; plan notes in [settings-parity/README.md](settings-parity/README.md).
- 2026-12-01: Conflict is a full screen matching the design: both values of each conflicting field as tappable options, one choice per field, **Later** keeps the choices (and marks fields whose values changed for review), **Keep my choices** applies them with retry or reload on errors; opened from the account screen and from a Conflict card in Sync backlog. [#52](https://github.com/cheack/Treekin/pull/52)
- 2026-12-01: Sign in with Geni matches the design export: a centered Treekin tile, headline and three benefits, a full-width **Log in with Geni** button with the linked official Powered by Geni logo, the independent-app disclaimer and Privacy policy / Terms links, in light and dark. A signed-in visit keeps the account controls under a toolbar. Photo upload switch is hidden until the Account screen. [#51](https://github.com/cheack/Treekin/pull/51)

- 2026-12-01: Sync backlog (**Sync with Geni**) matches the design export in light and dark: a header with Back, a summary card counting waiting changes, sending, downloads and items that need you (with Offline or sign-in notes only when true), amber attention cards that open Geni account, one card of waiting rows and a progress card per download; it stays live and works offline (plan [2026-12-01-treekin-sync-backlog.md](2026-12-01-treekin-sync-backlog.md); PR [#50](https://github.com/cheack/Treekin/pull/50)).
- 2026-12-01: People is a Compose screen matching the design export: a large title, a pill search field, **On this device**, **Born** (years, from the birth record), **Place** and **Sort** chips that combine with the search and clear one by one, rows with photo or initials, years with GEDCOM qualifiers, place and Waiting, Conflict or Not uploaded marks; it works offline, a row opens the profile and Back restores the list, a person picker keeps the upstream list (plan [2026-12-01-treekin-people-screen.md](2026-12-01-treekin-people-screen.md); [PR #49](https://github.com/cheack/Treekin/pull/49)).
- 2026-12-01: Home is a Compose screen matching the design export (light and dark): cards that fit a two-line wedding date, initials avatars under photos, design copy and a Tree / People / Account bottom bar; screen is still under the app toolbar (PR [#48](https://github.com/cheack/Treekin/pull/48)).
- 2026-11-28: A Geni profile has a **Geni videos** menu: the videos Geni lists, download on demand and play offline from Media, upload of an MP4 up to 2.5 MB (queued offline, restart-safe, sent once), edit title, description and date, tag, untag, and a delete dialog with remove from this device, untag on Geni and (managed profiles, confirmed) delete on Geni (full-editing stage 7, PR 2). Geni cut off larger uploads in the sandbox, hence the cap. [#45](https://github.com/cheack/Treekin/pull/45)
- 2026-11-28: A Geni profile has a **Geni documents** menu: the documents Geni lists, download on demand and open in a viewer, upload of a PDF or image up to 5 MB (queued offline, restart-safe, sent once), edit title, description and date, tag, untag, and a delete dialog with remove from this device, untag on Geni and (managed profiles, confirmed) delete on Geni (full-editing stage 7, PR 1). Text documents are listed without a file: the API does not return their text. Video upload works in the sandbox and follows in PR 2. [#44](https://github.com/cheack/Treekin/pull/44)
- 2026-11-28: Photos of a Geni profile can be edited from the Media menu: title, description and date (single dates; Geni stores no range on a photo), set as main photo, tag another person, untag (full-editing stage 6). Edits queue offline, a conflict or refusal keeps the draft in the sync backlog, both profiles of a shared photo show the same details, and nothing is downloaded again. The API has no album route, so album create and rename stay on the site. [#42](https://github.com/cheack/Treekin/pull/42), [#43](https://github.com/cheack/Treekin/pull/43)
- 2026-11-28: A child or sibling can be added to a Geni tree as Birth, Adopted or Foster, and the lineage Geni returns shows on the Family screen and the Relatives tab, offline too (full-editing stage 5). The API cannot convert an existing child, so that stays on the site; `profile/add-sibling` cannot pick a family, so siblings go through the child routes. [#41](https://github.com/cheack/Treekin/pull/41)
- 2026-11-28: Facts of a Geni profile has a read-only "On Geni" section from the saved snapshot (relationship, residence, managers, claimed, curator, big-tree and merge flags, other timeline events, Open on Geni), and a new relative can be given an optional email that goes with the one add (full-editing stage 4). Sandbox: `events` is the whole family timeline, `email` and `phone_numbers` are never returned. [#39](https://github.com/cheack/Treekin/pull/39)
- 2026-11-28: Names in other languages sync with Geni: Modify has a language list (add from Geni's 138 locales, edit, remove) for people already saved; each language merges and conflicts on its own, labeled with the language; Facts rows of a language open Modify and cannot be moved or deleted. Sandbox: all eight name fields round-trip per locale, clearing every field removes the locale, an unsupported code fails the whole request (full-editing stage 3). [#38](https://github.com/cheack/Treekin/pull/38)
- 2026-11-28: Profiles can be made public or private and the sex can be unknown, synced with Geni: Modify has a Privacy switch (works for deceased people; a living person is always private on Geni, so it shows off and explained) and the sex chooser offers Unknown again, which clears the sex on Geni. Legacy "unknown" placeholders never write. Curator fields (`locked`, merge note) stay hidden: the sandbox never returns them and gives no way to tell a curator account (full-editing stage 2). [#37](https://github.com/cheack/Treekin/pull/37)
- 2026-11-28: Places keep their parts apart and sync with Geni: place name, city, county, state, country, three street lines and coordinates, for birth, baptism, death, burial, marriage and divorce. Editing a place name in the person editor changes only the place name (city and country stay); each part has its own row in the event screen and is saved or cleared alone; conflicts show street and coordinates. Changes queued before the upgrade no longer clear parts they never touched. The sandbox showed Geni stores coordinates only together with a place or address (full-editing stage 1 finished). [#36](https://github.com/cheack/Treekin/pull/36)
- 2026-11-27: Date ranges sync with Geni in both directions: "before 1900", "after 1900", "between 1840 and 1845" (also `FROM … TO …`), each end with its own "about", in the person editor and in the event screens (marriage and divorce included); a new date Geni cannot store is refused with the usual error. Ranges saved by older versions as a single date are not overwritten. Checked on the sandbox, which also showed that Geni keeps the parts of a place independent and drops event descriptions (full-editing stage 1, first half; places come next). [#35](https://github.com/cheack/Treekin/pull/35)
- 2026-11-26: In a Geni tree the person editor offers the fields Geni stores (first, middle and last name, birth surname, suffix, also known as, name title, display name, baptism, cause of death, burial, occupation, about me) and Facts → Event offers only Birth, Baptism, Occupation, Death and Burial; only changed fields are sent, older records make no extra write, and facts with local details are kept on a clear (PR [#34](https://github.com/cheack/Treekin/pull/34)).
- 2026-11-25: The trees list is hidden: the app opens straight on Home with a fade and Back from it closes the app; the drawer has Geni account, Sync backlog and Settings, and Tree settings has Info, Export GEDCOM and ZIP backup (expert) and Delete tree, with edits blocked during an export (PR [#33](https://github.com/cheack/Treekin/pull/33)).
- 2026-11-25: Every launch opens the saved tree on **Home** (the startup switch is gone; after a crash the list shows once); the diagram is called **Tree** in all shipped languages, with **Tree view settings**; the drawer has no Trees shortcut, Back from the tree leads to the trees list (PR [#32](https://github.com/cheack/Treekin/pull/32)).
- 2026-11-25: **Home screen** opens with the tree: upcoming birthdays, wedding anniversaries and memorial days, and recent profile updates, profiles added on Geni and people removed, with photos and icons, all from data on the device (PR [#31](https://github.com/cheack/Treekin/pull/31)).
- 2026-11-25: **Sync backlog** in the trees menu shows live what is sent to Geni, downloaded, waiting (with the reason) and what needs attention, also offline or signed out (PR [#30](https://github.com/cheack/Treekin/pull/30)).
- 2026-11-24: Treekin keeps one tree: the first Geni login creates it, later logins of the same account reopen it (offline too), another account is refused until the tree is deleted, and there is no other way to make a tree (no Add tree, GEDCOM or share-link import, backup restore) (PR [#29](https://github.com/cheack/Treekin/pull/29)).
- 2026-11-24: Settings → Appearance with Original, Geni Light (the default) and Geni Dark: the whole app and the family tree diagram change at once, and the choice survives a restart; Geni cards have gradients, framed photos or silhouettes, and a mourning band (PR [#28](https://github.com/cheack/Treekin/pull/28)).
- 2026-11-24: After a photo is deleted on Geni, an older profile response or a download already running no longer brings it back or replaces the new main photo, in the profile loader and the album download alike; this holds until the app restarts (PR [#27](https://github.com/cheack/Treekin/pull/27)).
- 2026-11-24: When a "Delete on Geni" of a main photo completes (also after reconnecting), the photo leaves the open profile's header and Media tab without reopening it, and a replacement main photo from Geni is shown; a photo with your title or note stays as your own (PR [#26](https://github.com/cheack/Treekin/pull/26)).
- 2026-11-24: A photo whose "Delete on Geni" is still queued is no longer downloaded again from the Geni album by a tap, "Download all" or "Keep offline"; failed or dismissed deletes and other trees do not block it (PR [#25](https://github.com/cheack/Treekin/pull/25)).
- 2026-11-24: A queued photo goes to Geni only while the saved tree and the link still match its owner to the profile on the job; an unclear match drops the waiting photo and a later save queues it again (PR [#24](https://github.com/cheack/Treekin/pull/24)).
- 2026-11-24: A newly added photo waits for the crop prompt and editor before it goes to Geni, so Geni gets the cropped image, or the original if you decline or cancel (PR [#23](https://github.com/cheack/Treekin/pull/23)).
- 2026-11-24: Photos uploaded to Geni are always re-encoded as fresh JPEGs, so GPS and other embedded metadata of the source file are no longer sent; the local original is untouched (PR [#22](https://github.com/cheack/Treekin/pull/22)).
- 2026-11-23: A queued "Delete on Geni" runs only under the Geni account that confirmed it; after signing in to another account it shows a failed change telling the user to sign back in and retry, and older queued deletes need a fresh confirmation; the person stays on the device until Geni confirms (PR [#21](https://github.com/cheack/Treekin/pull/21)).
- 2026-11-23: The Geni account screen has a Privacy policy link under Log in with Geni, also shown signed in and in unconfigured builds; a toast appears when no browser can open it; the policy opens through one shared `GeniPrivacyPolicy` (PR [#20](https://github.com/cheack/Treekin/pull/20)).
- 2026-11-23: Rotating the device during the Geni login return, tree creation or opening no longer loses the automatic open or makes a second tree or diagram; login state is kept in `GeniLoginViewModel` (PR [#19](https://github.com/cheack/Treekin/pull/19)).
- 2026-11-20: About screen shows a "not affiliated with Geni/MyHeritage" disclaimer and a privacy policy link; new tree launcher icon; `docs/PRIVACY.md` added (PR [#18](https://github.com/cheack/Treekin/pull/18)).
- 2026-11-20: Geni-first onboarding (PR [#17](https://github.com/cheack/Treekin/pull/17)): an empty trees list opens the Geni login; a fresh login creates and opens the account's tree; unsaved edits and the edit lock survive opening a tree after login; the import tool can upload photos and refuses Geni trees.
- 2026-11-20: Horizontal person cards (PR [#16](https://github.com/cheack/Treekin/pull/16)): diagram cards are all the same size, photo on the left, a coloured sex stripe and tint, straight elbow connection lines instead of curves; the login button reads "Log in with Geni"; a branding audit is in the roadmap.
- 2026-11-20: Premium advertisement hidden (PR [#15](https://github.com/cheack/Treekin/pull/15)): the About screen no longer offers FamilyGem Premium.
- 2026-11-20: Other tasks (PR [#14](https://github.com/cheack/Treekin/pull/14)): the example tree and the Premium messages say "Treekin" in every language; a weekly CI job trial-merges the original FamilyGem, builds and tests (fails when attention is needed). The NumberPicker divider needed no fix.
- 2026-11-20: Geni photos, part 5 (PR [#13](https://github.com/cheack/Treekin/pull/13)): Delete in a person's media tab on a Geni photo offers "Remove from this device" (the photo can be downloaded again from the album) or, on profiles you manage, "Delete on Geni" after a second confirmation (offline-safe, waits in the queue); the main Geni photo shows an explanation instead; photos deleted on Geni leave the device when the album is read. Stage 6 done.
- 2026-11-20: Geni photos, part 3 (PR [#11](https://github.com/cheack/Treekin/pull/11)): the person menu has "Geni photos": the album with thumbnails, tap a photo to download it or "Download all"; "Keep offline" can also fetch all album photos; when the main photo changes on Geni the old one stays on the device as an album photo.
- 2026-11-20: Geni photos, part 4 (PR [#12](https://github.com/cheack/Treekin/pull/12)): a photo added to a person of a Geni tree is uploaded to Geni (scaled to 2048 px, rotated upright), waits offline, shows failures in the account list; the first photo becomes the main one on Geni, later ones go to the album. The account screen has a switch "Send new photos to Geni" (on by default) to keep new photos on the device.
- 2026-11-19: Geni photos, part 2 (PR [#9](https://github.com/cheack/Treekin/pull/9)): the main Geni photo of each loaded person now downloads to the device and shows on the card and in the person's media; an unchanged photo is not downloaded again, a changed one replaces the old, one removed on Geni leaves the device. Also (PR [#10](https://github.com/cheack/Treekin/pull/10)): the `_GENI_ID` tag on the card can no longer be edited or deleted.
- 2026-11-18: Geni photos, part 1 (PR [#8](https://github.com/cheack/Treekin/pull/8)): the app can list, read, upload and delete Geni photos and download photo files safely (no token sent to photo hosts, size cap, cancellable). Nothing is visible to the user yet; the main photo comes next.
- 2026-11-18: UI rules for Geni trees (PR [#7](https://github.com/cheack/Treekin/pull/7)): sharing, merging and comparing are hidden for the Geni tree; unlinking a relative is refused with an explanation; deleting a person offers "Remove from this device" and, for profiles the user manages, "Delete on Geni" after a second confirmation; the user's own profile cannot be removed. Stage 5 done.

- 2026-11-18: Refresh and conflicts, part 3 (PR [#6](https://github.com/cheack/Treekin/pull/6)): Geni trees refresh daily on Wi-Fi and an open card re-checks Geni after an hour; profiles deleted on Geni leave the device unless edited locally (then the user chooses), merged profiles move to the survivor. Stage 4 done.
- 2026-11-17: Refresh and conflicts, part 2 (PR [#5](https://github.com/cheack/Treekin/pull/5)): the Geni account screen lists conflicts; for each field the user keeps their value or takes Geni's, and only kept values are uploaded.
- 2026-11-17: Refresh and conflicts, part 1 (PR [#4](https://github.com/cheack/Treekin/pull/4)): a load from Geni no longer overwrites an edit waiting for upload, and an upload no longer overwrites what someone changed on Geni meanwhile (other fields are merged, the same field stops as a conflict).
- 2026-11-17: Write path, part 3 (PR [#3](https://github.com/cheack/Treekin/pull/3)): edits of a Geni tree are uploaded after each save, offline changes wait for the network, and the Geni account screen shows waiting and failed changes. Stage 3 done.
- 2026-11-17: Write path, part 2 (PR [#2](https://github.com/cheack/Treekin/pull/2)): saved changes become upload jobs (updates of profiles and unions, new children, parents and partners), sent to Geni in order with retries, never adding a person twice. Not wired into the app yet.
- 2026-11-17: Write path, part 1 (PR [#1](https://github.com/cheack/Treekin/pull/1)): edits are compared with the Geni version field by field and turned into Geni update parameters; an upload queue in the sync database. Nothing is uploaded yet.
- 2026-11-17: The app is called Treekin (`net.cheack.treekin`), installs next to Family Gem; the repository is `cheack/Treekin`; CodeRabbit reviews PRs.
- 2026-11-16: Stage 2, read path: a Geni tree is created from the user's own profile; opening a person loads their relatives; relatives within 3 steps are prefetched in background; "Keep offline" downloads a branch. Checked on the sandbox and a Pixel 6.
- 2026-11-16: Stage 1: login to Geni with the mobile OAuth flow, encrypted token, API client with rate limiting.
