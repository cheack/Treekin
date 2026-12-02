# Sign in with Geni: artboard vs Android

Reference: artboard "Sign in with Geni", 390 x 844 CSS px at 2x.
Android: Pixel 8 emulator forced to 780 x 1688 px at 320 dpi (390 x 844 dp), light palette, compared with a 50/50 overlay aligned on the tile top.
Also checked on the emulator: dark palette, font scale 1.6, a short phone (scrolled to the actions), Hebrew locale (mirrored) and the signed-in account view.
Screenshots are not kept in the repo.

Matched: tile 120 dp / radius 40 dp / mark 68 dp, headline 34 sp weight 800, subtitle 17 sp, benefit rows (15 sp, 10 dp gap, 20 dp check),
button 56 dp / radius 28 dp / 17 sp weight 700, 24 dp gutters, disclaimer 12 sp, legal links 13 sp underlined.

Intentional differences:
- Font: Roboto Flex, bundled as a variable font (opsz stays at its default 14, the browser would set it to the text size).
- Android system bars add the status bar above and the navigation bar below, so the brand block is centered in a shorter area.
- Official Geni logo: the artboard's dashed placeholder is replaced by Geni's "Powered by Geni" buttons (`poweredby_light_button.png` / `poweredby_dark_button.png` from geni.com/platform/images, 273 x 115 px, shown 112 x 47 dp, never below the 100 x 40 minimum), linked to geni.com, as the branding page requires on a login screen. Whether Geni approves bundling these files is not confirmed. The disclaimer stays (existing string `geni_about_disclaimer`, wording differs from Geni's sample and also names MyHeritage).
- Offline benefit reads "Your tree opens without a connection" (artboard: "Works without a connection") so it is about the tree, not the sign-in.
- Legal links keep a 48 dp touch height (artboard 44 px).
- Line heights use a multiplier, so they grow with large text instead of squeezing lines.
- Signed in: the same activity shows the toolbar (Back), account name, create-tree recovery, photo upload switch, pending/failed/conflict rows and Log out, in the same colors.
- Unconfigured build: the button is shown dimmed and disabled under the "app ID is not set" message; legal links work.
