# Automatic error reports

Treekin sends crashes, freezes, unexpected errors and refused uploads to a Sentry project (sentry.io), if the user agreed. Code: `app.familygem.geni.report.ErrorReports` (what is sent), `ErrorText` (what is cut from texts), `ScreenRecording` (the recording of the screens before an error). What users are told: [PRIVACY.md](PRIVACY.md).

## Setup

In `geni.properties` (git-ignored):

| Key | Value |
| --- | --- |
| `sentryDsn` | Address (DSN) of the Sentry project. Without it the app has no error reports: no question, no switch. |
| `sentryProject` | `<organization>/<project>`, only for uploading the mapping of a release. |

The Sentry project needs these settings; the privacy policy promises them:

- **Security & Privacy › Prevent Storing of IP Addresses:** on.
- **Security & Privacy › Advanced Data Scrubbing:** remove anything from `$user.geo.**`. Sentry works out the city from the IP address even when it does not store the address.
- **Issue Grouping › Stack Trace Rules:** `stack.module:app.familygem.** +app`, so the app's own code is marked in release builds.

## Each release

A release build is minified, so Sentry needs its R8 mapping to show real names. After building the release, from the same commit:

    gradle :app:uploadReleaseMapping

It sends `release-mappings/treekin-<version>-<commit>.txt` with the [Sentry CLI](https://cli.sentry.dev), which must be signed in. The app and the task work out the same mapping ID from the version and the commit, so build releases from a committed state.

## Screen recordings

A report may come with a recording of the screens around the error (Sentry Session Replay, Android 10 and later). On Android 9 the system cannot copy the redrawn screen (`PixelCopy` fails), so recording is off there and below; Android 16 is checked, the versions between are not.

- Only with an error: `sessionSampleRate` stays off. Users agreed to error reports, not to being recorded in normal use, and the free plan has few recordings.
- Every crash and every freeze that ended the app has one, and the first other error of a run, up to 3 a day on one device (`DailyLimit`). After an error that did not end the app, it stops 10 seconds later; Sentry alone would go on for up to an hour.
- Texts and pictures are never in it. `ScreenshotStrategyType.CANVAS` redraws the screen without them. The default strategy looks for views to cover and sends what it does not recognize, so do not switch to it.
- A screen where a password is typed calls `ScreenRecording.secretOpened()` and `secretClosed()`; the Geni login does.
- After updating the Sentry library, look at a recording again. `CANVAS` is marked experimental. On a debug build the pictures are in `cache/sentry/*/replay_*/` until they are sent.

## Good to know

- Debug builds do not ask at start (the question would block the device tests), but have the switch in Settings. Their reports have the environment `debug`.
- A crash is saved on the device and sent at the next start, or when the network is back.
- From Android 11 on, a freeze is reported when it ended the app; one that the user waited out is not. Below Android 11 it is reported as soon as Android declares it.
- With the reports on, the "Send a problem report" dialog is not offered after a crash or freeze that was sent. A native crash is still offered there: it is not sent automatically.
- To stay within the free plan one device sends the same error once a day per app version, and not more than 20 different ones a day, also when the app crashes at every start (`DailyLimit`). So the event count of an issue is about devices and days, not about how often it happened.
- If many devices send an error at once, disable the client key (**Settings › Projects › treekin › Client Keys**): Sentry then takes nothing until it is enabled again, without a new version of the app.
- Network failures, ended logins and Geni's own server errors are not reported.
