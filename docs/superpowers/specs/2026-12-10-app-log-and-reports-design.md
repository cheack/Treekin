# App log and problem reports: design

Date: 2026-12-10. Status: approved by the owner (2026-12-10).

## Intent

Treekin runs on phones the developer never sees. When something goes wrong (a crash, a sync job that fails, a Geni call that answers an error), the developer today has nothing: the few `Log.e/w` calls go to logcat, which lives only on the user's phone and is gone after a reboot.

The app should keep its own record of what it did and what failed, and, when a problem shows up, offer the user to send that record to the developer. The user decides every time; nothing leaves the phone on its own.

## Goals

- A local, size-capped app log: errors, warnings and the main actions (screens opened, sync jobs, Geni API calls, key user actions such as save, delete, merge, sign in and out).
- Crashes and freezes (ANR) recorded, and offered as a report on the next start.
- A "Send report" offer where errors are shown to the user, and "Send app log" / "Report a problem" in Settings › About.
- Two routes for a report: email to the developer, or a GitHub issue on `cheack/Treekin`.
- The log is safe to post in public: no tokens, no email addresses, no names of people from the tree.

## Non-goals

- Automatic upload, analytics, usage statistics, a server of our own.
- Hosted crash services (Crashlytics, Sentry, Bugsnag).
- Native (C/C++) crash capture beyond what Android's exit reasons give.
- Remote control of log levels.
- Changing upstream `Log` calls.

## Anti-goals (a failure even if it works)

- A token, an email address or the name of a living person in a report.
- Logging that slows the UI thread or fills the phone's storage.
- A report sent without the user seeing what it holds and tapping Send.
- Upstream files edited beyond one-line GENI-HOOKs.

## Constraints

