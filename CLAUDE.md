# CLAUDE.md

## Project

Fork of [michelesalvador/FamilyGem](https://github.com/michelesalvador/FamilyGem) (remote `upstream`) at `cheack/Treekin` (remote `origin`; app name "Treekin", application ID `net.cheack.treekin`).
Goal: a full genealogy Android app with two-way sync to [Geni.com](https://www.geni.com) through the Geni API, built on top of FamilyGem.
FamilyGem already provides the GEDCOM data model, tree diagram, editors, import/export and translations; the new work is the Geni layer.

## Upstream relationship

- Keep Geni code isolated in package `app.familygem.geni` (or a separate Gradle module later).
- Touch upstream classes minimally and only through small hooks, so `git merge upstream/master` stays cheap.
- Do not mass-reformat, rename or translate upstream code.
- Sternbach-Software/GeniForAndroid was evaluated and rejected as a base: it has no Geni code and a stale Java-to-Kotlin port.
  Its only useful change is the transparent `NumberPicker` divider fix (illegal reflection access on API > 33).

## Build

- Android Gradle Plugin 9.4, Kotlin 2.3, `compileSdk` 37.2, `minSdk` 23, Java 8 bytecode with core library desugaring.
- No Gradle wrapper is committed: build with Android Studio or a system `gradle`.
- Unit tests: `app/src/test` (JUnit 4). Instrumented tests: `app/src/androidTest`.
- Upstream code is mixed Java and Kotlin, with some Italian names left. New code: Kotlin.
- HTTP: OkHttp is already a dependency; Gson for JSON. GEDCOM model: `org.familysearch.gedcom` (gedcom5-java).

## Secrets

- Never commit Geni app key/secret or any token.
- Keep them in `credential.properties` (git-ignored, already loaded by `app/build.gradle`) and expose them through `buildConfigField`, like the existing `PASSKEY`.
- The build must still work without the file (empty values).

## Geni API

- Docs: https://www.geni.com/platform/developer/help — app registration: https://www.geni.com/platform/developer/apps (sandbox: sandbox.geni.com, separate registration).
- Auth: OAuth 2.0. No Android SDK; write our own client.
- Key endpoints: `profile` (`add-child`, `add-parent`, `add-partner`, `add-sibling`, `update`, `delete`, `merge`, `immediate-family`, `ancestors`, `search`), `union` (`add-child`, `add-partner`, `update`), `user` (`managed-profiles`, `max-family`).
- Rate limits (as of 2026-11): 40 requests per 10 s with a token, 5 without. Read `X-API-Rate-Limit`, `X-API-Rate-Remaining`, `X-API-Rate-Window` headers and back off.
  Load trees lazily (`immediate-family`) and cache locally instead of bulk-downloading.
- Geni API terms: license is revocable and may become paid; the app needs its own privacy policy and terms; follow Geni branding guidelines (do not use "Geni" as the app name without permission).

## License

GPL-3.0 (inherited from FamilyGem). Distributed builds must ship full source under GPL-3.0, keep the original copyright and mark changes.
Do not add closed-source or proprietary components.

## UI

- New screens take every color from the shared palette: `TreekinPalette.current(context, dark)` in View screens, `TreekinTheme.colors` in Compose (through `ScreenHost`). That is how they follow Light/Dark and the wallpaper colors option. Colors of a screen's own beyond the palette roles are used only while the palette `isBrand` and derived from the roles otherwise. Details: `docs/superpowers/plans/ui-foundation/tokens.md`.
- Texts take `TreekinTheme.typography` styles; lists and headers use the shared components (`PersonRow`, `SectionHeader`, `FactRow`, ...).

## Commits

[Conventional Commits](https://www.conventionalcommits.org): `type(scope): summary`, from 2026-12-02 on (older commits are plain sentences; do not rewrite them).
The point is releases built from the history: `feat` bumps the minor version, `fix` the patch, `!` the major, and the `feat`/`fix` summaries become the release notes.
So pick the type by what the user gets (a UI defect is `fix`, not `style` or `chore`), and write those summaries for users.

- Types: `feat` (something new for the user), `fix` (a bug or visual defect), `refactor` (same behavior), `perf`, `test` (tests, fixtures, screenshot goldens), `docs` (plans, roadmap, READMEs), `build` (Gradle, dependencies), `ci`, `chore` (anything else), `revert`.
- Scope (optional, one word): the area touched, e.g. `api`, `auth`, `sync`, `map`, `backlog`, `photos`, `editor`, `home`, `people`, `profile`, `account`, `ui` (theme and shared components), `upstream` (a GENI-HOOK in upstream code), `roadmap`.
- Summary: imperative, lower case after the colon, no final period, at most 72 characters, says what changes for the user or the code (`fix(people): keep dates in order in right-to-left rows`).
- Body (for anything non-trivial): why, and the main decisions; wrap at 72. Breaking change: `!` after the type and a `BREAKING CHANGE:` footer. End with the Co-Authored-By trailer.
- One concern per commit, committed as soon as it builds and its tests pass: a fix, its tests and its fixture changes together; re-recorded goldens and roadmap/README updates may be their own `test`/`docs` commits.
- Merges from `upstream` keep Git's default merge message.

## Progress tracking

- Roadmap and plans: `docs/superpowers/plans/README.md` and one plan per stage. Tick `- [x]` items as work is committed.
- When a PR is merged or a stage is finished, add one dated line at the top of the roadmap's "Progress log": what now works for the user, and the PR link.
