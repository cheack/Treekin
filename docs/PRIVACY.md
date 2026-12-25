# Treekin privacy policy

Last updated: 2026-12-24.

Treekin is a free, open-source family tree app (GPL-3.0). It is an independent app, not made or endorsed by Geni.com or MyHeritage.

## What stays on your device

- Your family trees (names, dates, places, notes, photos) are stored on your device in the app's private storage.
- When you open a photo from Geni, its large version is kept in the app's cache, up to 50 MB. Logging out deletes it.
- Your Geni access token is stored encrypted on your device.
- Treekin excludes all its app data from Android system backup (cloud backup) and from device-to-device transfer. A new or restored device starts signed out and without your trees, photos or pending edits. Backups made by earlier versions may still be kept by your backup provider; you can delete them in your device's backup settings.

## Copies you make

- You can export a tree as a ZIP backup, GEDCOM, PDF or PNG, and you can turn on Local backup to save ZIP backups of selected trees automatically to a folder you choose. A ZIP holds the tree data, tree settings and available media. It never holds your Geni access token or the sync database.
- Those copies are stored where you choose. If that storage provider syncs the folder (for example a cloud drive), it may upload the copies under its own terms.
- Deleting a tree or uninstalling Treekin does not delete exported copies. Remove them yourself from the chosen location.

## App log and problem reports

- Treekin keeps a log of what the app does on your device: screens opened, calls to Geni (without their contents), uploads, sign-ins and sign-outs, errors and crashes. It holds IDs of profiles and trees, not names of people; login tokens and email addresses are removed before anything is written.
- The log stays in the app's private storage, at most about 2 MB and 14 days. You can clear it in Settings › About › Clear app log.
- After a crash, or from an error or Settings › About › Report a problem, Treekin offers to send a problem report: the log, the app and Android versions and the device model. You can see what is sent first. Nothing is sent unless you choose how:
  - by email: your email app sends the report to the developer;
  - on GitHub: the report is saved to your Downloads folder and an issue form opens in your browser. Issues on GitHub are public, and you decide whether to attach the file.

## Automatic error reports

Treekin asks once whether it may tell the developer about errors by itself. Until you agree nothing is sent, and you can change your answer at any time in Settings › Send error reports automatically. Turning it off also deletes the reports not sent yet. Versions of the app built without this service neither ask nor send.

- **When:** the app crashes, stops responding, meets an unexpected error, or cannot upload a change.
- **What:** the kind of error and the place in the app's code, the names of the app's screens opened before it, the app and Android versions, the device model and its state (memory, free storage, battery, screen, language, online or not, permissions given to the app), and a random number that tells one installation from another. It is not tied to your Geni account.
- **Screen recording (Android 10 and later):** a crash or freeze, and the first other error after the app starts, also brings a recording of the app's screens, one picture a second, with the places you touched, at most three recordings a day: up to 30 seconds before the error and about 10 seconds after it. Every text and photo is replaced by a plain block before the recording is saved, so names, dates and faces cannot be seen; the layout can, for example how many people a tree shows and how they are connected. The Geni login page is not recorded. Without an error the recording stays on the device and is replaced all the time.
- **What is left out:** names and other data of your tree, photos, the app log, Geni's answers, profile IDs and login data. The text of an error is cut down before it is sent: quoted text, file names, links, email addresses and words not in Latin letters are removed from it. This is automatic, so in a rare case a single word, such as a name in Latin letters, could remain in the text of an error.
- **Where:** the reports go to Sentry (Functional Software, Inc., https://sentry.io), which stores them for the developer in the European Union for up to 90 days (recordings for up to 30 days). Sentry receives your IP address, as any server you connect to does; the developer's project is set not to store it, nor a location worked out from it. Sentry's privacy policy: https://sentry.io/privacy/

## What is sent to Geni

When you log in with your Geni account, Treekin talks to the Geni API (geni.com) on your behalf:

- it reads the profiles, relationships and photos you can see on Geni;
- it sends your edits (new, changed or deleted profiles, relationships and photos) to Geni.

Geni processes this data under its own terms and privacy policy: https://www.geni.com/home/privacy

## What we do not do

- No analytics, advertising or tracking libraries.
- No data is sent to the developer or to any server other than Geni, except a problem report you choose to send and, if you agreed, automatic error reports.
- No data is sold or shared with third parties.

## Your choices

- Log out in the Geni account screen to remove the token from the device.
- Revoke Treekin's access at any time in your Geni account settings.
- Delete a tree in the app, or uninstall the app, to remove local data. Data already on Geni stays there until you delete it on Geni.

## Contact

Open an issue at https://github.com/cheack/Treekin/issues.
