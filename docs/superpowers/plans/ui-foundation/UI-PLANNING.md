# Plan a Treekin screen from Claude Design

Use this checklist when planning a new screen, a redesign, or a visual polish pass. Each plan should identify the exact artboard, the current Android entry point, and the evidence that will show the implementation matches the design.

## Find the reference and trace the current screen

- Name the exact artboard and its viewport. Use the [app screens export](../treekin-app-screens-review.html) for Home, People, Tree, Sign in, Sync backlog, Conflict, Account, and tablet references. Use the [core screens export](../treekin-core-screens-review.html) for Profile, Edit profile, events, family, and media. Use a newer reference when the user supplies one.
- Open the export in Chromium and inspect the **rendered artboard inside its iframe** after fonts and assets load. Capture the artboard itself, and record the computed dimensions and styles that drive its appearance. Check the [design review](../2026-11-29-treekin-stage-0-review.md) for prototype-only controls and the [roadmap](../2026-11-26-modern-ui-roadmap.md) for scope.
- Use the current checkout to identify the production screen, every relevant entry point, existing data and actions, and tests that protect them. If the screen already exists, capture its current appearance and plan targeted corrections. Call out any mismatch between a prototype interaction and the app’s actual behavior.

## Give the implementation agent measurable instructions

- **Match the rendered artboard as closely as native Android allows.** Include the measured values that matter for this screen, such as content gutters, section spacing, component bounds, text baselines, font weight and line height, colors, radii, icons, and image crops. Treat CSS measurements as the reference geometry. Verify the Android result at comparable content width and account for density, text scale, and system insets.
- Use the [approved tokens](tokens.md) and [existing foundation](README.md). In Compose, reuse `ScreenHost`, `TreekinTheme.colors`, `TreekinTheme.typography`, and suitable components such as `PersonRow`, `FactRow`, and `SectionHeader`. In Views, derive colors from `TreekinPalette.current(context, dark)`. Preserve the brand and wallpaper palette behavior. Record any deliberate artboard-specific values and derive their wallpaper equivalents from the shared palette.
- Map each visible control to an existing action or scope it explicitly as new work. Use real data in production and use the artboard’s sample data for comparison fixtures. Preserve applicable navigation, Back behavior, saved state, permissions, offline handling, and sync or save semantics. Identify core states for the screen, such as loading, empty, error, or read-only, when the artboard shows only the populated state.
- Plan for narrow widths, 200% text, and RTL where the screen supports them. Let text and cards grow, keep actions reachable, and preserve local name and date formatting. Include dark mode and check wallpaper contrast for the actual foreground and background pairs introduced by the screen.

## Define acceptance and the evidence to hand back

- Name the exact production path to test and write observable checks for each action and important state. Include the focused Gradle commands and any emulator or fixture prerequisites. Use a local deterministic fixture with the same sample content, theme, locale, font scale, viewport, and scroll position in both captures where possible.
- Require the rendered HTML reference, the Android before capture when the screen already exists, the final Android capture, and an aligned overlay. Compare the same content region and account for system bars. Inspect geometry and text baselines before fine-tuning color and icon details. The plan should require **no unexplained visible differences in comparable areas**. Record any intentional differences due to real data, native behavior, accessibility, or reference gaps.
- Keep design comparison and regression verification in the plan. Review the Android result against the artboard before replacing any Roborazzi reference image. When affected goldens need updating, compare against the old baselines, review each changed image, and run verification with the new references. The [screenshot workflow](../../../../.github/workflows/screenshots.yml) verifies without recording.

Run the relevant tasks from the repository root:

```bash
gradle --console=plain :app:assembleDebug :app:testDebugUnitTest :geni:testDebugUnitTest
gradle --console=plain :app:compareRoborazziDebug
gradle --console=plain :app:recordRoborazziDebug
gradle --console=plain :app:verifyRoborazziDebug
```

Use `recordRoborazziDebug` after reviewing an intentional change to a covered screenshot. For a screen outside the screenshot suite, specify the emulator captures or focused regression coverage that will verify it. State which checks were run and which remain implementation steps.
