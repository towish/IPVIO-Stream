# T-112 – DubTvP updates itself: the fork's own rolling release

Maintainer's request (5 Dec 2026): stop the manual cycle of downloading each
build from GitHub Actions, sideloading it and ferrying bug reports back.

## Finding

The upstream app already ships a complete in-app updater (`AppUpdate`,
`UpdateLogic`, `UpdateVerify`): daily + start checks, bell indicator, start
dialog, Settings > About with manual check, verified download (SHA-256,
package, version, signer) and installer hand-off. It pointed at the
**upstream** repo (Emrodev/IPVIO-Stream), whose APKs this fork's installs
would reject at the signer check — and the fork published no releases, so
no update was ever offered.

## Change

- `AppUpdate.kt`: `DEFAULT_URL` / `PRIMARY_URL` now point at
  `towish/IPVIO-Stream` (the fork). Nothing else in the updater changes.
- `app/build.gradle.kts`: `versionCode` comes from `-PbuildCode` when CI
  passes it (1000 + workflow run number, strictly increasing); local
  builds keep 20. Without this every CI build had versionCode 20 and the
  updater could never tell builds apart.
- `.github/workflows/build.yml` (edited on GitHub, the connector cannot
  push workflows): `permissions: contents: write`; `assembleDebug` gets
  `-PbuildCode`; a final step writes `update.json`
  (`versionCode`, `versionName`, `apk`, `sha256`, `notes`) and uploads it
  with the APK to the rolling release `dubtvp-latest` (`--clobber`),
  creating that release if needed. `PRIMARY_URL`
  (`releases/latest/download/update.json`) resolves to it.

## Flow for the maintainer

Install one build manually (the first one carrying this change). After
that: the app checks at start and once a day; the bell / start dialog /
Settings > About offer the new build; one tap downloads, verifies and
opens the system installer (one confirmation, as Android requires for
non-Play-Store apps; the first install asks once to allow "install apps"
for DubTvP).

## Risks

- The rolling release is public like the repo; the signer check inside
  the app is what protects installs (a replaced APK would not match the
  installed signer and is refused before the installer opens).
- `update.json` is only as fresh as the last green build: a red build
  publishes nothing, the previous build stays "latest". Intended.

## Status

Implemented and live: build 82 (versionCode 1082) was the first to publish
itself to the rolling release `dubtvp-latest` (update.json + APK, SHA-256
matching). On-device update (build N → N+1 from inside the app) to be
confirmed by the maintainer on the Fire TV Stick.
