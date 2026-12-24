# Automatic error reports

Treekin sends crashes, freezes, unexpected errors and refused uploads to a Sentry project (sentry.io), if the user agreed. Code: `app.familygem.geni.report.ErrorReports` (what is sent), `ErrorText` (what is cut from texts). What users are told: [PRIVACY.md](PRIVACY.md).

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

## Good to know

- Debug builds do not ask at start (the question would block the device tests), but have the switch in Settings. Their reports have the environment `debug`.
- A crash is saved on the device and sent at the next start, or when the network is back.
- From Android 11 on, a freeze is reported when it ended the app; one that the user waited out is not. Below Android 11 it is reported as soon as Android declares it.
- With the reports on, the "Send a problem report" dialog is not offered after a crash or freeze that was sent. A native crash is still offered there: it is not sent automatically.
- The same error is sent once per run of the app, and not more than 20 different ones, to stay within the free plan.
- Network failures, ended logins and Geni's own server errors are not reported.
