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
- Export and backup opens a list: GEDCOM and ZIP backup only in expert mode (as in Tree settings), the PDF when the tree has people. The PDF is drawn from the diagram, so the Tree is shown and exports itself.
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
