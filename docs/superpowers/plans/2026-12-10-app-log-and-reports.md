# App log and problem reports Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Treekin keeps a capped, redacted local log of errors and main actions, records crashes and freezes, and lets the user send a report by email or as a GitHub issue.

**Architecture:** Timber is the facade; a `FileLogTree` appends redacted lines on one background thread to `files/logs/app.log` (rotating to `app.1.log`). A crash recorder and Android's exit reasons create a pending report, offered on the next start. Reports are zips in the app's external files folder, sent through the share sheet (email) or saved to Downloads beside a pre-filled GitHub issue link. All of it lives in `:geni` (`app.familygem.geni.log`, `app.familygem.geni.report`), with one upstream hook in `Global.onCreate`.

**Tech Stack:** Kotlin, Timber 5.0.1 (Apache-2.0), OkHttp 5.5 interceptor, `ApplicationExitInfo` (API 30+), `java.util.zip`, `FileProvider`, MediaStore Downloads (API 29+), Compose (About screen), JUnit 4 + MockWebServer (JVM tests in `:geni`), `am instrument` for device tests.

**Spec:** `docs/superpowers/specs/2026-12-10-app-log-and-reports-design.md`

## Global Constraints

- Nothing leaves the phone without the user's tap; no automatic upload, no hosted crash service.
- No token, email address or person name in the log or a report. Geni code logs IDs only (`I12`, `profile-36431`, `union-10105`, tree IDs); request and response bodies are never logged.
- Redaction patterns replaced with `[removed]`: `Bearer <token>`, values of `access_token`, `refresh_token`, `code`, `code_verifier`, `client_secret`, `hash` query/form parameters, email addresses, `Authorization` and `Cookie` header values.
- Log writing never runs on the calling thread, except the synchronous crash write.
- File log: INFO and above in release, DEBUG and above in debug; rotate at 1,000,000 bytes to `app.1.log`; lines older than 14 days dropped at rotation.
- Logcat snapshot: `logcat -d -v threadtime --pid=<own pid>`, last 2,000 lines, redacted.
- Reports older than 1 day are deleted when a new one is built.
- The GitHub issue URL stays under 8,192 characters and carries no log content.
- `reportEmail` comes from `credential.properties`; empty or missing hides the email route. The build works without the file.
- Upstream: only the one-line GENI-HOOK in `Global.onCreate`, listed in `geni/UPSTREAM-HOOKS.md`. Upstream `Log` calls stay.
- Strings in `geni/src/main/res/values/geni_strings.xml` and `values-ru/geni_strings.xml`, prefix `geni_`.
- Instrumented tests run through `installDebug installDebugAndroidTest` + `adb shell am instrument`, never `connected*` (it uninstalls the app). `am instrument` exits 0 on failure: check for `OK (`.
- Commits: Conventional Commits, scope `log` (PR 1) or `report` (PR 2), Co-Authored-By trailer; one concern per commit.

## Review Focus

1. **A throwable whose message contains a token or an email** (OkHttp exceptions quote URLs; Geni errors may quote input): the stack trace text must be redacted too, not only the message. Test: `Redactor` on a `Throwable` with a URL carrying `access_token=` in its message (Task 1, `redactsThrowableText`).
2. **Two processes or two threads writing at once, and a crash while the executor holds a line:** lines must not interleave mid-line, and the crash line must reach the file before the process dies. Test: `LogFileTest.concurrentAppendsKeepWholeLines` and `CrashRecorderTest.writesBeforeChaining` (Tasks 2, 3).
3. **No room left on the device, or the logs folder deleted while the app runs:** logging must fail quietly, never crash the app or loop logging its own failure. Test: `LogFileTest.unwritableDirIsIgnored` (Task 2).
4. **The same crash offered twice** (crash marker plus the matching `REASON_CRASH` exit entry, or a restart before the user answers): one offer per event, and "Not now" settles it. Test: `PendingReportsTest.markerAndExitEntryAreOneReport` (Task 5).
5. **No email app, or no browser installed:** the send actions must show a short message, not crash. Test: `ReportSenderTest.noEmailAppShowsMessage` (instrumented, Task 10).

---

## PR 1: log core (branch `geni-log-1`)

### Task 1: Timber and the redactor

**Files:**
- Modify: `geni/build.gradle` (dependencies)
- Create: `geni/src/main/java/app/familygem/geni/log/Redactor.kt`
- Test: `geni/src/test/java/app/familygem/geni/log/RedactorTest.kt`

**Interfaces:**
- Produces: `object Redactor { fun redact(text: String): String; fun redact(error: Throwable): String }`. The second returns the full stack trace text (`Throwable.stackTraceToString()`) redacted.

