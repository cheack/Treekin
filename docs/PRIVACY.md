# Treekin privacy policy

Last updated: 2026-12-10.

Treekin is a free, open-source family tree app (GPL-3.0). It is an independent app, not made or endorsed by Geni.com or MyHeritage.

## What stays on your device

- Your family trees (names, dates, places, notes, photos) are stored on your device in the app's private storage.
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

## What is sent to Geni

When you log in with your Geni account, Treekin talks to the Geni API (geni.com) on your behalf:

- it reads the profiles, relationships and photos you can see on Geni;
- it sends your edits (new, changed or deleted profiles, relationships and photos) to Geni.

Geni processes this data under its own terms and privacy policy: https://www.geni.com/home/privacy

## What we do not do

- No analytics, advertising or tracking libraries.
- No data is sent to the developer or to any server other than Geni, except a problem report you choose to send.
- No data is sold or shared with third parties.

## Your choices

- Log out in the Geni account screen to remove the token from the device.
- Revoke Treekin's access at any time in your Geni account settings.
- Delete a tree in the app, or uninstall the app, to remove local data. Data already on Geni stays there until you delete it on Geni.

## Contact

Open an issue at https://github.com/cheack/Treekin/issues.
