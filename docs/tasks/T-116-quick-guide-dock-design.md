# T-116 — Quick guide: maintainer's chosen design (rail + floating list + bare preview)

Status: implemented 2026-12-05 (maintainer picked the mix from the design rounds:
filter rail of variant V4, channel list of V3, preview of V2 — same glass language as the OK-menu dock, T-115).

## What changed (QuickGuide.kt only; QuickGuideLogic untouched)

- The bottom band is gone. The group floats over the picture, vertically centered on the left:
  a light horizontal veil (black 35 % → transparent) keeps the texts readable over bright pictures.
- **Filter rail (V4)**: the chips became a vertical glass pill (navy glass, thin border): one 54 dp circle
  per filter — "∞" for all channels, star for favorites, replay arrow for recently watched, the collection's
  emoji otherwise. Applied filter = red circle, focused circle (rail focus) = white. The active filter's
  short name sits under the rail. The rail scrolls internally past ~8 filters.
- **Channel list (V3)**: 7 rows (window count 7, the logic already took a count), no card. The focused row
  is a **white pill** with dark text and a red number; rows fade towards the edges by per-row alpha
  (1 / 1 / 0.72 / 0.38 stepped — an Apple-style edge fade without a mask).
- **Preview (V2)**: bare — still (or muted live preview, unchanged rules) with rounded corners and a soft
  shadow, show title, "number · channel · time" (time in light red), progress, "Ensuite : <next show>".
  The strip cards are gone; Left/Right still walks the shows and the preview follows. On a later show the
  OK action (set/delete reminder) is shown as a small line, since the strip no longer hints it.
- Keys: in the rail (pos = −1) **Up/Down change the filter**, Right or OK returns to the list; everything
  else (Left into the rail, digits, Back, auto-close) is unchanged.

## Notes

- No new UI strings: the "next" line reuses the existing key "Danach" (FR "Ensuite").
- GuideCollections / filters / numbers still build off the main thread, unchanged.