- [x] **Step 1:** Add `api 'com.jakewharton.timber:timber:5.0.1'` to `geni/build.gradle` (`api` so `app/src/geni` code sees it).
- [x] **Step 2: Write the failing tests** in `RedactorTest`:
  - `redactsBearer`: `"Authorization: Bearer abc123XYZ"` → contains no `abc123XYZ`, contains `[removed]`.
  - `redactsQueryAndFormParams`: `"GET /api/profile?access_token=t0k&fields=id"` → `"GET /api/profile?access_token=[removed]&fields=id"`; same for `refresh_token`, `code`, `code_verifier`, `client_secret`, `hash` (signed photo URL `...jpg?hash=a1b2.1765000000`).
  - `redactsEmail`: `"invite sent to ann.lee+x@mail.example.org"` → no `@mail.example.org`.
  - `redactsCookieHeader`: `"Cookie: _geni_session=zzz"` → no `zzz`.
  - `keepsIds`: `"profile-36431 union-10105 I12 tree 3 2026-12-10T12:03:04.123Z 409"` unchanged.
  - `redactsThrowableText`: `IOException("failed https://sandbox.geni.com/api/user?access_token=SECRET")` → `redact(error)` contains `IOException`, not `SECRET`.
- [x] **Step 3:** Run `:geni:testDebugUnitTest --tests '*RedactorTest'`; expected FAIL (unresolved `Redactor`).
- [x] **Step 4:** Implement `Redactor` with precompiled regexes (case-insensitive parameter names; email regex `[\w.+-]+@[\w-]+(\.[\w-]+)+`).
- [x] **Step 5:** Run the tests; expected PASS.
- [x] **Step 6:** Commit `build(log): add Timber and a redactor for log lines`.

### Task 2: The log file and its Timber tree

**Files:**
- Create: `geni/src/main/java/app/familygem/geni/log/LogFile.kt`, `geni/src/main/java/app/familygem/geni/log/FileLogTree.kt`
- Test: `geni/src/test/java/app/familygem/geni/log/LogFileTest.kt`, `FileLogTreeTest.kt`

**Interfaces:**
- Consumes: `Redactor.redact(String)`, `Redactor.redact(Throwable)`.
- Produces:
  - `class LogFile(dir: File, maxBytes: Long = 1_000_000, keepMillis: Long = 14 * 86_400_000L, now: () -> Long = System::currentTimeMillis)` with `@Synchronized fun append(text: String)` (writes text plus `\n`, rotates first when the file would pass `maxBytes`), `fun files(): List<File>` (existing ones, older first: `app.1.log`, `app.log`), `fun clear()`. Every `IOException` is swallowed.
  - `class FileLogTree(file: LogFile, minPriority: Int, executor: Executor = Executors.newSingleThreadExecutor(), now: () -> Long = System::currentTimeMillis) : Timber.Tree()` with `fun format(priority: Int, tag: String?, message: String, t: Throwable?): String` and `fun writeNow(priority: Int, tag: String?, message: String, t: Throwable?)` (bypasses the executor, for crashes).
  - Line format: `"<ISO-8601 UTC millis> <V|D|I|W|E|A> <tag or ->: <message>"`, then the redacted stack trace lines when `t != null`; e.g. `2026-12-10T12:03:04.123Z E GeniSync: Uploads of tree 3 stopped`.

- [x] **Step 1: Write the failing tests:**
  - `LogFileTest.rotatesAtMax`: `maxBytes = 100`, append 30 lines of 10 chars → `files()` is `[app.1.log, app.log]`, `app.log` ≤ 100 bytes, no third file.
  - `LogFileTest.dropsOldLinesAtRotation`: with a fake clock, lines whose leading timestamp is older than `keepMillis` are gone from `app.1.log` after rotation; newer ones stay.
  - `LogFileTest.concurrentAppendsKeepWholeLines`: 8 threads × 500 appends of `"t<i>-<n>-xxxxxxxx"` → every line in both files matches `^t\d-\d+-x{8}$`.
  - `LogFileTest.unwritableDirIsIgnored`: `dir` is a regular file → `append` does not throw; `files()` is empty.
  - `FileLogTreeTest.formatsLine`: fixed clock `Instant.parse("2026-12-10T12:03:04.123Z").toEpochMilli()` → `format(Log.ERROR, "GeniSync", "Job 42 failed", null)` == `"2026-12-10T12:03:04.123Z E GeniSync: Job 42 failed"`.
  - `FileLogTreeTest.redactsMessageAndTrace`: message with `access_token=x1` and a throwable with an email → written text has neither.
  - `FileLogTreeTest.skipsBelowMinPriority`: `minPriority = Log.INFO`, a DEBUG line is not written (use a direct executor `Executor { it.run() }`).
  - JVM note: `android.util.Log` constants are compile-time ints, fine in JVM tests; call no `Log` methods.
