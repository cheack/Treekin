# Settings ("Account") artboard vs Android

Reference: artboard "Settings", 390 x 1000 CSS px, rendered in Chromium at 2x after its fonts loaded.
Android: Pixel 8 emulator forced to 780 x 2000 px at 320 dpi (390 x 1000 dp), signed-in fixture account, overlay aligned on the account card top.
Also checked on the emulator: Dark, the photo switch (value saved), the birthday time picker, the export list and the PDF save dialog (cancel returns to the diagram), the logout confirmation (Cancel keeps the account), the bottom bar to People.
Screenshots are not kept in the repo.

Matched: 34 sp title, 16 dp gutters, 14 dp gaps, 28 dp cards, 56 dp avatar tile (radius 20), 64 dp rows with 1 dp dividers, 22 dp icons,
52 x 32 dp switch (on: 24 dp thumb, off: 2 dp outline and 16 dp thumb), 4 dp-padded segmented control with 40 dp segments, 13 sp disclaimer card, 44 dp Log out,
bottom bar with a 64 x 32 dp pill under the Account icon.

Decisions:
- The selector offers Light and Dark only. The artboard's System segment is not built: "original" (the Family Gem look) is retired, and a stored `original` now reads as Light, the default for unknown values. `geni_light` and `geni_dark` are unchanged.
- "Colors from wallpaper" is omitted: the palette is shared by View and Compose screens with fixed colors, so a real dynamic palette needs shared theme support first.
- A Language row (opens the language list) is added under Export and backup. Auto save and expert mode stay on the old Settings page, which the drawer's Settings entry still opens.
- Export and backup opens a list: the PDF when the tree has people (GEDCOM and ZIP backup left with the Advanced tools switch on 2026-12-03). The PDF is drawn from the diagram, so the Tree is shown and exports itself.
- The Sync row subtitle and badge are live: waiting uploads, items needing a choice (the badge), a download in progress; "Everything is up to date" when empty. Tapping opens the sync backlog. Failed changes, conflicts, the pending count and Create tree appear under the account card only when they apply.
- Birthday reminders show the saved time (device locale format, "12:00 PM" on a 12 hour locale) and, while exact alarms are off, "Tap to allow alarms"; saving a new time then offers the system alarm page.
- Daily refresh is a switch (on by default); off also stops queued and running passes. "Sync network" chooses Wi-Fi only (default) or Wi-Fi and mobile data. It applies to the daily refresh only: uploads and loads started by the user run on any network.
- Birthday reminders have a switch: off cancels every alarm and plans none, while birthdays and the chosen time stay current; tapping the row sets the time.
- Switches and the appearance selector animate over 150 ms (instant when system animations are off). Rows highlight edge to edge across the card.

Intentional differences:
- Font: Roboto Flex, bundled as a variable font (opsz stays at its default 14, the browser would set it to the text size).
- Status bar and the system navigation bar are real: the content starts below the status bar, and the bar's color extends under the navigation bar.
- Real data: account name, profile count (83 here, 120 in the artboard), sync text, switch value.
- Line heights use font metrics without extra font padding; text grows with large text and the legal links wrap to a second line.

## App Settings and About (stage 7, 2026-12-03)

There is no artboard for either screen: the export has only the About link in "Account and settings". Both take the Account page's geometry and the approved tokens:
16 dp gutters, 14 dp between cards, 28 dp corners, 64 dp rows with 1 dp dividers, 52 x 32 dp switches, the 34 sp title, 13 sp legal copy on a container card.
Goldens: `settings_screen_*` and `about_screen_*` (light, dark, large text, RTL) from `SettingsScreenshotTest`.

- Settings keeps what the legacy page had (Auto save, birthday time, exact alarms, local backup, Appearance, Language, About) and adds the wallpaper colors switch (Android 12+). The Advanced tools switch was removed on 2026-12-03, with the drawer entries and exports only it showed. The Account page opens it from "App settings". The exact alarms row shows only while the permission is missing. A Birthday reminders switch (the Account page's preference) sits above the time since 2026-12-03.
- Appearance offers Light and Dark, as Account does. A reading column of at most 640 dp centers the cards on wide screens. The back arrow is the only toolbar.
- The Language row uses the same code as Account (`AccountActions`); "System language" is shown in the device's language, as the old page did.
- About: app icon, name, tagline and real version, then the disclaimer card with the privacy and terms links. The website link of the old page still shows only for a premium install. The Premium advertisement is gone.
- Differences: the old Settings rows were plain text lines; the new ones carry a note line. In RTL the Light and Dark segments mirror.

## Navigation bar and rail (stage 7)

One shell for Home, Tree, People and Account (`MainShell`): a bottom bar below 600 dp of window width, a 96 dp start rail from 600 dp. The rail has the 56 dp brand mark (radius 20, `primary` with the tree icon) 24 dp from the top, then the four 56 x 32 pills 68 dp apart; the artboard's mark is not specified beyond its size, so the tree icon on `primary` is a choice. Large text widens the rail to its widest label (96 dp at normal size). The bar is the 80 dp Material bar with the 64 x 32 pill (the artboard measures 78); a picker and the drawer pages have none.