- GPL-3.0: every library must be open source and GPL-compatible. Timber (Apache-2.0) is fine; Crashlytics is not.
- `minSdk` 23. Exit reasons (`ApplicationExitInfo`) exist only from API 30; below that, only crashes caught by our handler are reported.
- The privacy policy (needed under Geni's terms anyway) must state that the app keeps a local log and sends it only when the user chooses.
- Geni code stays in `app.familygem.geni`; upstream gets only listed hooks (`geni/UPSTREAM-HOOKS.md`).
- The developer's email address is not hard-coded in git: it comes from `credential.properties` (`reportEmail`) through `buildConfigField`; with no value, the email route is hidden and only GitHub is offered.

## Approaches

1. **Hosted crash service (Crashlytics or Sentry).** Automatic and has dashboards, but it sends data about living people to a third party without asking each time. Crashlytics is closed source and conflicts with the GPL. Sentry is open source but still uploads automatically, and running our own server is out of scope. Rejected.
2. **ACRA.** Open source and asks before sending, but it covers only crashes. Our most likely bugs are sync and API errors that do not crash, and ACRA records nothing about what led to them. Rejected.
3. **Own log file plus user-sent reports (chosen).** Timber writes to logcat and to a capped file with sensitive data removed as it is written. Android's exit reasons catch crashes and freezes. Reports go out only through the share sheet or a GitHub issue the user opens. Needs no server and no third-party service. This is what open-source apps such as Gadgetbridge and Meshtastic do.

Chosen by the owner: approach 3, with both routes, email and GitHub (2026-12-10).

## Design

### Where the code lives

- `geni/src/main/java/app/familygem/geni/log/` (module `:geni`): `AppLog` (install, levels), `FileLogTree`, `Redactor`, `ApiLogInterceptor`, `CrashRecorder`, `ExitReasons`, `ReportBuilder`. No UI.
- `app/src/geni/java/app/familygem/geni/report/`: `ReportOffer` (the "Send a report?" dialog), `ReportSender` (email and GitHub routes), screen and lifecycle breadcrumbs that need app classes.
- `.github/ISSUE_TEMPLATE/bug_report.yml`: the GitHub issue form.

### Logging

- **Facade:** Timber. Geni code (`geni/src/main`, `app/src/geni`) replaces `android.util.Log` with `Timber`. A lint rule or unit test keeps `android.util.Log` out of Geni code. Upstream code is left alone; its lines reach a report through the logcat snapshot (below).
- **Trees:** `DebugTree` in debug builds; `FileLogTree` in all builds.
- **Levels:** the file takes INFO and above in release builds, DEBUG and above in debug builds.
- **Line format:** one line per entry, `2026-12-10T12:03:04.123Z I GeniSync: Upload job 42 (UPDATE_PROFILE profile-36431) failed: 409`, followed by the stack trace when there is one. UTC timestamps.
- **Writing:** one background single-thread executor appends to `files/logs/app.log`. Nothing is written on the calling thread. When the file passes 1 MB it is renamed to `app.1.log` (replacing the old one), so the log holds at most about 2 MB. Lines older than 14 days are dropped at rotation. *(Builder's call: the numbers.)*
- **Setting:** none at first; the log is always on because it stays on the phone. Settings › About gets "Clear app log".

### What gets logged (the actions)

- **Screens:** `ActivityLifecycleCallbacks` plus `FragmentManager.FragmentLifecycleCallbacks` on `MainActivity` log "Screen ProfileActivity" at INFO. Class names only, no extras.
- **Geni API:** `ApiLogInterceptor` in `GeniClient`'s OkHttp chain: method, path without query, status, duration, `X-API-Rate-Remaining/Limit`, and for errors the Geni error type and message. Example: `GET profile-36431/immediate-family 200 340 ms rate 38/40`. Request and response bodies are never logged.
- **Sync:** `GeniSync`, the uploader and the loader log job start, finish and failure with job ID, type and Geni IDs; refresh start and end with counts; conflicts found.
- **User actions:** sign in or out (no account name), tree created, opened or deleted (tree ID), person saved, deleted or merged (GEDCOM ID and Geni ID), import and export (format, size).
- **Errors:** every place that now shows an error to the user also logs it at ERROR with its throwable.

### Removing sensitive data

- **Rule at the source:** Geni code logs IDs (GEDCOM `I12`, `profile-36431`, `union-10105`, tree IDs), never names, places, dates of living people, file names chosen by the user, or response bodies. Code review and the `Redactor` test fixtures check this.
- **`Redactor`** runs on every line and throwable text before it is written, and again on the logcat snapshot: `Bearer …`, `access_token=`, `refresh_token=`, `code=`, `code_verifier=`, `client_secret=` values; email addresses; `Authorization` and `Cookie` header values; signed photo URLs (`?hash=…`). Each is replaced with `[removed]`.
- **The report is shown before it goes:** the send dialog has a "See what is sent" link that opens the redacted text.

### Crashes and freezes

- **`CrashRecorder.install(app)`** is called from one GENI-HOOK in `Global.onCreate` after the upstream handler is set, so it wraps that handler. On an uncaught exception it writes the stack trace to the log synchronously (bypassing the executor) and drops a `files/logs/crash.pending` marker holding the time, then calls the wrapped handler.
- **`ExitReasons`** (API 30+): on start, `ActivityManager.getHistoricalProcessExitReasons(packageName, 0, 5)` is read; entries newer than the last one seen (time saved in `GeniSettings`) with reason `REASON_CRASH`, `REASON_CRASH_NATIVE` or `REASON_ANR` become a pending report, and `REASON_LOW_MEMORY` gets a log line. For an ANR, `getTraceInputStream()` is copied into the report (trimmed to the main thread and our package if it is very large).
- **Next start:** when a report is pending, the first screen shows "Treekin stopped unexpectedly last time. Send a report to help fix it?" with Send, See what is sent, and Not now. Each crash is offered once.

### Report contents

`ReportBuilder` writes `treekin-report-<UTC time>.zip` into the app's external files folder `reports/` (the existing FileProvider paths cover only external files, so no manifest change; the plan settled this, the first draft said `cache/reports/`). Reports older than a day are deleted at the next build. The zip holds:
- `info.txt`: app version name and code, build type, git commit, Android version and API level, device maker and model, app language, screen size class, Geni host (sandbox or www), signed in yes or no, tree count, upload queue size, whether exit reasons are available. No account ID.
- `app.log`, `app.1.log`.
- `logcat.txt`: `logcat -d -v threadtime --pid=<own pid>` (allowed for the app's own process without a permission), redacted, last 2,000 lines. It catches upstream log lines and system messages about our process.
- `anr-trace.txt` when there is one.
- `crash.txt` when the report is about a crash: the exception summary at the top.

### Sending

One dialog, two routes:
- **Email** (shown only when `BuildConfig.REPORT_EMAIL` is set): `ACTION_SEND` with `EXTRA_EMAIL`, subject `Treekin 0.1.0 (30) report`, a body asking "What were you doing when it happened?", and the zip through the existing `FileProvider` (`ClipData` plus `FLAG_GRANT_READ_URI_PERMISSION`), shown through a chooser.
- **GitHub:** first saves the zip to Downloads (MediaStore on API 29+, the app's external files folder below that), then opens `https://github.com/cheack/Treekin/issues/new?template=bug_report.yml&title=…&version=…&android=…&device=…&error=…` in the browser. The dialog says that issues are public and that the saved file must be attached by hand. URL parameters carry only short `info.txt` values and the exception class plus message (redacted), so the URL stays under 8 KB.
- **Issue form `bug_report.yml`:** fields "What happened", "Steps", "App version", "Android version", "Device", "Error", and a note to drop the saved `treekin-report-….zip` into the issue.

### Where the offer appears

- After a crash or freeze: on the next start (above).
- Where errors are shown: the sync failure dialogs in `SyncRecovery`, failed cards in the sync backlog, a failed sign-in, a failed tree creation or import. Each gets a "Send report" action that calls `ReportOffer.show(context, cause)`; the cause's summary goes to `crash.txt` and the issue title.
- Settings › About: "Report a problem" (same dialog, no cause) and "Clear app log".

### Upstream hooks

- `Global.onCreate`: `app.familygem.geni.log.AppLog.install(this); // GENI-HOOK app log and crash reports`, placed after the upstream handler is set.
- No other upstream edits expected: the main-screen offer goes into Geni-owned startup code (`StartupTree` / `MainShell`). Listed in `geni/UPSTREAM-HOOKS.md`.

### Strings

New strings in `geni_strings.xml` (English) and the Russian overlay, same as other Geni screens.

### Tests

- Unit (`:geni`): `Redactor` (tokens, emails, headers, signed URLs, no false hits on IDs and dates); `FileLogTree` rotation and the 14-day cut with a fake clock; `ApiLogInterceptor` line format via MockWebServer (no query, no body); `ExitReasons` filtering of seen and unseen entries with fakes; `ReportBuilder` zip contents and `info.txt` keys.
- A test fails if `android.util.Log` is imported in Geni code.
- Instrumented (through `am instrument`, never `connected*`): a crash thrown in a fixture leaves a pending report and the next start shows the offer; the email intent carries a readable attachment URI; the GitHub URL is valid and under 8 KB.
- Device check: a real crash and a forced ANR on the emulator (API 36) and on an API 29 or lower image if one is available.

### Delivery

Two PRs into `geni`:
1. **Log core:** Timber, `FileLogTree`, `Redactor`, `ApiLogInterceptor`, crash recorder, `ExitReasons`, breadcrumbs, migration of Geni `Log` calls, the hook. Nothing visible to the user yet.
2. **Reports:** `ReportBuilder`, `ReportSender`, the dialogs and entry points, About rows, issue form, `reportEmail` build field, privacy policy line.

A roadmap entry under "Other tasks" (or a new section 13) tracks both.

## Left to the builder

- Exact sizes and retention (1 MB × 2, 14 days, 2,000 logcat lines).
- The ANR trace trimming rule.
- Wording of the dialogs (short, plain, in the style of existing Geni strings).
- Whether the screen breadcrumbs for Compose pages inside `MainActivity` come from the page stack (`MainActivity.pages`) or from fragment callbacks.