- [x] **Step 2:** Run them; expected FAIL.
- [x] **Step 3:** Implement `LogFile` (rotation: rename `app.log` to `app.1.log` after filtering it to lines whose timestamp prefix parses and is within `keepMillis`; lines without a timestamp, i.e. stack trace lines, follow the fate of the line above) and `FileLogTree` (`isLoggable` = priority ≥ `minPriority`; `log()` formats on the caller, then `executor.execute { file.append(line) }`).
- [x] **Step 4:** Run them; expected PASS.
- [x] **Step 5:** Commit `feat(log): keep a capped app log file on the device`. (User-visible only through later reports, but it is new behavior.)

### Task 3: Installing the log, recording crashes, the upstream hook

**Files:**
- Create: `geni/src/main/java/app/familygem/geni/log/AppLog.kt`, `CrashRecorder.kt`, `Breadcrumbs.kt`
- Modify: `app/src/main/java/app/familygem/Global.java` (after `Thread.setDefaultUncaughtExceptionHandler(exceptionHandler);`), `geni/UPSTREAM-HOOKS.md`
- Test: `geni/src/test/java/app/familygem/geni/log/CrashRecorderTest.kt`

**Interfaces:**
- Consumes: `LogFile`, `FileLogTree` (Task 2).
- Produces:
  - `object AppLog { fun install(app: Application); fun files(context: Context): List<File>; fun clear(context: Context); fun dir(context: Context): File }`. `dir` = `File(context.filesDir, "logs")`. `install` plants `Timber.DebugTree()` when `BuildConfig.DEBUG`, plants `FileLogTree(minPriority = if (BuildConfig.DEBUG) Log.DEBUG else Log.INFO)`, installs `CrashRecorder`, registers `Breadcrumbs`, and logs `I AppLog: Start <versionName> (<versionCode>) API <sdk>`. Idempotent.
  - `class CrashRecorder(tree: FileLogTree, markerFile: File, now: () -> Long, next: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler`. On a crash: `tree.writeNow(Log.ASSERT, "Crash", "Uncaught in <thread name>", e)`, writes `markerFile` (`crash.pending` in `AppLog.dir`) with the crash time in millis and the first line of `Redactor.redact(e)`, then calls `next`. Each step is in its own try so a failure there still reaches `next`.
  - `class Breadcrumbs : Application.ActivityLifecycleCallbacks`: on create and resume logs `I Screen: <Activity simple name> <created|resumed>`; for `FragmentActivity` registers `FragmentManager.FragmentLifecycleCallbacks` (recursive) logging `I Screen: <Fragment simple name> resumed`. Class names only, never intent extras or titles.

- [x] **Step 1: Write the failing tests** (`CrashRecorderTest`, temp dir, direct executor):
  - `writesBeforeChaining`: `next` checks in its body that the log file already contains `A Crash: Uncaught in main` and that the marker exists; the test asserts `next` ran.
  - `chainsEvenIfWritingFails`: log dir is a regular file → `next` still called with the same throwable.
  - `markerHoldsTimeAndRedactedSummary`: exception message with `access_token=s` → marker text starts with the clock millis and has no `s` token value.
- [x] **Step 2:** Run; expected FAIL.
- [x] **Step 3:** Implement `CrashRecorder`, `AppLog`, `Breadcrumbs`. `install` takes `Thread.getDefaultUncaughtExceptionHandler()` as `next`, so it wraps upstream's handler (which still skips the next tree load).
- [x] **Step 4:** Add the hook line in `Global.onCreate`, right after `Thread.setDefaultUncaughtExceptionHandler(exceptionHandler);`:
  `app.familygem.geni.log.AppLog.INSTANCE.install(this); // GENI-HOOK app log and crash reports`
  and the row in `geni/UPSTREAM-HOOKS.md`: `app/src/main/java/app/familygem/Global.java` | `AppLog.INSTANCE.install(this)` after the upstream exception handler is set | Local app log, screen breadcrumbs and crash recording for problem reports.
- [x] **Step 5:** Run `:geni:testDebugUnitTest :app:assembleDebug`; expected PASS / build OK.
- [x] **Step 6:** On the emulator: install, open a few screens, then `adb shell run-as net.cheack.treekin cat files/logs/app.log` shows `Start`, `Screen:` lines.
- [x] **Step 7:** Commit `feat(log): record screens and crashes in the app log` (hook in the same commit).

### Task 4: Geni API calls in the log

