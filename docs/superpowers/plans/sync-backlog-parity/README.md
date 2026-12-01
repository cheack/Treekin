# Sync backlog: evidence

Fixture: `BacklogFixtureTool` (`-e backlogHold 20`): one conflict, three waiting changes, one download at 42 of 120. Emulator Pixel 8 API 36 at 1024 × 2276 px (390 dp wide at 420 dpi).

- `ref_light.png`: the **Sync backlog** artboard rendered by headless Chromium at device scale 2.6256 (390 × 900 CSS px = 1024 × 2363 px).
- `android_light.png`: the emulator capture. `side_light.png` and `overlay_light.png` align both on the summary card's top edge (the status bar sits above the Android screen).
- `android_dark.png`, `android_narrow_large.png` and `android_dark_narrow_large.png` (840 px = 320 dp, font scale 1.6), `android_rtl.png` (Arabic app locale), `android_offline_signed_out.png` (airplane mode, signed out), `android_empty.png`, `android_live_attention.png` (`-e backlogLive 1`: the download advanced to 52 of 120 and a waiting change failed and moved to the attention section): no artboard exists for these.

Differences are listed in [../2026-12-01-treekin-sync-backlog.md](../2026-12-01-treekin-sync-backlog.md).

The dark, large-text and RTL captures were taken before the group heading became **Changes to send** (it read **Waiting to send**); the layout is the same.