**Files:**
- Create: `geni/src/main/java/app/familygem/geni/log/ApiLogInterceptor.kt`
- Modify: `geni/src/main/java/app/familygem/geni/Geni.kt:59` (`client()` passes an `http` built from `GeniClient`'s current defaults plus `.addInterceptor(ApiLogInterceptor())`), and `TokenEndpoint`'s client the same way if it builds its own.
- Test: `geni/src/test/java/app/familygem/geni/log/ApiLogInterceptorTest.kt`

**Interfaces:**
- Produces: `class ApiLogInterceptor(private val sink: (priority: Int, line: String) -> Unit = { p, l -> Timber.tag("GeniApi").log(p, l) }, private val clock: () -> Long = System::nanoTime) : Interceptor`. Line: `"<METHOD> <encodedPath without /api/ prefix> <code> <ms> ms rate <remaining>/<limit>"` (rate part only when both headers exist). INFO for 2xx/3xx, WARN for 4xx/5xx plus `" error <Geni error type>: <message>"` read with `response.peekBody(4096)` and Gson (`error.type`, `error.message`), redacted; on `IOException`: WARN `"<METHOD> <path> failed: <exception class>"` and rethrow.
- Keep the default `GeniClient` constructor value (tests rely on it): move the builder chain into `companion object { fun defaultHttp(): OkHttpClient.Builder }` and use `defaultHttp().build()` as the default; `Geni.client` uses `defaultHttp().addInterceptor(ApiLogInterceptor()).build()`.

- [x] **Step 1: Write the failing tests** with MockWebServer and a list sink:
  - `logsMethodPathStatusRate`: response 200 with `X-API-Rate-Remaining: 38`, `X-API-Rate-Limit: 40` for `GET /api/profile-1/immediate-family?access_token=x&fields=id` → one INFO line starting `GET profile-1/immediate-family 200 ` and ending `rate 38/40`; no `?`, no `access_token`.
  - `logsGeniErrorOnFailure`: 401 with body `{"error":{"type":"OAuthException","message":"Invalid token"}}` → WARN line contains `401` and `OAuthException: Invalid token`; the caller still reads the full body.
  - `logsIoFailureAndRethrows`: server shut down → `IOException` thrown, WARN line contains `failed:`.
  - `neverLogsBodies`: POST with form `names[en-US][first_name]=Anna` → no `Anna` in any line.
- [x] **Step 2:** Run; expected FAIL.
- [x] **Step 3:** Implement the interceptor and wire it in `Geni.client`.
- [x] **Step 4:** Run `:geni:testDebugUnitTest`; expected PASS (all existing client tests too).
- [x] **Step 5:** Commit `feat(log): log Geni API calls without their contents`.

### Task 5: Crashes and freezes from Android's exit reasons

**Files:**
- Create: `geni/src/main/java/app/familygem/geni/log/PendingReports.kt`
- Modify: `geni/src/main/java/app/familygem/geni/GeniSettings.kt` (two keys)
- Test: `geni/src/test/java/app/familygem/geni/log/PendingReportsTest.kt`

**Interfaces:**
- Consumes: `crash.pending` marker (Task 3), `AppLog.dir`.
- Produces:
  - `data class ExitEntry(val timestamp: Long, val kind: Kind, val description: String?) { enum class Kind { CRASH, NATIVE_CRASH, ANR, LOW_MEMORY } }`
  - `data class PendingReport(val timestamp: Long, val kind: ExitEntry.Kind, val summary: String?, val anrTrace: String?)`
  - `object PendingReports { fun select(entries: List<ExitEntry>, marker: Pair<Long, String>?, lastSeen: Long): PendingReport?` (pure: newest unseen CRASH/NATIVE_CRASH/ANR; a marker within 10 s of a CRASH entry is the same event and gives its summary; a marker alone gives a CRASH; LOW_MEMORY never gives a report) `; fun read(context: Context): PendingReport?` (API 30+: `getHistoricalProcessExitReasons(packageName, 0, 5)` mapped to `ExitEntry`, ANR trace from `getTraceInputStream()` capped at 256 KB and redacted; logs a `W Exit:` line for each unseen LOW_MEMORY; below API 30 marker only) `; fun settle(context: Context, report: PendingReport)` (stores `report.timestamp` as last seen, deletes the marker) `}`
  - `GeniSettings.lastExitSeen(context): Long` / `setLastExitSeen(context, value: Long)`.
  - First run: when `lastExitSeen` is 0, `read` stores the newest entry time and returns null (old history from before this version is not offered).

- [x] **Step 1: Write the failing tests** for `select`:
  - `newestUnseenCrash`: entries at 100 (CRASH), 200 (ANR), lastSeen 150 → ANR at 200.
  - `seenGivesNull`: all entries ≤ lastSeen, no marker → null.
  - `markerAndExitEntryAreOneReport`: marker `(10_000, "IllegalStateException: x")` and CRASH at 12_000 → one report, timestamp 12_000, summary `"IllegalStateException: x"`.
  - `markerAloneIsCrash`: no entries, marker → CRASH report with its summary.
  - `lowMemoryIsNoReport`: only LOW_MEMORY unseen → null.
- [x] **Step 2:** Run; expected FAIL.
- [x] **Step 3:** Implement `PendingReports` and the two `GeniSettings` functions.
- [x] **Step 4:** Run; expected PASS.
- [x] **Step 5:** Commit `feat(log): notice crashes and freezes of the last run`.

### Task 6: Geni code logs through Timber, with sync and user actions

**Files:**
- Modify: the 22 files that import `android.util.Log` under `geni/src/main` and `app/src/geni` (list: `git grep -l "android.util.Log" geni/src/main app/src/geni`); `app/src/geni/java/app/familygem/geni/GeniSync.kt`; the uploader and loader in `geni/src/main/java/app/familygem/geni/sync/`; `GeniLoginActivity.kt` (sign in/out, tree created); `GeniMerge.kt`; `GeniGlue.kt` (`onTreeSaved`, `handleDelete`).
- Test: `geni/src/test/java/app/familygem/geni/log/NoPlainLogTest.kt`

**Interfaces:**
- Consumes: Timber (planted by `AppLog.install`).
- Produces: log lines (tags stay as today: `GeniSync`, plus `GeniApi`, `Screen`, `Crash`, `Exit`, `AppLog`, `GeniAuth`, `GeniTree`).

- [x] **Step 1: Write the failing test** `NoPlainLogTest.geniCodeUsesTimber`: walks `File("src/main/java")` and `File("../app/src/geni/java")` (the test's working dir is the `geni` module) and fails listing every `.kt` file containing `android.util.Log` or a fully-qualified `android.util.Log.` call.
- [x] **Step 2:** Run; expected FAIL with the 22 files.
- [x] **Step 3:** Replace `Log.x(TAG, msg, e)` with `Timber.tag(TAG).x(e, msg)` (Timber puts the throwable first) and drop the imports. Check every message: no names, places, titles or file names chosen by the user; IDs only.
- [x] **Step 4:** Add INFO lines: upload job start/finish/failure with job ID, `JobKind` and Geni ID (in the uploader); refresh start and end with counts; conflict found (job ID); sign in and sign out (no account name or ID); Geni tree created or opened (tree ID); profile delete and merge (GEDCOM and Geni IDs); `GeniGlue.onTreeSaved` (tree ID, planned job count).
- [x] **Step 5:** Run `:geni:testDebugUnitTest :app:assembleDebug`; expected PASS.
- [ ] **Step 6:** Emulator: sign-in screen, open a person (immediate-family call), edit and save → `app.log` shows `GeniApi` and `GeniSync` lines with IDs only. Grep the file for the person's first name: no hit.
- [x] **Step 7:** Commit `refactor(log): send Geni log lines through Timber` (the migration), then `feat(log): log sync jobs and account actions` (the new lines) as two commits.

### Task 7: PR 1 wrap-up

- [x] **Step 1:** Add section "13. App log and problem reports" to `docs/superpowers/plans/README.md` with two items (PR 1 log core, PR 2 reports) pointing to this plan; tick PR 1 when merged.
- [x] **Step 2:** Commit `docs(roadmap): add the app log and reports stage`.
- [x] **Step 3:** (dropped: owner asked for direct commits to `geni`, no PRs) Push `geni-log-1`, open the PR into `geni`, run the CodeRabbit loop, merge with `--merge`, add the progress-log line, delete the branch.

---

## PR 2: reports (branch `geni-log-2`, from `geni` after PR 1)

### Task 8: Report info and the report zip

**Files:**
- Create: `geni/src/main/java/app/familygem/geni/report/ReportInfo.kt`, `ReportBuilder.kt`, `Logcat.kt`
- Modify: `geni/build.gradle` (`buildConfigField 'String', 'GIT_COMMIT'` from `providers.exec { commandLine 'git', 'rev-parse', '--short', 'HEAD' }`, `""` when git fails)
- Test: `geni/src/test/java/app/familygem/geni/report/ReportBuilderTest.kt`

**Interfaces:**
- Consumes: `AppLog.files`, `PendingReport` (Task 5), `Redactor`.
- Produces:
  - `data class ReportInfo(val appVersion: String, val versionCode: Long, val buildType: String, val gitCommit: String, val android: String, val api: Int, val device: String, val language: String, val screen: String, val geniHost: String, val signedIn: Boolean, val trees: Int, val queued: Int, val exitReasons: Boolean) { fun toText(): String }` (`key: value` lines in that order) and `companion object { suspend fun collect(context: Context): ReportInfo }` (trees from `GeniTrees`/`Geni.host`, queue size from `Geni.store(...).allJobs()` pending + sending + failed; `screen` = `"<widthDp>x<heightDp> dp"`).
  - `class ReportBuilder(private val dir: File, private val now: () -> Long = System::currentTimeMillis) { fun build(info: ReportInfo, logs: List<File>, logcat: String?, pending: PendingReport?, cause: String?): File }` → `dir/treekin-report-<yyyyMMdd-HHmmss UTC>.zip` with `info.txt`, each log file by name, `logcat.txt` (if non-null), `anr-trace.txt` (if `pending?.anrTrace`), `crash.txt` (if `pending` or `cause`: kind, time, summary/cause). Deletes `treekin-report-*.zip` in `dir` older than 86,400,000 ms. `dir` = `context.getExternalFilesDir("reports")` (covered by the existing `provider_paths.xml` `external-files-path`).
  - `object Logcat { fun snapshot(): String? }`: runs `logcat -d -v threadtime --pid=<Process.myPid()>`, keeps the last 2,000 lines, returns `Redactor.redact(text)`; null on any failure.

- [x] **Step 1: Write the failing tests:**
  - `zipHoldsExpectedEntries`: two temp log files, logcat `"x"`, pending ANR with trace → entry names exactly `info.txt, app.1.log, app.log, logcat.txt, anr-trace.txt, crash.txt`.
  - `noOptionalEntriesWhenAbsent`: logcat null, pending null, cause null → only `info.txt` and the logs.
  - `infoTextKeys`: `info.txt` lines start with `appVersion:`, `versionCode:`, … `exitReasons:` in declaration order.
  - `deletesOldReports`: a `treekin-report-old.zip` with `lastModified` 2 days before the clock is gone after `build`; one from 1 hour before stays.
- [x] **Step 2:** Run; expected FAIL.
- [x] **Step 3:** Implement with `ZipOutputStream`; `collect` and `Logcat` are Android-only and not unit-tested.
- [x] **Step 4:** Run; expected PASS.
- [x] **Step 5:** Commit `feat(report): build a problem report zip`.

### Task 9: Email and GitHub routes

**Files:**
- Create: `geni/src/main/java/app/familygem/geni/report/ReportSender.kt`, `ReportLinks.kt`, `.github/ISSUE_TEMPLATE/bug_report.yml`
- Modify: `geni/build.gradle` (read `credential.properties` like `app/build.gradle` does; `buildConfigField 'String', 'REPORT_EMAIL'`, `""` when missing)
- Test: `geni/src/test/java/app/familygem/geni/report/ReportLinksTest.kt`

**Interfaces:**
- Consumes: `ReportInfo`, the zip from `ReportBuilder`.
- Produces:
  - `object ReportLinks { const val MAX_URL = 8_192; fun githubIssue(info: ReportInfo, error: String?): String; fun emailSubject(info: ReportInfo): String }`. URL: `https://github.com/cheack/Treekin/issues/new?template=bug_report.yml&title=<"Problem: " + error first line, or "Problem report">&version=<appVersion (versionCode)>&android=<android, API api>&device=<device>&error=<redacted error>`; the `error` value is cut until the whole URL is < `MAX_URL`. Subject: `"Treekin <appVersion> (<versionCode>) report"`.
  - `object ReportSender { fun canEmail(): Boolean` (`BuildConfig.REPORT_EMAIL.isNotBlank()`) `; fun email(activity: Activity, zip: File, info: ReportInfo)` (`ACTION_SEND`, type `application/zip`, `EXTRA_EMAIL`, subject, body `R.string.geni_report_email_body`, `EXTRA_STREAM` + `ClipData` from `FileProvider.getUriForFile(activity, activity.packageName + ".provider", zip)`, `FLAG_GRANT_READ_URI_PERMISSION`, through `Intent.createChooser`; `ActivityNotFoundException` → toast `geni_report_no_email_app`) `; fun saveToDownloads(context: Context, zip: File): Boolean` (API 29+: MediaStore `Downloads` with `RELATIVE_PATH = Environment.DIRECTORY_DOWNLOADS`; below: leaves it in the external files folder and returns false) `; fun openGithub(activity: Activity, info: ReportInfo, error: String?)` (`ACTION_VIEW`; no browser → toast `geni_report_no_browser`) `}`
  - Issue form fields (ids used by the URL): `version`, `android`, `device`, `error` (inputs/textarea), `what` "What happened?" (required), `steps` "Steps to reproduce", and a markdown note: "Drop the saved `treekin-report-….zip` from Downloads here. Issues are public; the report has no names or tokens."

- [x] **Step 1: Write the failing tests** (`ReportLinksTest`):
  - `githubUrlHasFields`: parsed with `toHttpUrl()`, query `template` = `bug_report.yml`, `version` = `0.1.0 (30)`, `android` contains `API 36`.
  - `githubUrlStaysUnderLimit`: error of 20,000 chars → URL length < 8,192 and still has `version`.
  - `githubUrlErrorIsRedacted`: error with `refresh_token=abc` → URL does not contain `abc`.
  - `emailSubjectFormat`: `"Treekin 0.1.0 (30) report"`.
- [x] **Step 2:** Run; expected FAIL.
- [x] **Step 3:** Implement `ReportLinks`, `ReportSender`, the build field and the issue form.
- [x] **Step 4:** Run `:geni:testDebugUnitTest :app:assembleDebug` with and without `reportEmail` in `credential.properties`; expected PASS both.
- [x] **Step 5:** Commit `feat(report): send a report by email or as a GitHub issue`.

### Task 10: The report dialog and the offer after a crash

**Files:**
- Create: `geni/src/main/java/app/familygem/geni/report/ReportOffer.kt`
- Modify: `geni/src/main/java/app/familygem/geni/log/AppLog.kt` (registers the offer's lifecycle callback), `geni/src/main/res/values/geni_strings.xml`, `values-ru/geni_strings.xml`
- Test: `app/src/androidTest/java/app/familygem/geni/ReportOfferTest.kt`, `ReportSenderTest.kt`

**Interfaces:**
- Consumes: `PendingReports.read/settle`, `ReportInfo.collect`, `ReportBuilder`, `Logcat.snapshot`, `ReportSender`, `AppLog.files`.
- Produces: `object ReportOffer { fun show(activity: AppCompatActivity, cause: Throwable? = null, pending: PendingReport? = null); fun afterCrash(): Application.ActivityLifecycleCallbacks }`.
  - `show`: an `AlertDialog` titled `geni_report_title` ("Send a problem report") with text `geni_report_text` (what is in it, that names and tokens are left out), a "See what is sent" link (opens a second dialog with a scrollable, selectable `info.txt` + the last 200 log lines + crash summary), and buttons: positive "Email" (only if `canEmail()`), neutral "GitHub", negative "Not now". The zip is built on `Dispatchers.IO` when a route is chosen. GitHub: save to Downloads, then a short dialog `geni_report_github_hint` ("Saved to Downloads as <name>. Attach it to the issue. Issues are public.") with Continue → `openGithub`. `cause` text = `Redactor.redact(cause)`'s first line.
  - `afterCrash`: on the first `onActivityResumed` of an `AppCompatActivity` in the process, reads `PendingReports.read` off the main thread; if a report is pending, shows `show(activity, pending = it)` with title `geni_report_crash_title` ("Treekin stopped unexpectedly") and calls `settle` when any button is chosen or the dialog is cancelled. Once per process.
- Strings (en; ru translated): `geni_report_title`, `geni_report_crash_title`, `geni_report_anr_title` ("Treekin stopped responding"), `geni_report_text`, `geni_report_see`, `geni_report_email`, `geni_report_github`, `geni_report_not_now`, `geni_report_github_hint`, `geni_report_email_body` ("What were you doing when it happened?"), `geni_report_no_email_app`, `geni_report_no_browser`, `geni_report_failed`, `geni_report_send`, `geni_about_report`, `geni_about_clear_log`, `geni_about_log_cleared`.

- [x] **Step 1: Write the failing instrumented tests:**
  - `ReportOfferTest.pendingCrashOffersOnce`: write a `crash.pending` marker, set `lastExitSeen` to now − 1 min, launch `SettingsActivity` → dialog with `geni_report_crash_title` shown; press Not now; relaunch → no dialog.
  - `ReportSenderTest.emailIntentHasReadableZip` (add `androidTestImplementation 'androidx.test.espresso:espresso-intents'` at the version of the other Espresso artifacts in `app/build.gradle`): with Espresso-Intents stubbing, `email()` sends a chooser whose target has `EXTRA_STREAM` with a `content://net.cheack.treekin.provider/` URI that `contentResolver.openInputStream` reads as a zip.
  - `ReportSenderTest.noEmailAppShowsMessage`: `email()` on an activity whose `startActivity` throws `ActivityNotFoundException` (a test activity overriding it) → no exception escapes; the test checks the returned value: make `email` return `false` when nothing could handle it (`fun email(...): Boolean`).
- [x] **Step 2:** `installDebug installDebugAndroidTest`, `am instrument -e class app.familygem.geni.ReportOfferTest,app.familygem.geni.ReportSenderTest`; expected FAIL.
- [x] **Step 3:** Implement `ReportOffer` and the strings; register `afterCrash()` in `AppLog.install`.
- [x] **Step 4:** Rerun; expected `OK (3 tests)`.
- [ ] **Step 5:** (crash checked on the emulator: offer, preview, GitHub save; freeze/ANR not checked) Emulator: `adb shell am crash net.cheack.treekin` → restart → crash dialog; "See what is sent" shows no tokens; GitHub → file in Downloads, browser on the issue form with fields filled. Freeze check: `adb shell am hang` is not for apps; instead run a debug-only throwaway `Thread.sleep(20_000)` on the main thread from an androidTest helper, accept the ANR dialog, restart → "stopped responding" offer with `anr-trace.txt` in the zip.
- [x] **Step 6:** Commit `feat(report): offer a report after a crash or freeze`.

### Task 11: "Send report" where errors are shown, About rows, privacy policy

**Files:**
- Modify: `geni/src/main/java/app/familygem/geni/ui/SyncRecovery.kt` (`showFailed`), `geni/src/main/java/app/familygem/geni/ui/GeniLoginActivity.kt` (`showFailure`), `geni/src/main/java/app/familygem/geni/ui/GeniSyncBacklogActivity.kt` (failed card, around line 380), `app/src/geni/java/app/familygem/geni/settings/AboutScreen.kt`, `SettingsHost.kt` (`about()`), `docs/PRIVACY.md`, about-screen goldens (`app/src/test/screenshots/about_screen_*`)
- Test: `app/src/test/.../GeniAboutScreenTest` (existing), goldens re-recorded

**Interfaces:**
- Consumes: `ReportOffer.show`, `AppLog.clear`.
- Produces: `AboutActions.reportProblem()`, `AboutActions.clearLog()`.

- [x] **Step 1:** `SyncRecovery.showFailed`: the neutral button becomes `geni_report_send` ("Send report") → `ReportOffer.show(activity, cause = SyncReportCause(failed))` where the cause text is the job kinds and Geni error types of the failed jobs (no labels: labels hold names). The dialog still closes on Back or a tap outside. Same change for the failed card in `GeniSyncBacklogActivity` (a "Send report" text action under the card).
- [x] **Step 2:** `GeniLoginActivity.showFailure`: a "Send report" text button under the status text, visible with the failure, calling `ReportOffer.show(this, cause = state.error)` (add `error: Throwable?` to `LoginState.Failed` if it has none, filled where the failure is built).
- [x] **Step 3:** About screen: two rows under the links, "Report a problem" and "Clear app log" (toast `geni_about_log_cleared`), using the shared `SettingsRows` components and `TreekinTheme` colors.
- [x] **Step 4:** Update `GeniAboutScreenTest` to find both rows; `gradle :app:recordRoborazziDebug` for the about goldens, then `:app:verifyRoborazziDebug` (clear `app/build/outputs/roborazzi` first).
- [x] **Step 5:** `docs/PRIVACY.md`: a section "App log and problem reports": what the log holds, that it stays on the device (about 2 MB, 14 days), that names and tokens are left out, that a report is sent only when the user chooses, by email or as a public GitHub issue, and how to clear it.
- [ ] **Step 6:** (unit, screenshot and instrumented tests pass; the failed-job dialog not opened on a device: no failed jobs there) Run `:geni:testDebugUnitTest :app:testDebugUnitTest :app:assembleDebug`; expected PASS. Emulator: force a failed job (airplane mode is a retry, not a failure: use the sandbox tool to make an edit Geni refuses, e.g. a profile deleted on Geni), open the failed dialog, Send report → dialog → email chooser.
- [x] **Step 7:** Commits: `feat(report): send a report from sync and sign-in errors`, `feat(report): report a problem and clear the log from About`, `test(report): re-record the About screen goldens`, `docs(report): describe the app log in the privacy policy`.

### Task 12: PR 2 wrap-up

- [x] **Step 1:** Tick roadmap section 13 item 2 and this plan's checkboxes; note anything not checked on a device (API < 30 path, TalkBack on the dialog, RTL).
- [x] **Step 2:** Commit `docs(roadmap): finish the app log and reports stage`.
- [x] **Step 3:** (dropped: owner asked for direct commits to `geni`, no PRs) Push `geni-log-2`, PR into `geni`, CodeRabbit loop, merge with `--merge`, progress-log line, delete the branch.
